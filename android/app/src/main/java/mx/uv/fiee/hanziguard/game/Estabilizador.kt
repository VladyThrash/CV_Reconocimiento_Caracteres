package mx.uv.fiee.hanziguard.game

/**
 * Evita que una lectura aislada cuente: un carácter queda "fijado" cuando es el primer
 * candidato, con confianza suficiente, en varias respuestas consecutivas.
 */
class Estabilizador(
    private val umbral: Float = UMBRAL,
    private val repeticiones: Int = REPETICIONES,
) {
    private var candidato: String? = null
    private var cuenta = 0

    /** Devuelve el carácter fijado, o null si todavía no hay una lectura estable. */
    fun observar(caracter: String?, confianza: Float): String? {
        if (caracter == null || confianza < umbral) {
            reiniciar()
            return null
        }
        cuenta = if (caracter == candidato) cuenta + 1 else 1
        candidato = caracter
        return caracter.takeIf { cuenta >= repeticiones }
    }

    fun reiniciar() {
        candidato = null
        cuenta = 0
    }

    companion object {
        const val UMBRAL = 0.45f
        const val REPETICIONES = 2
    }
}
