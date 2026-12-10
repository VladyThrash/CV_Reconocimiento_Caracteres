package mx.uv.fiee.hanziguard.gl

import kotlin.math.cos
import kotlin.math.sin

/** Cómo se dibuja el villano. */
enum class EstiloVillano(val etiqueta: String) {
    SOLIDO("Sólido"),
    HOLOGRAMA("Holograma"),
    ALAMBRICO("Alámbrico"),
}

/** Cámara en perspectiva que gira alrededor del centro de la escena (solo en la cinemática). */
data class CamaraCine(
    /** Giro alrededor del eje vertical, en grados (0 = de frente). */
    val orbita: Float,
    /** Grados sobre (+) o bajo (-) el centro. */
    val elevacion: Float,
    val distancia: Float,
    /** Altura del punto al que mira. */
    val alturaObjetivo: Float,
    /** Cuánto se adelanta ese punto sobre el eje z (0 = centro de la escena). */
    val objetivoZ: Float = 0f,
) {
    /** Posición (x, y, z) de la cámara en el mundo. */
    fun posicion(): FloatArray {
        val giro = Math.toRadians(orbita.toDouble())
        val alto = Math.toRadians(elevacion.toDouble())
        return floatArrayOf(
            (distancia * cos(alto) * sin(giro)).toFloat(),
            (alturaObjetivo + distancia * sin(alto)).toFloat(),
            (objetivoZ + distancia * cos(alto) * cos(giro)).toFloat(),
        )
    }
}

/** El héroe y los objetos de la cinemática; los números se interpolan entre fotogramas clave. */
data class Actores(
    val heroe: Boolean = false,
    /** Posición del héroe sobre el eje z; el villano está en 0. */
    val heroeZ: Float = 3.4f,
    /** Cuánto balancea las piernas (0 quieto, 1 caminando). */
    val caminar: Float = 0f,
    /** Brazo derecho levantado hacia el frente (0 a 1). */
    val brazo: Float = 0f,
    val escudo: Float = 0f,
    /** Recorrido del proyectil del villano hasta el escudo; solo se ve entre 0 y 1. */
    val ataque: Float = 0f,
    /** Recorrido del carácter robado hasta la boca del villano; solo se ve entre 0 y 1. */
    val robo: Float = 0f,
    /** Ojos rojos en la oscuridad (0 a 1); además atenúan el escenario. */
    val ojos: Float = 0f,
    /** Sacudida de la cámara (0 a 1). */
    val temblor: Float = 0f,
)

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
    /** null: encuadre fijo según [centroY] y [altura]. */
    val camaraCine: CamaraCine? = null,
    val opacidadLluvia: Float = 0.85f,
    /** Fracción visible del Archivo de caracteres (0 a 1). */
    val archivo: Float = 0f,
    val corrupcion: Float = 0f,
    /** Intensidad de la segunda luz, del color del tema (0 a 1). */
    val luzIntrusa: Float = 0f,
    /** Segundos que tarda la malla en pasar de un gesto a otro. */
    val duracionGesto: Float = 0.28f,
    /** Detiene todas las animaciones (pausa de la cinemática). */
    val congelada: Boolean = false,
    /** Modelo 3D del carácter escaneado; el avance lo marca [SceneView.segundoDibujo]. */
    val dibujo: DibujoEscena? = null,
    val actores: Actores = Actores(),
    /** Cuánto abre la boca el villano al hablar. */
    val boca: Float = 0f,
)
