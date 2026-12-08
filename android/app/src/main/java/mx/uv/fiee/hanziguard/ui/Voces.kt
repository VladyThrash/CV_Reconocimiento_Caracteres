package mx.uv.fiee.hanziguard.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import mx.uv.fiee.hanziguard.cine.Subtitulo
import mx.uv.fiee.hanziguard.cine.Voz
import java.util.Locale

/** Lee los subtítulos con la voz del teléfono. Si no hay voz en español, quedan solo escritos. */
class Voces(context: Context) {
    private var lista = false
    private var motor: TextToSpeech

    init {
        motor = TextToSpeech(context.applicationContext) { estado ->
            if (estado != TextToSpeech.SUCCESS) return@TextToSpeech
            lista = listOf("es-MX", "es-US", "es-ES").map(Locale::forLanguageTag)
                .any { motor.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
        }
    }

    fun decir(subtitulo: Subtitulo) {
        if (!lista || subtitulo.voz == Voz.TITULO) return
        // Mismo sintetizador para todos; cambian el tono y la velocidad
        val (tono, velocidad) = when (subtitulo.voz) {
            Voz.INTRUSO -> 0.45f to 0.9f
            Voz.VISOR -> 1.35f to 1.08f
            else -> 0.9f to 0.95f
        }
        motor.setPitch(tono)
        motor.setSpeechRate(velocidad)
        motor.speak(subtitulo.texto, TextToSpeech.QUEUE_FLUSH, null, "subtitulo")
    }

    fun callar() {
        motor.stop()
    }

    fun cerrar() {
        motor.shutdown()
    }
}
