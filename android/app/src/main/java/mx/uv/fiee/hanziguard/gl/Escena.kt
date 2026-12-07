package mx.uv.fiee.hanziguard.gl

/** Cómo se dibuja el villano. */
enum class EstiloVillano(val etiqueta: String) {
    SOLIDO("Sólido"),
    HOLOGRAMA("Holograma"),
    ALAMBRICO("Alámbrico"),
}

/**
 * Descripción inmutable de lo que debe mostrar la capa OpenGL. La interfaz la reemplaza
 * completa y el hilo de dibujo la lee en cada cuadro.
 */
data class Escena(
    val camaraVisible: Boolean = false,
    val villanoVisible: Boolean = false,
    /** Centro vertical del villano en coordenadas normalizadas (-1 abajo, 1 arriba). */
    val centroY: Float = 0f,
    /** Altura del villano respecto a la altura de la pantalla (0 a 1). */
    val altura: Float = 0.4f,
    val expresion: Expresion = Expresion.NEUTRO,
    val giroX: Float = 0f,
    val giroY: Float = 0f,
    val balanceo: Boolean = true,
    val estilo: EstiloVillano = EstiloVillano.SOLIDO,
    val capucha: Boolean = true,
    val textura: Boolean = true,
    val lluvia: Boolean = false,
    /** Intensidad de la interferencia (0 a 1). */
    val glitch: Float = 0f,
    /** false: tema cian de operación normal; true: alerta carmesí. */
    val alerta: Boolean = false,
    /** Cambia cada vez que el villano recibe un golpe. */
    val impacto: Int = 0,
)
