package mx.uv.fiee.hanziguard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.uv.fiee.hanziguard.camera.AnalizadorCuadros
import mx.uv.fiee.hanziguard.game.EstadoPartida
import mx.uv.fiee.hanziguard.game.Estabilizador
import mx.uv.fiee.hanziguard.game.Fase
import mx.uv.fiee.hanziguard.game.MotorPartida
import mx.uv.fiee.hanziguard.net.ClienteReconocimiento
import mx.uv.fiee.hanziguard.net.Ficha
import mx.uv.fiee.hanziguard.net.Reconocimiento
import mx.uv.fiee.hanziguard.net.Salud
import mx.uv.fiee.hanziguard.trazos.GeometriaCaracter
import mx.uv.fiee.hanziguard.trazos.construir

enum class Conexion { COMPROBANDO, LISTO, SIN_MODELO, SIN_CONEXION }

data class EstadoEscaneo(
    val conexion: Conexion = Conexion.COMPROBANDO,
    val ultimo: Reconocimiento? = null,
    /** Carácter estable en varias lecturas seguidas. */
    val fijado: String? = null,
    val detalle: String? = null,
    /** Ficha del último carácter fijado. */
    val consulta: ConsultaFicha? = null,
)

/** Ficha pedida a la base de datos; sin [ficha] ni [mensaje] significa que está en camino. */
data class ConsultaFicha(
    val caracter: String,
    val ficha: Ficha? = null,
    val mensaje: String? = null,
    val momento: Long = 0L,
)

/** Carácter en 3D que se está escribiendo; mientras existe no se escanea ni llegan intrusiones. */
data class DibujoTrazos(val geometria: GeometriaCaracter, val trazo: Int = 0, val terminado: Boolean = false)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val almacen = AlmacenAjustes(app)
    private val cliente = ClienteReconocimiento()
    private val motor = MotorPartida()
    private val estabilizador = Estabilizador()
    private val fichas = HashMap<String, Ficha>()
    private val modelos = HashMap<String, GeometriaCaracter>()

    private val _dibujo = MutableStateFlow<DibujoTrazos?>(null)
    val dibujo: StateFlow<DibujoTrazos?> = _dibujo.asStateFlow()

    /** Reloj del dibujo; se lee en cada cuadro, por eso no es un flujo. */
    var segundoDibujo = 0f
        private set
    /** Último carácter mostrado en 3D: no se repite solo mientras siga enfocado. */
    private var dibujado: String? = null
    private var pidiendoTrazos: String? = null
    private var falloTrazos = 0L
    private var finIntrusion = 0L

    private val _ajustes = MutableStateFlow(almacen.leer())
    val ajustes: StateFlow<Ajustes> = _ajustes.asStateFlow()

    private val _partida = MutableStateFlow(motor.estado)
    val partida: StateFlow<EstadoPartida> = _partida.asStateFlow()

    private val _escaneo = MutableStateFlow(EstadoEscaneo())
    val escaneo: StateFlow<EstadoEscaneo> = _escaneo.asStateFlow()

    private val _pausa = MutableStateFlow(false)
    val pausa: StateFlow<Boolean> = _pausa.asStateFlow()

    /** Región que debe analizar la cámara; null detiene el envío de cuadros. */
    @Volatile
    var region: AnalizadorCuadros.SolicitudRegion? = null

    init {
        aplicarAlMotor(_ajustes.value)
    }

    fun cambiarAjustes(nuevos: Ajustes) {
        val anteriores = _ajustes.value
        _ajustes.value = nuevos
        almacen.guardar(nuevos)
        aplicarAlMotor(nuevos)
        if (anteriores.modo != nuevos.modo || anteriores.alfabeto != nuevos.alfabeto) limpiarLectura()
        if (anteriores.servidor != nuevos.servidor) {
            fichas.clear()
            modelos.clear()
            olvidarDibujo()
            _escaneo.value = EstadoEscaneo()
        }
    }

    private fun aplicarAlMotor(a: Ajustes) {
        motor.frecuencia = a.frecuencia
        motor.intrusionesActivas = a.intrusiones
    }

    // --- Partida ---

    fun avanzar(segundos: Float) {
        if (_pausa.value) return
        motor.avanzar(
            segundos, _escaneo.value.conexion == Conexion.LISTO,
            enEspera = _dibujo.value != null || pidiendoTrazos != null,
        )
        publicar()
    }

    fun pausar(activa: Boolean) {
        _pausa.value = activa
        if (activa) limpiarLectura()
    }

    fun reiniciar() {
        motor.reiniciar()
        _pausa.value = false
        olvidarDibujo()
        limpiarLectura()
        publicar()
    }

    fun forzarIntrusion() {
        _pausa.value = false
        motor.iniciarIntrusion(_escaneo.value.conexion == Conexion.LISTO)
        publicar()
    }

    private fun publicar() {
        val nueva = motor.estado
        // Al empezar una intrusión no cuenta lo que ya estaba enfocado
        if (nueva.fase == Fase.INTRUSION && _partida.value.fase != Fase.INTRUSION) {
            olvidarDibujo()
            limpiarLectura()
        }
        if (nueva.fase != Fase.INTRUSION && _partida.value.fase == Fase.INTRUSION) {
            finIntrusion = System.currentTimeMillis()
        }
        _partida.value = nueva
    }

    private fun limpiarLectura() {
        estabilizador.reiniciar()
        // Al pausar durante un dibujo se conserva su ficha para continuar donde iba
        _escaneo.update { it.copy(ultimo = null, fijado = null, consulta = it.consulta.takeIf { _dibujo.value != null }) }
    }

    // --- Modelo 3D de trazos ---

    /** Petición del jugador desde la ficha. */
    fun verTrazos() {
        val caracter = _escaneo.value.consulta?.caracter ?: return
        falloTrazos = 0L
        mostrarTrazos(caracter)
    }

    fun repetirDibujo() {
        segundoDibujo = 0f
        _dibujo.update { it?.copy(trazo = 0, terminado = false) }
    }

    fun cerrarDibujo() {
        if (_dibujo.value == null) return
        _dibujo.value = null
        motor.asegurarEspera(RESPIRO_TRAS_DIBUJO)
        estabilizador.reiniciar()
        _escaneo.update { it.copy(ultimo = null, fijado = null) }
    }

    fun avanzarDibujo(segundos: Float) {
        val actual = _dibujo.value ?: return
        if (_pausa.value) return
        segundoDibujo += segundos
        val linea = actual.geometria.linea
        if (segundoDibujo >= linea.cierre) {
            cerrarDibujo()
            return
        }
        val momento = linea.en(segundoDibujo)
        _dibujo.value = actual.copy(trazo = momento.trazo, terminado = momento.terminado)
    }

    private fun olvidarDibujo() {
        _dibujo.value = null
        dibujado = null
    }

    private fun mostrarTrazos(caracter: String) {
        if (pidiendoTrazos != null) return
        modelos[caracter]?.let {
            iniciarDibujo(it)
            return
        }
        if (System.currentTimeMillis() - falloTrazos < REINTENTO_FICHA_MS) return
        pidiendoTrazos = caracter
        val servidor = _ajustes.value.servidor
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) {
                runCatching {
                    cliente.trazos(servidor, caracter)?.let { construir(it.caracter, it.contornos, it.medianas) }
                }
            }
            pidiendoTrazos = null
            if (servidor != _ajustes.value.servidor) return@launch
            val modelo = resultado.getOrNull()
            when {
                modelo != null -> {
                    modelos[caracter] = modelo
                    // Solo si mientras tanto no cambió lo que se está mirando
                    if (_escaneo.value.consulta?.caracter == caracter) iniciarDibujo(modelo)
                }
                resultado.isSuccess -> dibujado = caracter
                else -> falloTrazos = System.currentTimeMillis()
            }
        }
    }

    private fun iniciarDibujo(modelo: GeometriaCaracter) {
        if (_pausa.value || region == null || _partida.value.fase != Fase.VIGILANCIA) return
        segundoDibujo = 0f
        dibujado = modelo.caracter
        _dibujo.value = DibujoTrazos(modelo)
    }

    // --- Servidor ---

    suspend fun consultarSalud(servidor: String): Result<Salud> =
        withContext(Dispatchers.IO) { runCatching { cliente.salud(servidor) } }

    suspend fun comprobarServidor() {
        val servidor = _ajustes.value.servidor
        val resultado = consultarSalud(servidor)
        if (servidor != _ajustes.value.servidor) return
        resultado.fold(
            onSuccess = { salud ->
                _escaneo.update {
                    it.copy(
                        conexion = if (salud.modeloCargado) Conexion.LISTO else Conexion.SIN_MODELO,
                        detalle = salud.detalle,
                    )
                }
            },
            onFailure = { error -> sinConexion(error) },
        )
    }

    /** Se llama desde el hilo de análisis de la cámara y bloquea hasta tener respuesta. */
    fun enviarCuadro(jpeg: ByteArray) {
        val a = _ajustes.value
        val resultado = runCatching { cliente.reconocer(a.servidor, jpeg, a.modo.api, a.alfabeto.api) }
        viewModelScope.launch {
            // Se descartan respuestas que llegan en pausa, fuera del escáner o con otros ajustes
            if (region == null || _pausa.value || _dibujo.value != null || a != _ajustes.value) return@launch
            resultado.fold(onSuccess = ::recibir, onFailure = ::sinConexion)
        }
    }

    private fun recibir(r: Reconocimiento) {
        val principal = r.principal
        val fijado = estabilizador.observar(principal?.caracter, principal?.confianza ?: 0f)
        _escaneo.update {
            it.copy(
                conexion = if (r.modeloCargado) Conexion.LISTO else Conexion.SIN_MODELO,
                ultimo = r,
                fijado = fijado,
                detalle = null,
            )
        }
        if (fijado != null) {
            motor.fijar(fijado)
            publicar()
            consultarFicha(fijado)
            // Durante una intrusión solo hay ficha; tras repelerla se espera a que el intruso se vaya
            if (_partida.value.fase == Fase.VIGILANCIA && fijado != dibujado &&
                System.currentTimeMillis() - finIntrusion >= PAUSA_TRAS_INTRUSION_MS
            ) {
                mostrarTrazos(fijado)
            }
        }
    }

    private fun consultarFicha(caracter: String) {
        val actual = _escaneo.value.consulta
        if (actual?.caracter == caracter) {
            // Ya está en pantalla o en camino; si falló, se reintenta pasados unos segundos
            val fallo = actual.mensaje != null
            if (!fallo || System.currentTimeMillis() - actual.momento < REINTENTO_FICHA_MS) return
        }
        val guardada = fichas[caracter]
        _escaneo.update { it.copy(consulta = ConsultaFicha(caracter, guardada)) }
        if (guardada != null) return

        val servidor = _ajustes.value.servidor
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) { runCatching { cliente.ficha(servidor, caracter) } }
            if (servidor != _ajustes.value.servidor) return@launch
            val ficha = resultado.getOrNull()
            if (ficha != null) fichas[caracter] = ficha
            val mensaje = when {
                ficha != null -> null
                resultado.isSuccess -> "No hay ficha para este carácter."
                else -> resultado.exceptionOrNull()?.message ?: "No se pudo consultar la ficha."
            }
            _escaneo.update {
                if (it.consulta?.caracter != caracter) it
                else it.copy(consulta = ConsultaFicha(caracter, ficha, mensaje, System.currentTimeMillis()))
            }
        }
    }

    private fun sinConexion(error: Throwable) {
        estabilizador.reiniciar()
        _escaneo.update {
            it.copy(conexion = Conexion.SIN_CONEXION, ultimo = null, fijado = null, detalle = error.message)
        }
    }

    private companion object {
        const val REINTENTO_FICHA_MS = 5_000L
        const val PAUSA_TRAS_INTRUSION_MS = 2_500L
        const val RESPIRO_TRAS_DIBUJO = 5f
    }
}
