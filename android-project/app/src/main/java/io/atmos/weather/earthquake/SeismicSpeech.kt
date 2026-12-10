package io.atmos.weather.earthquake

import android.content.Context
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

/** App-managed optional Mandarin speech, never claims official-origin predictions. */
object SeismicSpeech {
    private val main = Handler(Looper.getMainLooper())
    fun enabled(ctx:Context,key:String):Boolean = ctx.getSharedPreferences("thinn_seismic_v15",Context.MODE_PRIVATE)
        .getBoolean(key,true)
    fun setEnabled(ctx:Context,key:String,value:Boolean) {
        ctx.getSharedPreferences("thinn_seismic_v15",Context.MODE_PRIVATE).edit().putBoolean(key,value).apply()
    }
    fun warning(incident:EewIncident,place:SeismicPlace?):String {
        val local=SeismicLocalPrediction.resolve(incident,place)
        return SeismicWarningNarration.build(
            incident.epicenter,incident.magnitude,incident.localIntensityByCounty,place?.name,incident.depthKm,
            modeledLocal=local.intensity.takeIf{local.intensityOrigin==PredictionOrigin.LOCAL_MODEL})
    }
    fun replay(report:EarthquakeReport, incident:EewIncident):String {
        val magnitude=incident.magnitude ?: report.magnitude
        return "歷史地震回放，這不是現在發生的地震，也不是即時預警。" +
            "過去${report.location}發生規模${String.format(Locale.TAIWAN,"%.1f",magnitude)}地震。" +
            "以下是已取得的過去速報資料，請練習趴下、掩護、穩住。"
    }
    fun report(report:EarthquakeReport):String {
        val grade=SeismicWavePhysics.intensityLabel(report.maxIntensity)?.let { "最大觀測震度${it}級。" }.orEmpty()
        return "第三方彙整的震後地震報告，${report.location}，規模${String.format(Locale.TAIWAN,"%.1f",report.magnitude)}。${grade}請以中央氣象署最新正式資訊為準。"
    }
    // Reuse the Android TTS engine across notification and foreground alert. Creating
    // and destroying one engine per message caused race conditions and missing speech.
    private var engine:TextToSpeech?=null
    private var starting=false
    private data class Utterance(val text:String,val usage:Int,val permitted:()->Boolean)
    private var queued:Utterance?=null
    private var lastSpoken=""
    private var lastAt=0L

    fun speakWarning(ctx:Context,incident:EewIncident,place:SeismicPlace?) {
        if(!ExpTechRealtimeParser.isFresh(incident)||!SeismicAlertNotifier.mayAnnounce(ctx,incident))return
        val scenario=SeismicAlertDelivery.scenario(ctx,incident)
        val critical=SeismicCriticalMode.applies(ctx,scenario)
        val route=if(critical)SeismicCriticalMode.route(ctx,scenario,forVoice=true) else null
        if(critical&&route==null)return
        val permitted={
            ExpTechRealtimeParser.isFresh(incident)&&SeismicAlertNotifier.mayAnnounce(ctx,incident)&&enabled(ctx,"eew_voice_enabled")&&
                (!critical||SeismicCriticalMode.route(ctx,scenario,forVoice=true)!=null)
        }
        // When the shaking is close, there is no time for a long sentence: say the essentials,
        // then count down the last seconds out loud (as KNY / DPIP do).
        val arrival=SeismicLocalPrediction.resolve(incident,place).arrivalAtMs
        val left=arrival?.let{it-System.currentTimeMillis()}
        val local=SeismicLocalPrediction.resolve(incident,place).intensity
        val lang=io.atmos.weather.ui.I18n.current
        val text=if(!EewVoiceText.mandarin(lang))EewVoiceText.warning(lang,incident.magnitude,local,left?.let{kotlin.math.ceil(it/1000.0).toInt()})
            else if(left!=null&&left in 1..20_000)"地震！"+(local?.let{"${if(incident.localGrade!=null)"這裡" else place?.name?:"這裡"}預估${SeismicDisplayFormat.symbol(it).replace("−","弱").replace("+","強")}級，"}?:"")+"趴下、掩護、穩住！"
            else if(incident.localGrade!=null)"地震速報。"+SeismicDisplayFormat.magnitude(incident.magnitude)+"。"+(local?.let{"所在地推算${SeismicDisplayFormat.symbol(it).replace("−","弱").replace("+","強")}級。"}?:"")+"趴下、掩護、穩住。"
            else warning(incident,place)
        speakInternal(ctx,text,route,permitted)
        if(arrival!=null)countdown(ctx,arrival,route,permitted)
    }
    private var countdownTask:Runnable?=null
    /** Speaks 10…1 before the estimated arrival, then "搖晃抵達". Stopped by [stop]. */
    private fun countdown(ctx:Context,arrival:Long,route:SeismicAudioRoute?,permitted:()->Boolean) {
        countdownTask?.let{main.removeCallbacks(it)}
        val app=ctx.applicationContext
        val task=object:Runnable{
            var last=Int.MAX_VALUE
            override fun run() {
                val left=kotlin.math.ceil((arrival-System.currentTimeMillis())/1000.0).toInt()
                if(left<=-1||!permitted()){countdownTask=null;return}
                if(left in 0..10&&left<last){
                    last=left
                    speakNow(app,if(left==0)EewVoiceText.arrivedNow(io.atmos.weather.ui.I18n.current) else "$left",route)
                }
                main.postDelayed(this,200)
            }
        }
        countdownTask=task
        val startIn=(arrival-10_500-System.currentTimeMillis()).coerceAtLeast(0)
        main.postDelayed(task,startIn)
    }
    /** Interrupts whatever is being said: used for the countdown digits. */
    private fun speakNow(app:Context,text:String,route:SeismicAudioRoute?) {
        val tts=engine?:return
        tts.setAudioAttributes(AudioAttributes.Builder().setUsage(route?.usage?:AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        useLanguage(tts)
        tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"thinn_eq_count_${System.nanoTime()}")
    }
    fun speak(ctx:Context,message:String)=speakInternal(ctx,message,null){true}
    /** False in silent / vibrate / Do Not Disturb: drills and replays then stay quiet on purpose. */
    fun audible(ctx:Context):Boolean {
        val audio=ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notifications=ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return audio.ringerMode==AudioManager.RINGER_MODE_NORMAL&&notifications.currentInterruptionFilter==NotificationManager.INTERRUPTION_FILTER_ALL
    }
    private fun speakInternal(ctx:Context,message:String,route:SeismicAudioRoute?,permitted:()->Boolean) {
        val app=ctx.applicationContext
        val audio=app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notifications=app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Follow user silent/DND settings. This is not the government's PWS system.
        if(route==null&&(audio.ringerMode!=AudioManager.RINGER_MODE_NORMAL ||
            notifications.currentInterruptionFilter!=NotificationManager.INTERRUPTION_FILTER_ALL)) return
        main.post {
            val now=System.currentTimeMillis()
            if(message==lastSpoken && now-lastAt<6_000L) return@post
            queued=Utterance(message,route?.usage?:AudioAttributes.USAGE_NOTIFICATION_EVENT,permitted)
            engine?.let { speakQueued(it);return@post }
            if(starting) return@post
            starting=true
            // The most natural engine with a Mandarin voice stored on the phone, else the default one.
            io.atmos.weather.voice.V25TaiwanVoice.open(app,urgent=true) { prepared ->
                main.post {
                    starting=false
                    if(prepared!=null) {
                        prepared.setAudioAttributes(AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        engine=prepared
                        speakQueued(prepared)
                    } else queued=null
                }
            }
        }
    }
    fun stop() {main.post{queued=null;countdownTask?.let{main.removeCallbacks(it)};countdownTask=null;engine?.stop()}}
    private fun speakQueued(tts:TextToSpeech) {
        val request=queued ?: return
        queued=null
        if(!request.permitted())return
        val message=request.text
        lastSpoken=message
        lastAt=System.currentTimeMillis()
        tts.setAudioAttributes(AudioAttributes.Builder().setUsage(request.usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        if(useLanguage(tts))io.atmos.weather.voice.V25TaiwanVoice.say(tts,message,TextToSpeech.QUEUE_FLUSH,"thinn_eq_${System.nanoTime()}")
        else tts.speak(if(io.atmos.weather.ui.I18n.current==io.atmos.weather.ui.I18n.Lang.JA)message else io.atmos.weather.ui.I18n.t(message),
            TextToSpeech.QUEUE_FLUSH,null,"thinn_eq_${System.nanoTime()}")
    }
    private var voiceLang:io.atmos.weather.ui.I18n.Lang?=null
    /**
     * Points the engine at the phone's language. True for the Mandarin voice (the natural-speech
     * path), false for another language. A language the engine cannot speak falls back to English,
     * then to Mandarin, so a warning is never silent.
     */
    private fun useLanguage(tts:TextToSpeech):Boolean {
        val lang=io.atmos.weather.ui.I18n.current
        if(EewVoiceText.mandarin(lang)) {
            if(voiceLang!=null&&!EewVoiceText.mandarin(voiceLang!!))io.atmos.weather.voice.V25TaiwanVoice.configure(tts,urgent=true)
            voiceLang=lang;return true
        }
        if(voiceLang==lang)return false
        val ok=runCatching{tts.setLanguage(EewVoiceText.locale(lang))>=TextToSpeech.LANG_AVAILABLE}.getOrDefault(false)||
            runCatching{tts.setLanguage(Locale.ENGLISH)>=TextToSpeech.LANG_AVAILABLE}.getOrDefault(false)
        if(!ok){io.atmos.weather.voice.V25TaiwanVoice.configure(tts,urgent=true);voiceLang=io.atmos.weather.ui.I18n.Lang.ZH_TW;return true}
        voiceLang=lang
        return false
    }
}
