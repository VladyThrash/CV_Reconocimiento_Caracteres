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
import mx.uv.fiee.hanziguard.net.Reconocimiento
import mx.uv.fiee.hanziguard.net.Salud

enum class Conexion { COMPROBANDO, LISTO, SIN_MODELO, SIN_CONEXION }

data class EstadoEscaneo(
    val conexion: Conexion = Conexion.COMPROBANDO,
    val ultimo: Reconocimiento? = null,
    /** Carácter estable en varias lecturas seguidas. */
    val fijado: String? = null,
    val detalle: String? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val almacen = AlmacenAjustes(app)
    private val cliente = ClienteReconocimiento()
    private val motor = MotorPartida()
    private val estabilizador = Estabilizador()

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
        if (anteriores.servidor != nuevos.servidor) _escaneo.value = EstadoEscaneo()
    }

    private fun aplicarAlMotor(a: Ajustes) {
        motor.frecuencia = a.frecuencia
        motor.intrusionesActivas = a.intrusiones
    }

    // --- Partida ---

    fun avanzar(segundos: Float) {
        if (_pausa.value) return
        motor.avanzar(segundos, _escaneo.value.conexion == Conexion.LISTO)
        publicar()
    }

    fun pausar(activa: Boolean) {
        _pausa.value = activa
        if (activa) limpiarLectura()
    }

    fun reiniciar() {
        motor.reiniciar()
        _pausa.value = false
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
        if (nueva.fase == Fase.INTRUSION && _partida.value.fase != Fase.INTRUSION) limpiarLectura()
        _partida.value = nueva
    }

    private fun limpiarLectura() {
        estabilizador.reiniciar()
        _escaneo.update { it.copy(ultimo = null, fijado = null) }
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
            if (region == null || _pausa.value || a != _ajustes.value) return@launch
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
        }
    }

    private fun sinConexion(error: Throwable) {
        estabilizador.reiniciar()
        _escaneo.update {
            it.copy(conexion = Conexion.SIN_CONEXION, ultimo = null, fijado = null, detalle = error.message)
        }
    }
}
