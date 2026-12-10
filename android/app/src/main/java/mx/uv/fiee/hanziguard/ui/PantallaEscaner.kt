package mx.uv.fiee.hanziguard.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import mx.uv.fiee.hanziguard.AppViewModel
import mx.uv.fiee.hanziguard.Conexion
import mx.uv.fiee.hanziguard.ConsultaFicha
import mx.uv.fiee.hanziguard.DibujoTrazos
import mx.uv.fiee.hanziguard.EstadoEscaneo
import mx.uv.fiee.hanziguard.camera.AnalizadorCuadros
import mx.uv.fiee.hanziguard.camera.ControladorCamara
import mx.uv.fiee.hanziguard.camera.Rectangulo
import mx.uv.fiee.hanziguard.game.EstadoPartida
import mx.uv.fiee.hanziguard.game.Fase
import mx.uv.fiee.hanziguard.game.Suceso
import mx.uv.fiee.hanziguard.gl.DibujoEscena
import mx.uv.fiee.hanziguard.gl.Escena
import mx.uv.fiee.hanziguard.gl.EstiloVillano
import mx.uv.fiee.hanziguard.gl.Expresion
import mx.uv.fiee.hanziguard.gl.SceneView
import mx.uv.fiee.hanziguard.net.Parte
import kotlin.math.min
import kotlin.math.sin

/** Posición de la retícula como fracción de la pantalla. */
private const val CENTRO_RETICULA_Y = 0.555f
private const val ANCHO_RETICULA = 0.70f
private const val ALTO_MAXIMO_RETICULA = 0.31f

@Composable
fun PantallaEscaner(vm: AppViewModel, vistaGl: SceneView, alSalir: () -> Unit, alAjustes: () -> Unit) {
    val context = LocalContext.current
    var camara by remember { mutableStateOf(Permisos.concedido(context, Permisos.CAMARA)) }
    var redLocal by remember { mutableStateOf(Permisos.concedido(context, Permisos.redLocal)) }
    fun revisar() {
        camara = Permisos.concedido(context, Permisos.CAMARA)
        redLocal = Permisos.concedido(context, Permisos.redLocal)
    }
    val solicitar = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        revisar()
    }
    fun pedir() {
        val faltan = Permisos.faltantes(context)
        if (faltan.isNotEmpty()) solicitar.launch(faltan)
    }
    LaunchedEffect(Unit) { pedir() }
    // Los permisos pueden concederse desde los ajustes del sistema
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revisar() }

    if (camara) {
        Visor(vm, vistaGl, alSalir, alAjustes, alPedirRedLocal = if (redLocal) null else ::pedir)
    } else {
        BackHandler(onBack = alSalir)
        SideEffect { vistaGl.escena = Escena() }
        SinPermiso(
            alPedir = ::pedir,
            alAbrirAjustes = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
            alSalir = alSalir,
        )
    }
}

@Composable
private fun SinPermiso(alPedir: () -> Unit, alAbrirAjustes: () -> Unit, alSalir: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        PanelNeon(Modifier.fillMaxWidth()) {
            TextoHud("VISOR SIN CÁMARA", color = Colores.Cian, tamano = 18, negrita = true)
            Spacer(Modifier.height(8.dp))
            TextoHud("El Analista necesita la cámara para escanear caracteres. Las imágenes solo se envían a tu servidor.")
        }
        BotonNeon("PERMITIR CÁMARA", alPedir, Modifier.fillMaxWidth(), relleno = true)
        BotonNeon("ABRIR AJUSTES DEL SISTEMA", alAbrirAjustes, Modifier.fillMaxWidth())
        BotonNeon("VOLVER AL MENÚ", alSalir, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Visor(
    vm: AppViewModel,
    vistaGl: SceneView,
    alSalir: () -> Unit,
    alAjustes: () -> Unit,
    alPedirRedLocal: (() -> Unit)?,
) {
    val context = LocalContext.current
    val dueno = LocalLifecycleOwner.current
    val partida by vm.partida.collectAsStateWithLifecycle()
    val escaneo by vm.escaneo.collectAsStateWithLifecycle()
    val pausa by vm.pausa.collectAsStateWithLifecycle()
    val ajustes by vm.ajustes.collectAsStateWithLifecycle()
    val dibujo by vm.dibujo.collectAsStateWithLifecycle()
    val terminada = partida.fase == Fase.VICTORIA || partida.fase == Fase.DERROTA

    var linterna by remember { mutableStateOf(false) }
    var hayLinterna by remember { mutableStateOf(false) }
    var errorCamara by remember { mutableStateOf<String?>(null) }
    val camara = remember { ControladorCamara(context.applicationContext) }
    val analizador = remember { AnalizadorCuadros(region = { vm.region }, enviar = vm::enviarCuadro) }

    DisposableEffect(dueno) {
        camara.iniciar(dueno, vistaGl, analizador, alIniciar = { hayLinterna = it }, alFallar = { errorCamara = it })
        onDispose {
            vm.region = null
            camara.liberar()
        }
    }
    LaunchedEffect(linterna, hayLinterna) { camara.linterna(linterna) }

    val vistaAndroid = LocalView.current
    DisposableEffect(Unit) {
        vistaAndroid.keepScreenOn = true
        onDispose { vistaAndroid.keepScreenOn = false }
    }

    // Reloj del juego: solo corre con la pantalla visible
    LaunchedEffect(dueno) {
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var anterior = withFrameNanos { it }
            while (true) {
                delay(80)
                val ahora = withFrameNanos { it }
                vm.avanzar(((ahora - anterior) / 1e9f).coerceAtMost(0.5f))
                anterior = ahora
            }
        }
    }
    LaunchedEffect(dueno, ajustes.servidor) {
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                vm.comprobarServidor()
                delay(if (vm.escaneo.value.conexion == Conexion.LISTO) 10_000 else 3_000)
            }
        }
    }
    // Reloj del dibujo de trazos: avanza en cada cuadro
    val dibujando = dibujo != null
    LaunchedEffect(dueno, dibujando) {
        if (!dibujando) return@LaunchedEffect
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var anterior = withFrameNanos { it }
            while (true) {
                val ahora = withFrameNanos { it }
                vm.avanzarDibujo(((ahora - anterior) / 1e9f).coerceAtMost(0.1f))
                vistaGl.segundoDibujo = vm.segundoDibujo
                anterior = ahora
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (!terminada) vm.pausar(true) }
    BackHandler {
        when {
            pausa || terminada -> alSalir()
            dibujando -> vm.cerrarDibujo()
            else -> vm.pausar(true)
        }
    }

    val aviso = useAvisoTemporal(partida)
    Vibraciones(partida, ajustes.vibracion)
    val escena = escenaDelEscaner(partida, aviso)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val densidad = LocalDensity.current
        val ancho = constraints.maxWidth
        val alto = constraints.maxHeight
        val lado = min(ancho * ANCHO_RETICULA, alto * ALTO_MAXIMO_RETICULA)
        val izquierda = (ancho - lado) / 2f
        val arriba = alto * CENTRO_RETICULA_Y - lado / 2f
        val activa = !pausa && !terminada
        val modelo = dibujo?.let { DibujoEscena(it.geometria, 1f - 2f * CENTRO_RETICULA_Y, lado / alto) }

        SideEffect {
            vistaGl.segundoDibujo = vm.segundoDibujo
            vistaGl.escena = escena.copy(dibujo = modelo)
            // Con el modelo en pantalla no se escanea: cambiaría la ficha a mitad del dibujo
            vm.region = if (!activa || dibujando) null else AnalizadorCuadros.SolicitudRegion(
                Rectangulo(izquierda / ancho, arriba / alto, lado / ancho, lado / alto), ancho, alto,
            )
        }

        val alerta = partida.fase == Fase.INTRUSION
        val acento = if (alerta) Colores.Carmesi else Colores.Cian
        LineasEscaneo(acento, Modifier.fillMaxSize())
        if (activa && !dibujando) Reticula(izquierda, arriba, lado, escaneo, partida, acento)
        // Sombra superior: mantiene legible el visor sobre papel blanco o escenas claras
        Box(
            Modifier.fillMaxWidth().height(150.dp)
                .background(Brush.verticalGradient(0f to Color(0xF2050B12), 0.7f to Color(0xCC050B12), 1f to Color.Transparent)),
        )

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BotonNeon("‹ MENÚ", alSalir, color = acento)
                Spacer(Modifier.width(8.dp))
                EstadoServidor(escaneo.conexion, Modifier.weight(1f), alAjustes)
                Spacer(Modifier.width(8.dp))
                BotonNeon("II", { vm.pausar(true) }, color = acento, habilitado = !terminada)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BarraEnergia("CORTAFUEGOS", partida.cortafuegos, Colores.Verde, Modifier.weight(1f))
                BarraEnergia("INTRUSO", partida.intruso, Colores.Carmesi, Modifier.weight(1f))
            }
            if (alerta) BannerIntrusion(partida)
            aviso?.let { TextoAviso(it) }
        }

        dibujo?.let {
            RotuloTrazos(it, Modifier.fillMaxWidth().offset(y = with(densidad) { arriba.toDp() } - 30.dp))
        }

        // Panel inferior: ocupa lo que queda debajo de la retícula
        val altoInferior = with(densidad) { (alto - arriba - lado).toDp() }
        if (!terminada) Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(altoInferior)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            val consulta = escaneo.consulta
            // Con weight, los botones se miden primero y una ficha larga nunca los aplasta
            Box(Modifier.weight(1f, fill = false)) {
                when {
                    alerta -> PanelObjetivo(partida, escaneo)
                    dibujando && consulta != null -> PanelNeon(Modifier.fillMaxWidth()) { PanelFicha(consulta, null, null) }
                    else -> PanelLectura(escaneo, errorCamara, alAjustes, alPedirRedLocal, vm::verTrazos)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                if (dibujando) {
                    Chip("↻ Repetir", false, vm::repetirDibujo, color = acento)
                    Chip("✕ Cerrar", false, vm::cerrarDibujo, color = acento)
                    return@Row
                }
                Chip("Trazo: ${ajustes.modo.etiqueta}", false, {
                    val modos = mx.uv.fiee.hanziguard.ModoTrazo.entries
                    vm.cambiarAjustes(ajustes.copy(modo = modos[(ajustes.modo.ordinal + 1) % modos.size]))
                }, color = acento)
                Chip(ajustes.alfabeto.etiqueta, false, {
                    val todos = mx.uv.fiee.hanziguard.Alfabeto.entries
                    vm.cambiarAjustes(ajustes.copy(alfabeto = todos[(ajustes.alfabeto.ordinal + 1) % todos.size]))
                }, color = acento)
                if (hayLinterna) Chip("Linterna", linterna, { linterna = !linterna }, color = acento)
            }
        }

        if (terminada) {
            FinDePartida(partida.fase == Fase.VICTORIA, vm::reiniciar, alSalir)
        } else if (pausa) {
            MenuPausa(
                alReanudar = { vm.pausar(false) },
                alReiniciar = vm::reiniciar,
                alProvocar = vm::forzarIntrusion,
                puedeProvocar = partida.fase == Fase.VIGILANCIA,
                alAjustes = alAjustes,
                alSalir = alSalir,
            )
        }
    }
}

/** Aviso del último suceso, visible durante unos segundos. */
@Composable
private fun useAvisoTemporal(partida: EstadoPartida): Suceso? {
    var visible by remember { mutableStateOf<Suceso?>(null) }
    val inicial = remember { partida.aviso?.numero }
    LaunchedEffect(partida.aviso?.numero) {
        val aviso = partida.aviso
        if (aviso == null || aviso.numero == inicial) {
            visible = null
            return@LaunchedEffect
        }
        visible = aviso.suceso
        delay(2200)
        visible = null
    }
    return visible
}

/** Qué muestra OpenGL según el momento de la partida. */
private fun escenaDelEscaner(p: EstadoPartida, aviso: Suceso?): Escena {
    val numero = p.aviso?.numero ?: 0
    return when (p.fase) {
        Fase.VIGILANCIA -> {
            val retirada = aviso == Suceso.ATAQUE_REPELIDO
            Escena(
                camaraVisible = true,
                villanoVisible = retirada,
                centroY = 0.43f,
                altura = 0.23f,
                expresion = Expresion.TRISTE,
                estilo = EstiloVillano.ALAMBRICO,
                glitch = if (retirada) 0.7f else 0f,
                alerta = false,
                impacto = if (retirada) numero else 0,
            )
        }
        Fase.INTRUSION -> {
            val transcurrido = p.duracion - p.tiempoRestante
            val error = aviso == Suceso.CARACTER_ERRONEO
            val expresiones = listOf(Expresion.MALICIA, Expresion.LOCURA, Expresion.ENOJADO)
            Escena(
                camaraVisible = true,
                villanoVisible = true,
                centroY = 0.43f,
                altura = 0.23f,
                expresion = if (error) Expresion.FELIZ else expresiones[(transcurrido / 4f).toInt() % expresiones.size],
                estilo = EstiloVillano.HOLOGRAMA,
                lluvia = true,
                // Irrupción fuerte al inicio y después ráfagas periódicas
                glitch = when {
                    transcurrido < 1.2f -> 1f
                    error -> 0.8f
                    sin(transcurrido * 2.1f) > 0.75f -> 0.55f
                    else -> 0.15f
                },
                alerta = true,
            )
        }
        Fase.VICTORIA -> Escena(
            camaraVisible = true, villanoVisible = true, centroY = 0.34f, altura = 0.36f,
            expresion = Expresion.TRISTE, estilo = EstiloVillano.ALAMBRICO, glitch = 0.35f, impacto = numero,
        )
        Fase.DERROTA -> Escena(
            camaraVisible = true, villanoVisible = true, centroY = 0.34f, altura = 0.36f,
            expresion = Expresion.LOCURA, lluvia = true, glitch = 0.5f, alerta = true,
        )
    }
}

@Composable
private fun Vibraciones(partida: EstadoPartida, activa: Boolean) {
    val context = LocalContext.current
    val inicial = remember { partida.aviso?.numero }
    val permitir by rememberUpdatedState(activa)
    LaunchedEffect(partida.aviso?.numero) {
        val aviso = partida.aviso ?: return@LaunchedEffect
        if (!permitir || aviso.numero == inicial) return@LaunchedEffect
        val patron = when (aviso.suceso) {
            Suceso.INTRUSION, Suceso.DERROTA -> longArrayOf(0, 180, 90, 180, 90, 300)
            Suceso.CARACTER_ERRONEO, Suceso.TIEMPO_AGOTADO -> longArrayOf(0, 250)
            else -> longArrayOf(0, 60, 60, 60)
        }
        @Suppress("DEPRECATION")
        val vibrador = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vibrador?.vibrate(VibrationEffect.createWaveform(patron, -1))
    }
}

@Composable
private fun Reticula(
    izquierda: Float,
    arriba: Float,
    lado: Float,
    escaneo: EstadoEscaneo,
    partida: EstadoPartida,
    acento: Color,
) {
    val barrido by rememberInfiniteTransition(label = "barrido").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "barrido",
    )
    val densidad = LocalDensity.current
    val fijado = escaneo.fijado
    val colorCaja = when {
        fijado != null && fijado == partida.objetivo?.caracter -> Colores.Verde
        fijado != null -> Colores.Ambar
        else -> acento
    }
    val caja = escaneo.ultimo?.caja

    Canvas(Modifier.fillMaxSize()) {
        val esquina = lado * 0.14f
        val grosor = 3.dp.toPx()
        for ((x, sx) in listOf(izquierda to 1f, izquierda + lado to -1f)) {
            for ((y, sy) in listOf(arriba to 1f, arriba + lado to -1f)) {
                drawLine(acento, Offset(x, y), Offset(x + esquina * sx, y), grosor)
                drawLine(acento, Offset(x, y), Offset(x, y + esquina * sy), grosor)
            }
        }
        val yBarrido = arriba + lado * barrido
        drawLine(
            acento.copy(alpha = 0.45f), Offset(izquierda + 8f, yBarrido),
            Offset(izquierda + lado - 8f, yBarrido), 2.dp.toPx(),
        )
        if (caja != null) {
            val origen = Offset(izquierda + caja.x * lado, arriba + caja.y * lado)
            val tamano = Size(caja.ancho * lado, caja.alto * lado)
            drawRect(colorCaja.copy(alpha = 0.10f), origen, tamano)
            drawRect(colorCaja, origen, tamano, style = Stroke(grosor))
        }
    }

    val principal = escaneo.ultimo?.principal
    if (caja != null && principal != null) {
        val x = with(densidad) { (izquierda + caja.x * lado).toDp() }
        val y = with(densidad) { (arriba + caja.y * lado).toDp() }
        TextoHud(
            " ${principal.caracter} ${(principal.confianza * 100).toInt()}% ",
            Modifier.offset(x, (y - 22.dp).coerceAtLeast(0.dp)).background(colorCaja),
            color = Colores.Fondo, tamano = 14, negrita = true,
        )
    }
}

@Composable
private fun EstadoServidor(conexion: Conexion, modifier: Modifier, alPulsar: () -> Unit) {
    val (texto, color) = when (conexion) {
        Conexion.COMPROBANDO -> "CONECTANDO…" to Colores.Tenue
        Conexion.LISTO -> "● MODELO EN LÍNEA" to Colores.Verde
        Conexion.SIN_MODELO -> "● SIN MODELO" to Colores.Ambar
        Conexion.SIN_CONEXION -> "● SIN SERVIDOR" to Colores.Carmesi
    }
    Box(
        modifier
            .background(Colores.Panel)
            .border(1.dp, color.copy(alpha = 0.6f))
            .pointerInput(alPulsar) { detectTapGestures { alPulsar() } }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        TextoHud(texto, color = color, tamano = 11, negrita = true)
    }
}

@Composable
private fun BannerIntrusion(partida: EstadoPartida) {
    val pulso by rememberInfiniteTransition(label = "pulso").animateFloat(
        initialValue = 0.4f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "pulso",
    )
    Spacer(Modifier.height(6.dp))
    TextoHud(
        "⚠ INTRUSIÓN DETECTADA ⚠",
        Modifier.fillMaxWidth().background(Colores.Carmesi.copy(alpha = pulso * 0.75f)).padding(4.dp),
        tamano = 14, negrita = true, centrado = true,
    )
    if (!partida.conDano) {
        TextoHud(
            "Sin reconocimiento: este ataque no causa daño",
            Modifier.fillMaxWidth(), color = Colores.Ambar, tamano = 11, centrado = true,
        )
    }
}

@Composable
private fun TextoAviso(suceso: Suceso) {
    val (texto, color) = when (suceso) {
        Suceso.INTRUSION -> return
        Suceso.ATAQUE_REPELIDO -> "PARCHE APLICADO · ATAQUE REPELIDO" to Colores.Verde
        Suceso.CARACTER_ERRONEO -> "CARÁCTER ERRÓNEO · CORTAFUEGOS −6" to Colores.Ambar
        Suceso.TIEMPO_AGOTADO -> "TIEMPO AGOTADO · CORTAFUEGOS −20" to Colores.Carmesi
        Suceso.INTRUSO_SE_RETIRA -> "EL INTRUSO SE RETIRA" to Colores.Cian
        Suceso.VICTORIA, Suceso.DERROTA -> return
    }
    Spacer(Modifier.height(6.dp))
    TextoHud(
        texto, Modifier.fillMaxWidth().background(Colores.Panel).border(1.dp, color).padding(8.dp),
        color = color, tamano = 12, negrita = true, centrado = true,
    )
}

@Composable
private fun PanelObjetivo(partida: EstadoPartida, escaneo: EstadoEscaneo) {
    val objetivo = partida.objetivo ?: return
    PanelNeon(Modifier.fillMaxWidth(), color = Colores.Carmesi) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextoHud(objetivo.caracter, color = Colores.Texto, tamano = 46, negrita = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                TextoHud("PARCHEA: escanea este carácter", color = Colores.Carmesi, tamano = 12, negrita = true)
                TextoHud("${objetivo.pinyin} · ${objetivo.significado}", tamano = 13)
                val leido = escaneo.ultimo?.principal?.caracter
                TextoHud(
                    if (leido == null) "Lectura: —" else "Lectura: $leido",
                    color = if (leido == objetivo.caracter) Colores.Verde else Colores.Tenue, tamano = 12,
                )
                escaneo.consulta?.ficha?.takeIf { it.caracter == leido }?.let {
                    TextoHud(
                        "${it.pinyin.firstOrNull() ?: ""} · ${it.significado ?: ""}",
                        color = Colores.Tenue, tamano = 11, lineas = 1,
                    )
                }
            }
            TextoHud("${kotlin.math.ceil(partida.tiempoRestante).toInt()}s", color = Colores.Carmesi, tamano = 22, negrita = true)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).background(Colores.Carmesi.copy(alpha = 0.25f))) {
            Box(
                Modifier
                    .fillMaxWidth((partida.tiempoRestante / partida.duracion).coerceIn(0f, 1f))
                    .height(5.dp)
                    .background(Colores.Carmesi),
            )
        }
    }
}

/** Número del trazo que se está escribiendo, sobre el modelo. */
@Composable
private fun RotuloTrazos(dibujo: DibujoTrazos, modifier: Modifier) {
    val total = dibujo.geometria.trazos.size
    TextoHud(
        if (dibujo.terminado) "COMPLETO · $total ${if (total == 1) "TRAZO" else "TRAZOS"}"
        else "TRAZO ${dibujo.trazo + 1} DE $total",
        modifier, color = if (dibujo.terminado) Colores.Verde else Colores.Ambar,
        tamano = 14, negrita = true, centrado = true,
    )
}

@Composable
private fun PanelLectura(
    escaneo: EstadoEscaneo,
    errorCamara: String?,
    alAjustes: () -> Unit,
    alPedirRedLocal: (() -> Unit)?,
    alVerTrazos: () -> Unit,
) {
    val r = escaneo.ultimo
    val principal = r?.principal
    // La ficha se mantiene al retirar la cámara y cede el panel cuando se lee otro carácter
    val consulta = escaneo.consulta?.takeIf {
        errorCamara == null && escaneo.conexion != Conexion.SIN_CONEXION &&
            (principal == null || principal.caracter == it.caracter)
    }
    PanelNeon(Modifier.fillMaxWidth()) {
        when {
            consulta != null -> PanelFicha(consulta, principal?.confianza, r?.vistaModelo, alVerTrazos)
            errorCamara != null -> TextoHud(errorCamara, color = Colores.Carmesi)
            escaneo.conexion == Conexion.SIN_CONEXION -> {
                TextoHud("Sin conexión con el servidor de reconocimiento.", color = Colores.Carmesi, negrita = true)
                TextoHud("Inícialo en tu computadora y revisa la dirección.", tamano = 12)
                escaneo.detalle?.let { TextoHud(it.take(90), color = Colores.Tenue, tamano = 10) }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonNeon("AJUSTAR SERVIDOR", alAjustes)
                    alPedirRedLocal?.let { BotonNeon("PERMITIR RED", it, color = Colores.Ambar) }
                }
            }
            r == null -> TextoHud("Centra un carácter dentro del marco, sin que toque los bordes.")
            !r.hayTrazo -> TextoHud("Buscando trazos… acerca el carácter y evita sombras.", color = Colores.Tenue)
            principal == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                VistaDelModelo(r.vistaModelo)
                Spacer(Modifier.width(12.dp))
                TextoHud(
                    if (r.modeloCargado) "Sin candidatos para este conjunto."
                    else "Trazo localizado. El servidor aún no tiene el modelo (best.pt).",
                    color = Colores.Ambar, tamano = 12,
                )
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextoHud(principal.caracter, tamano = 46, negrita = true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        TextoHud(
                            if (escaneo.fijado != null) "OBJETIVO FIJADO" else "ANALIZANDO…",
                            color = if (escaneo.fijado != null) Colores.Verde else Colores.Cian,
                            tamano = 12, negrita = true,
                        )
                        TextoHud(
                            "Confianza ${(principal.confianza * 100).toInt()}% · " +
                                "U+%04X".format(principal.caracter.codePointAt(0)),
                            tamano = 12,
                        )
                        TextoHud("Servidor: ${r.milisegundos.toInt()} ms", color = Colores.Tenue, tamano = 11)
                    }
                    VistaDelModelo(r.vistaModelo)
                }
                if (r.candidatos.size > 1) {
                    TextoHud(
                        "También: " + r.candidatos.drop(1)
                            .joinToString("  ") { "${it.caracter} ${(it.confianza * 100).toInt()}%" },
                        color = Colores.Tenue, tamano = 12,
                    )
                }
            }
        }
    }
}

/** Pronunciación, significado y composición del carácter fijado. */
@Composable
private fun PanelFicha(
    consulta: ConsultaFicha,
    confianza: Float?,
    vistaModelo: String?,
    alVerTrazos: (() -> Unit)? = null,
) {
    val ficha = consulta.ficha
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextoHud(consulta.caracter, tamano = 46, negrita = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val porcentaje = confianza?.let { " · ${(it * 100).toInt()}%" } ?: ""
            TextoHud("OBJETIVO FIJADO$porcentaje", color = Colores.Verde, tamano = 11, negrita = true)
            when {
                ficha != null -> TextoHud(
                    ficha.pinyin.joinToString(", ").ifEmpty { "sin pinyin" },
                    color = Colores.Cian, tamano = 20, negrita = true, lineas = 1,
                )
                consulta.mensaje != null -> TextoHud(consulta.mensaje, color = Colores.Ambar, tamano = 12)
                else -> TextoHud("Consultando el archivo…", color = Colores.Tenue, tamano = 12)
            }
        }
        if (ficha != null && alVerTrazos != null) {
            Chip("▶ 3D", false, alVerTrazos, color = Colores.Cian)
            Spacer(Modifier.width(8.dp))
        }
        VistaDelModelo(vistaModelo)
    }
    if (ficha == null) return
    TextoHud(ficha.significado ?: "Sin significado registrado.", tamano = 15, negrita = true, lineas = 2)
    when {
        ficha.idioma == "en" -> TextoHud("En inglés: aún sin traducción.", color = Colores.Tenue, tamano = 10)
        ficha.sinRevisar -> TextoHud("Traducción automática, sin revisar.", color = Colores.Tenue, tamano = 10)
    }
    ficha.radical?.let {
        TextoHud("Radical ${describir(it)}", color = Colores.Tenue, tamano = 12, lineas = 1)
    }
    // Repetir el radical como única parte no aporta nada
    if (ficha.componentes.isNotEmpty() && ficha.componentes.map { it.caracter } != listOf(ficha.radical?.caracter)) {
        TextoHud(
            "Partes: " + ficha.componentes.joinToString(" + ") { describir(it) },
            color = Colores.Tenue, tamano = 12, lineas = 2,
        )
    }
    if (ficha.familia.isNotEmpty()) {
        TextoHud(
            "Familia: " + ficha.familia.joinToString(" · ") { "${it.caracter} ${sentidoCorto(it) ?: ""}" },
            color = Colores.Cian, tamano = 12, lineas = 1,
        )
    }
}

/** "女 nǚ (mujer)"; del significado solo la primera acepción, para que quepa. */
private fun describir(parte: Parte): String {
    val lectura = parte.pinyin.firstOrNull()?.let { " $it" } ?: ""
    val sentido = sentidoCorto(parte)?.let { " ($it)" } ?: ""
    return parte.caracter + lectura + sentido
}

private fun sentidoCorto(parte: Parte): String? = parte.significado?.split(';', ',')?.first()?.trim()

/** Imagen preprocesada que recibe el modelo; ayuda a entender sus lecturas. */
@Composable
private fun VistaDelModelo(base64: String?) {
    val imagen = remember(base64) {
        base64?.let {
            val bytes = Base64.decode(it, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    } ?: return
    Image(
        imagen, contentDescription = "Imagen que recibe el modelo",
        modifier = Modifier.size(56.dp).border(1.dp, Colores.Cian),
        contentScale = ContentScale.Fit, filterQuality = FilterQuality.None,
    )
}

@Composable
private fun MenuPausa(
    alReanudar: () -> Unit,
    alReiniciar: () -> Unit,
    alProvocar: () -> Unit,
    puedeProvocar: Boolean,
    alAjustes: () -> Unit,
    alSalir: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color(0xCC02060A)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        PanelNeon(Modifier.padding(32.dp).fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextoHud("SISTEMA EN PAUSA", Modifier.fillMaxWidth(), Colores.Cian, 18, true, true)
                BotonNeon("REANUDAR", alReanudar, Modifier.fillMaxWidth(), relleno = true)
                BotonNeon(
                    "PROVOCAR INTRUSIÓN", alProvocar, Modifier.fillMaxWidth(),
                    color = Colores.Carmesi, habilitado = puedeProvocar,
                )
                BotonNeon("REINICIAR PARTIDA", alReiniciar, Modifier.fillMaxWidth())
                BotonNeon("AJUSTES", alAjustes, Modifier.fillMaxWidth())
                BotonNeon("SALIR AL MENÚ", alSalir, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FinDePartida(victoria: Boolean, alReiniciar: () -> Unit, alSalir: () -> Unit) {
    val color = if (victoria) Colores.Verde else Colores.Carmesi
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }.safeDrawingPadding().padding(24.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        PanelNeon(Modifier.fillMaxWidth(), color = color) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextoHud(
                    if (victoria) "INTRUSO NEUTRALIZADO" else "CORTAFUEGOS CAÍDO",
                    Modifier.fillMaxWidth(), color, 20, true, true,
                )
                TextoHud(
                    if (victoria) "El Analista recuperó el control del visor."
                    else "El Intruso Virtual secuestró la interfaz.",
                    Modifier.fillMaxWidth(), centrado = true,
                )
                BotonNeon("JUGAR DE NUEVO", alReiniciar, Modifier.fillMaxWidth(), color = color, relleno = true)
                BotonNeon("SALIR AL MENÚ", alSalir, Modifier.fillMaxWidth(), color = color)
            }
        }
    }
}
