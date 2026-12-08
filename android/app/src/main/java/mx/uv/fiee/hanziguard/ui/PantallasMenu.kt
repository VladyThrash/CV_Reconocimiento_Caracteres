package mx.uv.fiee.hanziguard.ui

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import mx.uv.fiee.hanziguard.gl.Escena
import mx.uv.fiee.hanziguard.gl.EstiloVillano
import mx.uv.fiee.hanziguard.gl.Expresion
import mx.uv.fiee.hanziguard.gl.SceneView

@Composable
fun PantallaMenu(
    vistaGl: SceneView,
    alHistoria: () -> Unit,
    alEscanear: () -> Unit,
    alVerIntruso: () -> Unit,
    alAjustes: () -> Unit,
    alAyuda: () -> Unit,
    alSalir: () -> Unit,
) {
    var expresion by remember { mutableStateOf(Expresion.NEUTRO) }
    LaunchedEffect(Unit) {
        val ciclo = listOf(Expresion.NEUTRO, Expresion.MALICIA, Expresion.NEUTRO, Expresion.LOCURA)
        var i = 0
        while (true) {
            delay(3200)
            expresion = ciclo[++i % ciclo.size]
        }
    }
    // La escena se arma durante la composición para que cada cambio de estado la actualice
    val escena = Escena(
        villanoVisible = true, centroY = 0.24f, altura = 0.36f, expresion = expresion, lluvia = true,
    )
    SideEffect { vistaGl.escena = escena }

    LineasEscaneo(Colores.Cian, Modifier.fillMaxSize())
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TextoHud("HANZIGUARD AR", color = Colores.Cian, tamano = 28, negrita = true, centrado = true)
        TextoHud("PROTOCOLO CORTAFUEGOS", color = Colores.Texto, tamano = 13, centrado = true)
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonNeon("INICIAR HISTORIA", alHistoria, Modifier.fillMaxWidth(), relleno = true)
            BotonNeon("JUGAR DIRECTO", alEscanear, Modifier.fillMaxWidth())
            BotonNeon("EL INTRUSO (MODELO 3D)", alVerIntruso, Modifier.fillMaxWidth(), color = Colores.Carmesi)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonNeon("AJUSTES", alAjustes, Modifier.weight(1f))
                BotonNeon("CÓMO JUGAR", alAyuda, Modifier.weight(1f))
            }
            BotonNeon("SALIR", alSalir, Modifier.fillMaxWidth(), color = Colores.Tenue)
        }
    }
}

/** Visor del modelo: equivale a los controles de teclado y ratón del programa original. */
@Composable
fun PantallaIntruso(vistaGl: SceneView, alSalir: () -> Unit) {
    var expresion by rememberSaveable { mutableStateOf(Expresion.NEUTRO) }
    var estilo by rememberSaveable { mutableStateOf(EstiloVillano.SOLIDO) }
    var capucha by rememberSaveable { mutableStateOf(true) }
    var textura by rememberSaveable { mutableStateOf(true) }
    var lluvia by rememberSaveable { mutableStateOf(true) }
    var interferencia by rememberSaveable { mutableStateOf(false) }
    var balanceo by rememberSaveable { mutableStateOf(true) }
    var giroX by rememberSaveable { mutableFloatStateOf(0f) }
    var giroY by rememberSaveable { mutableFloatStateOf(0f) }
    var altura by rememberSaveable { mutableFloatStateOf(0.42f) }

    val escena = Escena(
        villanoVisible = true, centroY = 0.2f, altura = altura, expresion = expresion,
        giroX = giroX, giroY = giroY, balanceo = balanceo, estilo = estilo, capucha = capucha,
        textura = textura, lluvia = lluvia, glitch = if (interferencia) 0.7f else 0f,
    )
    SideEffect { vistaGl.escena = escena }

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTransformGestures { _, arrastre, zoom, _ ->
                balanceo = false
                giroY += arrastre.x * 0.35f
                giroX = (giroX + arrastre.y * 0.35f).coerceIn(-85f, 85f)
                altura = (altura * zoom).coerceIn(0.15f, 0.75f)
            }
        },
    )
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BotonNeon("‹ MENÚ", alSalir)
            Spacer(Modifier.width(12.dp))
            Column {
                TextoHud("EL INTRUSO VIRTUAL", color = Colores.Carmesi, tamano = 15, negrita = true)
                TextoHud("Arrastra para girar · pellizca para acercar", color = Colores.Tenue, tamano = 11)
            }
        }
        Spacer(Modifier.weight(1f))
        PanelNeon(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextoHud("Expresión", color = Colores.Cian, tamano = 11, negrita = true)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Selector(Expresion.entries, expresion, { it.etiqueta }) { expresion = it }
                }
                TextoHud("Render", color = Colores.Cian, tamano = 11, negrita = true)
                Selector(EstiloVillano.entries, estilo, { it.etiqueta }) { estilo = it }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Capucha", capucha, { capucha = !capucha })
                    Chip("Textura", textura, { textura = !textura })
                    Chip("Lluvia", lluvia, { lluvia = !lluvia })
                    Chip("Glitch", interferencia, { interferencia = !interferencia })
                }
                Spacer(Modifier.height(2.dp))
                BotonNeon("RESTABLECER POSE", {
                    giroX = 0f
                    giroY = 0f
                    altura = 0.42f
                    balanceo = true
                }, Modifier.fillMaxWidth())
            }
        }
    }
}
