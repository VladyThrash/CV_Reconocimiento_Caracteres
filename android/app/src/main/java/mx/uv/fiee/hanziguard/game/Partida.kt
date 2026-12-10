package mx.uv.fiee.hanziguard.game

import kotlin.random.Random

/** Carácter que el intruso puede exigir. Lista provisional hasta integrar la base de datos. */
data class Objetivo(val caracter: String, val pinyin: String, val significado: String)

val OBJETIVOS = listOf(
    Objetivo("人", "rén", "persona"),
    Objetivo("大", "dà", "grande"),
    Objetivo("中", "zhōng", "centro"),
    Objetivo("山", "shān", "montaña"),
    Objetivo("水", "shuǐ", "agua"),
    Objetivo("火", "huǒ", "fuego"),
    Objetivo("口", "kǒu", "boca"),
    Objetivo("木", "mù", "árbol, madera"),
    Objetivo("日", "rì", "sol, día"),
    Objetivo("月", "yuè", "luna, mes"),
    Objetivo("天", "tiān", "cielo, día"),
    Objetivo("我", "wǒ", "yo"),
    Objetivo("你", "nǐ", "tú"),
    Objetivo("好", "hǎo", "bueno, bien"),
)

enum class Fase { VIGILANCIA, INTRUSION, VICTORIA, DERROTA }

enum class Frecuencia(val etiqueta: String, val segundos: IntRange) {
    BAJA("Baja", 45..70),
    MEDIA("Media", 25..45),
    ALTA("Alta", 10..20),
}

enum class Suceso { INTRUSION, ATAQUE_REPELIDO, CARACTER_ERRONEO, TIEMPO_AGOTADO, INTRUSO_SE_RETIRA, VICTORIA, DERROTA }

data class Aviso(val suceso: Suceso, val numero: Int)

data class EstadoPartida(
    val fase: Fase = Fase.VIGILANCIA,
    val cortafuegos: Float = 100f,
    val intruso: Float = 100f,
    val objetivo: Objetivo? = null,
    val tiempoRestante: Float = 0f,
    val duracion: Float = 1f,
    /** false cuando la intrusión empezó sin reconocimiento disponible: no causa daño. */
    val conDano: Boolean = true,
    val aviso: Aviso? = null,
)

/**
 * Reglas del juego, sin dependencias de Android. El intruso interrumpe cada cierto tiempo y
 * exige un carácter; escanearlo le quita integridad, fallar o tardar daña el cortafuegos.
 */
class MotorPartida(private val azar: Random = Random.Default) {
    var frecuencia = Frecuencia.MEDIA
    var intrusionesActivas = true

    var estado = EstadoPartida()
        private set

    private var esperaIntrusion = 0f
    private val erroresPenalizados = mutableSetOf<String>()
    private var ultimoObjetivo: Objetivo? = null
    private var avisos = 0

    init {
        reiniciar()
    }

    fun reiniciar() {
        estado = EstadoPartida()
        erroresPenalizados.clear()
        // La primera intrusión llega pronto para presentar al antagonista
        esperaIntrusion = 12f
    }

    /**
     * @param reconocimientoDisponible true si el servidor responde y tiene el modelo cargado.
     * @param enEspera true mientras se muestra un carácter en 3D: no puede empezar una intrusión.
     */
    fun avanzar(segundos: Float, reconocimientoDisponible: Boolean, enEspera: Boolean = false) {
        when (estado.fase) {
            Fase.VIGILANCIA -> {
                estado = estado.copy(cortafuegos = (estado.cortafuegos + RECUPERACION * segundos).coerceAtMost(100f))
                if (!intrusionesActivas || enEspera) return
                esperaIntrusion -= segundos
                if (esperaIntrusion <= 0f) iniciarIntrusion(reconocimientoDisponible)
            }
            Fase.INTRUSION -> avanzarIntrusion(segundos, reconocimientoDisponible)
            Fase.VICTORIA, Fase.DERROTA -> Unit
        }
    }

    /** Da un respiro antes de la siguiente intrusión, sin adelantarla. */
    fun asegurarEspera(minimo: Float) {
        esperaIntrusion = maxOf(esperaIntrusion, minimo)
    }

    fun iniciarIntrusion(reconocimientoDisponible: Boolean) {
        if (estado.fase != Fase.VIGILANCIA) return
        val objetivo = OBJETIVOS.filter { it != ultimoObjetivo }.random(azar)
        ultimoObjetivo = objetivo
        erroresPenalizados.clear()
        val duracion = if (reconocimientoDisponible) DURACION else DURACION_SIN_DANO
        estado = estado.copy(
            fase = Fase.INTRUSION,
            objetivo = objetivo,
            tiempoRestante = duracion,
            duracion = duracion,
            conDano = reconocimientoDisponible,
            aviso = aviso(Suceso.INTRUSION),
        )
    }

    /** Registra un carácter ya estabilizado por el escáner. */
    fun fijar(caracter: String) {
        val objetivo = estado.objetivo
        if (estado.fase != Fase.INTRUSION || objetivo == null) return
        if (caracter == objetivo.caracter) {
            val intruso = (estado.intruso - DANO_AL_INTRUSO).coerceAtLeast(0f)
            if (intruso < 1f) {
                terminar(Fase.VICTORIA, Suceso.VICTORIA, intruso = 0f)
            } else {
                volverAVigilancia(Suceso.ATAQUE_REPELIDO, intruso = intruso)
            }
        } else if (estado.conDano && erroresPenalizados.add(caracter)) {
            val cortafuegos = estado.cortafuegos - DANO_POR_ERROR
            if (cortafuegos <= 0f) {
                terminar(Fase.DERROTA, Suceso.DERROTA, cortafuegos = 0f)
            } else {
                estado = estado.copy(cortafuegos = cortafuegos, aviso = aviso(Suceso.CARACTER_ERRONEO))
            }
        }
    }

    private fun avanzarIntrusion(segundos: Float, disponible: Boolean) {
        // Sin reconocimiento el jugador no puede defenderse: el tiempo corre pero no hay daño
        val danar = estado.conDano && disponible
        val restante = estado.tiempoRestante - segundos
        var cortafuegos = estado.cortafuegos
        if (danar) cortafuegos -= DRENAJE * segundos
        if (danar && restante <= 0f) cortafuegos -= DANO_POR_TIEMPO

        when {
            cortafuegos <= 0f -> terminar(Fase.DERROTA, Suceso.DERROTA, cortafuegos = 0f)
            restante <= 0f -> volverAVigilancia(
                if (danar) Suceso.TIEMPO_AGOTADO else Suceso.INTRUSO_SE_RETIRA,
                cortafuegos = cortafuegos,
            )
            else -> estado = estado.copy(tiempoRestante = restante, cortafuegos = cortafuegos)
        }
    }

    private fun volverAVigilancia(
        suceso: Suceso,
        intruso: Float = estado.intruso,
        cortafuegos: Float = estado.cortafuegos,
    ) {
        val rango = frecuencia.segundos
        esperaIntrusion = azar.nextInt(rango.first, rango.last + 1).toFloat()
        estado = estado.copy(
            fase = Fase.VIGILANCIA, objetivo = null, tiempoRestante = 0f,
            intruso = intruso, cortafuegos = cortafuegos, aviso = aviso(suceso),
        )
    }

    private fun terminar(
        fase: Fase,
        suceso: Suceso,
        intruso: Float = estado.intruso,
        cortafuegos: Float = estado.cortafuegos,
    ) {
        estado = estado.copy(
            fase = fase, objetivo = null, tiempoRestante = 0f,
            intruso = intruso, cortafuegos = cortafuegos, aviso = aviso(suceso),
        )
    }

    private fun aviso(suceso: Suceso) = Aviso(suceso, ++avisos)

    companion object {
        const val DURACION = 30f
        const val DURACION_SIN_DANO = 12f
        const val RECUPERACION = 1.5f
        const val DRENAJE = 1.0f
        const val DANO_POR_ERROR = 6f
        const val DANO_POR_TIEMPO = 20f
        const val DANO_AL_INTRUSO = 34f
    }
}
