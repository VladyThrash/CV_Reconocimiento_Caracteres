package mx.uv.fiee.hanziguard.trazos

/** En qué trazo va el dibujo y cuánto lleva de él (0 a 1). */
data class Momento(val trazo: Int, val avance: Float, val terminado: Boolean)

/** Reparte el tiempo del dibujo: un trazo tras otro y al final el carácter completo se queda un rato. */
class LineaDeTiempo(private val duraciones: List<Float>) {
    /** Segundos hasta que se completa el último trazo. */
    val total: Float = ESPERA_INICIAL + duraciones.sum() + PAUSA * (duraciones.size - 1).coerceAtLeast(0)

    /** Segundos hasta que el modelo se retira solo. */
    val cierre: Float = total + PERMANENCIA

    fun en(segundo: Float): Momento {
        if (segundo >= total) return Momento(duraciones.lastIndex, 1f, true)
        var inicio = ESPERA_INICIAL
        for ((i, duracion) in duraciones.withIndex()) {
            if (segundo < inicio + duracion + PAUSA) {
                return Momento(i, ((segundo - inicio) / duracion).coerceIn(0f, 1f), false)
            }
            inicio += duracion + PAUSA
        }
        return Momento(duraciones.lastIndex, 1f, false)
    }

    companion object {
        const val ESPERA_INICIAL = 0.5f
        const val PAUSA = 0.25f
        const val PERMANENCIA = 6f

        /** Los trazos largos tardan más, dentro de un margen cómodo para seguirlos. */
        fun duracionDe(longitud: Float) = (0.25f + longitud * 1.2f).coerceIn(0.45f, 1.4f)
    }
}
