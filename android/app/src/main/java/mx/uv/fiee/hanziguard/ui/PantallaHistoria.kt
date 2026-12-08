package mx.uv.fiee.hanziguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import mx.uv.fiee.hanziguard.cine.Cuadro
import mx.uv.fiee.hanziguard.cine.GUION
import mx.uv.fiee.hanziguard.cine.Reproductor
import mx.uv.fiee.hanziguard.cine.Voz
import mx.uv.fiee.hanziguard.gl.Escena
import mx.uv.fiee.hanziguard.gl.SceneView
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Cinemática de inicio. La imagen 3D la dibuja [SceneView]; encima va una capa 2D con los
 * subtítulos y los controles.
 */
@Composable
fun PantallaHistoria(vistaGl: SceneView, alTerminar: () -> Unit, alSalir: () -> Unit) {
    val reproductor = remember { Reproductor(GUION) }
    var cuadro by remember { mutableStateOf(reproductor.cuadro()) }
    var pausada by remember { mutableStateOf(false) }
    val terminar by rememberUpdatedState(alTerminar)

    // La pantalla no debe apagarse mientras se ve la historia sin tocarla
    val vista = LocalView.current
    DisposableEffect(vista) {
        vista.keepScreenOn = true
        onDispose { vista.keepScreenOn = false }
    }

    val context = LocalContext.current
    val voces = remember { Voces(context) }
    DisposableEffect(voces) { onDispose { voces.cerrar() } }
    LaunchedEffect(cuadro.subtitulo) { cuadro.subtitulo?.let(voces::decir) }

    fun alternarPausa() {
        pausada = !pausada
        reproductor.pausado = pausada
        if (pausada) voces.callar()
    }
    // Con teclado, la tecla P pausa
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }

    LaunchedEffect(reproductor) {
        var anterior = withFrameNanos { it }
        while (!reproductor.terminado) {
            val ahora = withFrameNanos { it }
            reproductor.avanzar((ahora - anterior) / 1e9f)
            anterior = ahora
            cuadro = reproductor.cuadro()
        }
        terminar()
    }

    val escena = escenaDe(cuadro, pausada)
    SideEffect { vistaGl.escena = escena }

    // Fundido desde negro al empezar cada acto
    val negro = 1f - min(1f, cuadro.segundo / FUNDIDO)
    if (negro > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = negro)))
    val color = if (cuadro.imagen.alerta) Colores.Carmesi else Colores.Cian
    LineasEscaneo(color, Modifier.fillMaxSize())

    // Franjas negras de cine arriba y abajo
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(88.dp).background(Color.Black))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp).background(Color.Black))
    }
    val teclado = Modifier
        .focusRequester(foco)
        .onKeyEvent {
            val esP = it.key == Key.P && it.type == KeyEventType.KeyDown
            if (esP) alternarPausa()
            esP
        }
        .focusable()
    Column(teclado.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        TextoHud(
            "${cuadro.acto + 1}/${GUION.size} · ${cuadro.titulo.uppercase()}",
            color = color, tamano = 12, negrita = true,
        )
        BarraDeAvance(cuadro.avance, color)
        Spacer(Modifier.weight(1f))
        cuadro.subtitulo?.takeIf { it.voz == Voz.TITULO }?.let {
            val sombra = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.65f)).padding(vertical = 6.dp)
            Box(sombra, contentAlignment = Alignment.Center) {
                TextoHud(it.texto, color = color, tamano = 38, negrita = true, centrado = true)
            }
        }
        Subtitulos(cuadro)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonNeon(if (pausada) "SEGUIR" else "PAUSA", ::alternarPausa, Modifier.weight(1f), relleno = pausada)
            BotonNeon("REINICIAR", {
                reproductor.reiniciar()
                voces.callar()
                pausada = false
                cuadro = reproductor.cuadro()
            }, Modifier.weight(1f))
            BotonNeon("SALIR", alSalir, Modifier.weight(1f), color = Colores.Tenue)
        }
    }
}

@Composable
private fun BarraDeAvance(avance: Float, color: Color) {
    Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp).background(Colores.Panel)) {
        Box(Modifier.fillMaxWidth(avance).height(3.dp).background(color))
    }
}

/** Altura fija para que los botones no se muevan cuando cambia o desaparece el texto. */
@Composable
private fun Subtitulos(cuadro: Cuadro) {
    Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.BottomCenter) {
        val subtitulo = cuadro.subtitulo?.takeIf { it.voz != Voz.TITULO } ?: return@Box
        val color = if (subtitulo.voz == Voz.INTRUSO) Colores.Carmesi else Colores.Cian
        PanelNeon(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (subtitulo.voz.etiqueta.isNotEmpty()) {
                    TextoHud(subtitulo.voz.etiqueta, color = color, tamano = 11, negrita = true)
                }
                TextoHud(subtitulo.texto, tamano = 16, centrado = true)
            }
        }
    }
}

private fun escenaDe(cuadro: Cuadro, pausada: Boolean): Escena {
    val i = cuadro.imagen
    return Escena(
        villanoVisible = i.villano,
        expresion = i.expresion,
        balanceo = false,
        lluvia = i.lluvia > 0f,
        opacidadLluvia = 0.85f * i.lluvia,
        glitch = i.glitch,
        alerta = i.alerta,
        camaraCine = i.camara,
        archivo = i.archivo,
        corrupcion = i.corrupcion,
        luzIntrusa = i.luzIntrusa,
        duracionGesto = 1.1f,
        congelada = pausada,
        actores = i.actores,
        // La boca se mueve mientras habla el Intruso
        boca = if (cuadro.subtitulo?.voz == Voz.INTRUSO) {
            val t = cuadro.segundo
            0.13f * abs(sin(t * 11f)) * (0.65f + 0.35f * sin(t * 4.7f))
        } else {
            0f
        },
    )
}

private const val FUNDIDO = 0.6f
