package io.atmos.weather.radar
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class RadarFrame(val time:Long,val path:String)
data class RadarTimeline(val frames:List<RadarFrame>,val fetchedAt:Long,val cached:Boolean=false)
object RadarRepository {
    private val mutex=Mutex();private var timeline:RadarTimeline?=null
    private val gate=Semaphore(4)
    private val tileLocks=Array(32){Mutex()}
    private val requestBudget=RadarRequestBudget()
    private var lastTrim=0L
    private fun trimCache(directory:java.io.File) = synchronized(this) {
        val now=System.currentTimeMillis();if(now-lastTrim<60000)return@synchronized
        lastTrim=now
        val files=directory.listFiles()?.sortedBy{it.lastModified()}.orEmpty();var total=files.sumOf{it.length()}
        for(f in files){if(total<=48L*1024*1024&&now-f.lastModified()<7*86400000L)break;val length=f.length();if(f.delete())total-=length}
    }
    private val images=io.atmos.weather.MemoryRelief.track(object:LruCache<String,Bitmap>(io.atmos.weather.MemoryRelief.budget(32*1024*1024)){override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount})
    fun parse(json:String,now:Long):RadarTimeline {
        val j=JSONObject(json);require(j.optString("host")=="https://tilecache.rainviewer.com")
        val a=j.getJSONObject("radar").getJSONArray("past")
        val frames=(0 until a.length()).mapNotNull {i->
            val v=a.getJSONObject(i);val t=v.optLong("time");val p=v.optString("path")
            if(t<=0||t>now/1000+600||t<now/1000-10800||!Regex("/v2/radar/[A-Za-z0-9/_-]{1,150}").matches(p))null else RadarFrame(t,p)
        }.distinctBy{it.time}.sortedBy{it.time}.takeLast(18)
        require(frames.isNotEmpty());return RadarTimeline(frames,now)
    }
    suspend fun timeline(force:Boolean=false):RadarTimeline=mutex.withLock {
        val now=System.currentTimeMillis()
        timeline?.takeIf{now-it.fetchedAt<(if(force)10000 else 300000)}?.let{return@withLock it}
        try {
            val bytes=request("https://api.rainviewer.com/public/weather-maps.json",300000)
            parse(String(bytes,Charsets.UTF_8),now).also{timeline=it}
        } catch(cancel:CancellationException){throw cancel}
        catch(e:Exception){timeline?.takeIf{now-it.fetchedAt<3600000}?.copy(cached=true)?:throw e}
    }
    suspend fun image(context:Context,frame:RadarFrame?,tile:RadarTile):Bitmap? {
        val key=RadarTilePolicy.imageKey(frame,tile)
        synchronized(images){images.get(key)}?.let{return it}
        return tileLocks[(key.hashCode() and Int.MAX_VALUE)%tileLocks.size].withLock {gate.withPermit {withContext(Dispatchers.IO){
            synchronized(images){images.get(key)}?.let{return@withContext it}
            try {
                val url=RadarTilePolicy.imageUrl(frame,tile)
                // A viewport preloads the complete history once. Immutable frame paths share
                // the same memory/disk cache across scrubbing, playback and foreground requests.
                val digest=java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString(""){"%02x".format(it)}
                val file=java.io.File(context.cacheDir,"radar-tiles/$digest.png")
                val ttl=if(frame==null)7*86400000L else 3*3600000L
                val bytes=if(file.isFile&&System.currentTimeMillis()-file.lastModified()<ttl)file.readBytes() else {
                    request(url,1500000).also {payload->
                        file.parentFile?.mkdirs()
                        val pending=java.io.File.createTempFile("tile-",".pending",file.parentFile)
                        try{pending.writeBytes(payload);if(!pending.renameTo(file))file.writeBytes(payload)}finally{pending.delete()}
                        trimCache(file.parentFile!!)
                    }
                }
                currentCoroutineContext().ensureActive()
                val image=decodeTile(bytes)
                if(image==null)file.delete() else synchronized(images){images.put(key,image)}
                image
            } catch(cancel:CancellationException){throw cancel}
            catch(_:java.io.FileNotFoundException){if(frame!=null)synchronized(gone){gone+=frame.path};null}
            catch(_:Exception){null}
        }}}
    }
    /**
     * r133: radar times whose tiles the provider no longer has (404). The oldest time of the
     * 2-hour list expires on RainViewer's side a few minutes before it leaves the list; the
     * player then waited for it forever and said 「部分時段無法載入，播放時略過」.
     */
    private val gone=HashSet<String>()
    fun isGone(path:String)=synchronized(gone){path in gone}
    internal fun decodeTile(bytes:ByteArray):Bitmap? {
        if(bytes.size !in 8..1500000)return null
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        if(bounds.outWidth !in 1..512||bounds.outHeight !in 1..512)return null
        return BitmapFactory.decodeByteArray(bytes,0,bytes.size)
    }
    /** r133: a slow or dropped connection is tried three times before the tile counts as failed. */
    private suspend fun request(url:String,limit:Int):ByteArray {
        var last:Exception?=null
        for(attempt in 0 until 3) {
            if(attempt>0)delay(800L*attempt)
            try{return requestOnce(url,limit)}
            catch(cancel:CancellationException){throw cancel}
            catch(missing:java.io.FileNotFoundException){throw missing}
            catch(e:Exception){last=e}
        }
        throw last!!
    }
    private suspend fun requestOnce(url:String,limit:Int):ByteArray=withContext(Dispatchers.IO) {
        if(URL(url).host.endsWith("rainviewer.com"))while(true) {
            currentCoroutineContext().ensureActive()
            val wait=requestBudget.reserve(android.os.SystemClock.elapsedRealtime())
            if(wait==0L)break
            delay(wait)
        }
        val connection=(URL(url).openConnection() as HttpsURLConnection).apply {
            connectTimeout=10_000;readTimeout=15_000;instanceFollowRedirects=false
            setRequestProperty("User-Agent","thinn-khi/25 personal-weather-map (+https://github.com/luc700428-hash/thinn-kh-.)")
        }
        try {
            val code=connection.responseCode
            if(code==404||code==410)throw java.io.FileNotFoundException(url)
            check(code==200)
            check(connection.contentLengthLong<=limit)
            val bytes=java.io.ByteArrayOutputStream()
            connection.inputStream.use {input->val buffer=ByteArray(8192);while(true){
                currentCoroutineContext().ensureActive();val n=input.read(buffer);if(n<0)break
                check(bytes.size()+n<=limit);bytes.write(buffer,0,n)
            }};bytes.toByteArray()
        } finally{connection.disconnect()}
    }
}
