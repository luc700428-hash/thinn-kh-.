package io.atmos.weather.earthquake
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide

/** Authenticated FCM and SSE share filtering, deduplication, notification and foreground display. */
object SeismicAlertNotifier {
    fun mayAnnounce(ctx:Context,e:EewIncident):Boolean {
        val scenario=SeismicAlertDelivery.scenario(ctx,e)
        val channel=(ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotificationChannel(SeismicAlertPolicy.channelId(ctx,scenario))
        return PermissionGuide.canNotify(ctx)&&SeismicAlertPolicy.alertEnabled(ctx,scenario)&&SeismicAlertThreshold.accepts(ctx,e)&&channel?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    fun deliver(ctx:Context,e:EewIncident,requested:SeismicAlertPolicy.Scenario):Boolean {
        if(!requested.name.startsWith("EEW"))return false
        val scenario=if(requested==SeismicAlertPolicy.Scenario.EEW_UPDATE&&!SeismicAlertDelivery.hasDelivered(ctx,e))SeismicAlertPolicy.Scenario.EEW_FIRST else requested
        if(!SeismicAlertPolicy.alertEnabled(ctx,scenario)||!SeismicAlertThreshold.accepts(ctx,e))return false
        val ticket=SeismicAlertDelivery.publish(ctx,e,scenario=scenario)?:return false
        SeismicPopup.launch(ctx,ticket)
        if(!PermissionGuide.canNotify(ctx))return true
        SeismicAlertPolicy.ensureChannels(ctx)
        val channel=SeismicAlertPolicy.channelId(ctx,scenario)
        if((ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotificationChannel(channel)?.importance==NotificationManager.IMPORTANCE_NONE)return true
        val local=SeismicAlertThreshold.local(e.localIntensityByCounty,SeismicUserLocation.current(ctx)?.name)
        val estimate=if(local==null)SeismicCountyEstimate.forPlace(SeismicCountyEstimate.view(e),SeismicUserLocation.current(ctx)?.name) else null
        val title="收到地震速報 · 慎防強烈搖晃"
        val detail="${SeismicDisplayFormat.location(e.epicenter)} · ${SeismicDisplayFormat.magnitude(e.magnitude)} · "+(e.localGrade?.let{"所在地推算 ${SeismicDisplayFormat.symbol(it)} 級"}
            ?:local?.let{"所在地預估 ${SeismicDisplayFormat.symbol(it)} 級"}
            ?:estimate?.let{"所在地推算 ${SeismicDisplayFormat.symbol(it)} 級"}?:"所在地震度待來源提供")
        val pi=SeismicAlertDelivery.pendingIntent(ctx,ticket)
        val builder=NotificationCompat.Builder(ctx,channel).setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(io.atmos.weather.ui.I18n.t(title)).setContentText(io.atmos.weather.ui.I18n.t(detail)).setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t("$detail\n趴下、掩護、穩住 · ${e.source} 第 ${e.serial} 報\n"+(if(e.localGrade!=null)"所在地震度與到達時間為本機推算，請以當地政府警報為準" else "第三方速報，非政府災防告警訊息"))))
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setAutoCancel(true).setContentIntent(pi)
            .setTimeoutAfter((SeismicAlertDelivery.expires(e)-SeismicClock.now()).coerceIn(1,120_000))
        // Live Update: while shaking is still on its way, the chip counts down to its arrival here.
        // The source hardly ever sends the time for a county: then it is the one worked out here, as on the warning page.
        val arrival=e.localArrivalAtMs?:SeismicLocalPrediction.resolve(e,SeismicUserLocation.current(ctx)).arrivalAtMs
        if(arrival!=null&&arrival>SeismicClock.now())
            io.atmos.weather.notifications.LiveUpdates.promote(builder.setAutoCancel(false),null,arrival,io.atmos.weather.notifications.SurfacePreferences.Group.EEW,ctx)
        else io.atmos.weather.notifications.LiveUpdates.promote(builder.setAutoCancel(false),"地震速報",null,io.atmos.weather.notifications.SurfacePreferences.Group.EEW,ctx)
        if(SeismicAlertDelivery.mayUseFullScreen(ctx)&&(ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotificationChannel(channel)?.importance?.let{it>=NotificationManager.IMPORTANCE_HIGH}==true)builder.setFullScreenIntent(pi,true)
        val sent=runCatching{WeatherNotificationDispatcher.post(ctx,29200,builder.build(),title,detail,XiaomiFocusBridge.Kind.SEISMIC_EEW)}.isSuccess
        if(!sent)return true // Permission may have changed between checking and posting.
        SeismicAlertDelivery.markNotification(ctx,ticket.key)
        SeismicSound.stop() // Stop a local drill/replay before the real event tone.
        SeismicContinuousWarning.start(ctx,e,scenario)
        SeismicTorch.start(ctx,local?:e.localGrade)
        SeismicCare.vibrate(ctx,local?:e.localGrade)
        io.atmos.weather.voice.NaturalVoiceHub.interruptForEarthquake()
        if(SeismicSpeech.enabled(ctx,"eew_voice_enabled"))SeismicSpeech.speakWarning(ctx,e,SeismicUserLocation.current(ctx))
        return true
    }
}
