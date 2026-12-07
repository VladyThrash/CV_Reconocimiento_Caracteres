package mx.uv.fiee.hanziguard

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import mx.uv.fiee.hanziguard.game.Frecuencia

enum class ModoTrazo(val api: String, val etiqueta: String) {
    PLUMA("pen", "Pluma"),
    PLUMON("marker", "Plumón"),
}

enum class Alfabeto(val api: String, val etiqueta: String) {
    HANZI("hanzi", "Hanzi"),
    ALFANUMERICO("alnum", "A-Z 0-9"),
    MIXTO("mixed", "Todo"),
}

data class Ajustes(
    val servidor: String,
    val modo: ModoTrazo = ModoTrazo.PLUMA,
    val alfabeto: Alfabeto = Alfabeto.HANZI,
    val intrusiones: Boolean = true,
    val frecuencia: Frecuencia = Frecuencia.MEDIA,
    val vibracion: Boolean = true,
)

class AlmacenAjustes(context: Context) {
    private val preferencias = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun leer(): Ajustes = Ajustes(
        servidor = preferencias.getString("servidor", null) ?: servidorPredeterminado(),
        modo = enumGuardado("modo", ModoTrazo.PLUMA),
        alfabeto = enumGuardado("alfabeto", Alfabeto.HANZI),
        intrusiones = preferencias.getBoolean("intrusiones", true),
        frecuencia = enumGuardado("frecuencia", Frecuencia.MEDIA),
        vibracion = preferencias.getBoolean("vibracion", true),
    )

    fun guardar(a: Ajustes) = preferencias.edit {
        putString("servidor", a.servidor)
        putString("modo", a.modo.name)
        putString("alfabeto", a.alfabeto.name)
        putBoolean("intrusiones", a.intrusiones)
        putString("frecuencia", a.frecuencia.name)
        putBoolean("vibracion", a.vibracion)
    }

    private inline fun <reified T : Enum<T>> enumGuardado(clave: String, porDefecto: T): T =
        enumValues<T>().firstOrNull { it.name == preferencias.getString(clave, null) } ?: porDefecto

    companion object {
        /** 10.0.2.2 es la computadora anfitriona vista desde el emulador; por USB se usa `adb reverse`. */
        fun servidorPredeterminado(): String {
            val emulador = Build.HARDWARE in listOf("ranchu", "goldfish")
            return if (emulador) "http://10.0.2.2:8000" else "http://127.0.0.1:8000"
        }
    }
}
