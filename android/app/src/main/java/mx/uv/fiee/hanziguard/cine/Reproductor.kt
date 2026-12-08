package mx.uv.fiee.hanziguard.cine

import mx.uv.fiee.hanziguard.gl.Actores
import mx.uv.fiee.hanziguard.gl.CamaraCine

/** Lo que toca mostrar en un instante: la imagen interpolada y el subtítulo vigente. */
data class Cuadro(
    val acto: Int,
    val titulo: String,
    /** Segundos desde el inicio del acto. */
    val segundo: Float,
    val imagen: Fotograma,
    val subtitulo: Subtitulo?,
    /** Avance de toda la cinemática (0 a 1). */
    val avance: Float,
)

/**
 * Reloj de la cinemática a 60 cuadros por segundo, sin dependencias de Android. Los actos
 * esperan en una cola y cada uno tiene su lista de fotogramas clave.
 */
class Reproductor(private val guion: List<Acto>) {
    private val pendientes = ArrayDeque<Acto>()
    private lateinit var actual: Acto
    private var indice = 0
    private var cuadrosActo = 0
    private var cuadrosTotales = 0
    private var acumulado = 0f

    var pausado = false

    var terminado = false
        private set

    val duracionTotal = guion.fold(0f) { suma, acto -> suma + acto.duracion }

    init {
        require(guion.isNotEmpty())
        reiniciar()
    }

    fun reiniciar() {
        pendientes.clear()
        pendientes.addAll(guion)
        actual = pendientes.removeFirst()
        indice = 0
        cuadrosActo = 0
        cuadrosTotales = 0
        acumulado = 0f
        pausado = false
        terminado = false
    }

    /** Avanza el reloj; el tiempo real se consume en pasos fijos de 1/60 de segundo. */
    fun avanzar(segundos: Float) {
        if (pausado || terminado) return
        acumulado += segundos.coerceIn(0f, 0.25f)
        while (acumulado >= PASO && !terminado) {
            acumulado -= PASO
            cuadrosActo++
            cuadrosTotales++
            if (cuadrosActo >= cuadrosDe(actual)) siguienteActo()
        }
    }

    private fun siguienteActo() {
        val siguiente = pendientes.removeFirstOrNull()
        if (siguiente == null) {
            terminado = true
        } else {
            actual = siguiente
            indice++
            cuadrosActo = 0
        }
    }

    private fun cuadrosDe(acto: Acto) = (acto.duracion * CUADROS_POR_SEGUNDO).toInt()

    fun cuadro(): Cuadro {
        val segundo = cuadrosActo * PASO
        return Cuadro(
            acto = indice,
            titulo = actual.titulo,
            segundo = segundo,
            imagen = interpolar(actual.fotogramas, segundo),
            subtitulo = actual.subtitulos.firstOrNull { segundo >= it.desde && segundo < it.hasta },
            avance = (cuadrosTotales * PASO / duracionTotal).coerceIn(0f, 1f),
        )
    }

    companion object {
        const val CUADROS_POR_SEGUNDO = 60
        const val PASO = 1f / CUADROS_POR_SEGUNDO

        /**
         * Cámara e intensidades se suavizan entre los dos fotogramas clave vecinos; el villano,
         * su gesto y la alerta cambian al llegar a cada uno (el gesto lo anima la malla).
         */
        fun interpolar(fotogramas: List<Fotograma>, segundo: Float): Fotograma {
            val i = fotogramas.indexOfLast { it.segundo <= segundo }.coerceAtLeast(0)
            val a = fotogramas[i]
            val b = fotogramas.getOrNull(i + 1) ?: return a
            val t = ((segundo - a.segundo) / (b.segundo - a.segundo)).coerceIn(0f, 1f)
            val s = t * t * (3f - 2f * t)
            fun mezcla(x: Float, y: Float) = x + (y - x) * s
            return a.copy(
                segundo = segundo,
                camara = CamaraCine(
                    mezcla(a.camara.orbita, b.camara.orbita),
                    mezcla(a.camara.elevacion, b.camara.elevacion),
                    mezcla(a.camara.distancia, b.camara.distancia),
                    mezcla(a.camara.alturaObjetivo, b.camara.alturaObjetivo),
                    mezcla(a.camara.objetivoZ, b.camara.objetivoZ),
                ),
                actores = Actores(
                    heroe = a.actores.heroe,
                    heroeZ = mezcla(a.actores.heroeZ, b.actores.heroeZ),
                    caminar = mezcla(a.actores.caminar, b.actores.caminar),
                    brazo = mezcla(a.actores.brazo, b.actores.brazo),
                    escudo = mezcla(a.actores.escudo, b.actores.escudo),
                    ataque = mezcla(a.actores.ataque, b.actores.ataque),
                    robo = mezcla(a.actores.robo, b.actores.robo),
                    ojos = mezcla(a.actores.ojos, b.actores.ojos),
                    temblor = mezcla(a.actores.temblor, b.actores.temblor),
                ),
                glitch = mezcla(a.glitch, b.glitch),
                archivo = mezcla(a.archivo, b.archivo),
                corrupcion = mezcla(a.corrupcion, b.corrupcion),
                luzIntrusa = mezcla(a.luzIntrusa, b.luzIntrusa),
                lluvia = mezcla(a.lluvia, b.lluvia),
            )
        }
    }
}
