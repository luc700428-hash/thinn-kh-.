package io.atmos.weather.earthquake

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** A private, user-initiated practice voice. Never creates an EEW notification.
 * It can be immediately shut down without stopping an independent real EEW voice.
 */
class SeismicTrainingVoice(context: Context, incident: EewIncident, place:SeismicPlace?) {
    private val active = AtomicBoolean(true)
    private var engine: TextToSpeech? = null
    init {
        val audio=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if(audio.ringerMode==AudioManager.RINGER_MODE_NORMAL &&
            nm.currentInterruptionFilter==NotificationManager.INTERRUPTION_FILTER_ALL) {
            io.atmos.weather.voice.V25TaiwanVoice.open(context,urgent=false) { tts ->
                if(!active.get()) { tts?.shutdown() }
                else if(tts!=null) {
                    engine=tts
                    tts.setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    val lang=io.atmos.weather.ui.I18n.current
                    if(!EewVoiceText.mandarin(lang)) {
                        // The phone's language, like a real warning.
                        val ok=runCatching{tts.setLanguage(EewVoiceText.locale(lang))>=TextToSpeech.LANG_AVAILABLE}.getOrDefault(false)
                        if(!ok)runCatching{tts.setLanguage(Locale.ENGLISH)}
                        tts.speak(EewVoiceText.practice(lang,SeismicLocalPrediction.resolve(incident,place).intensity),
                            TextToSpeech.QUEUE_FLUSH,null,"thinn_practice_only")
                    } else {
                        val narration=if(ChiChi921.isScenario(incident))ChiChi921.trainingNarration(incident,place)
                            else "收到地震速報！慎防強烈搖晃！這是本機虛構模擬演練，並非真實地震。"+
                                SeismicSpeech.warning(incident,place).substringAfter("趴下、掩護、穩住！")
                        io.atmos.weather.voice.V25TaiwanVoice.say(tts,narration,TextToSpeech.QUEUE_FLUSH,"thinn_practice_only")
                    }
                }
            }
        }
    }
    fun stop() {
        active.set(false)
        engine?.stop()
        engine?.shutdown()
        engine=null
    }
}
