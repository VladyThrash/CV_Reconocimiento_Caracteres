package mx.uv.fiee.hanziguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import mx.uv.fiee.hanziguard.gl.SceneView
import mx.uv.fiee.hanziguard.ui.PantallaAjustes
import mx.uv.fiee.hanziguard.ui.PantallaAyuda
import mx.uv.fiee.hanziguard.ui.PantallaEscaner
import mx.uv.fiee.hanziguard.ui.PantallaHistoria
import mx.uv.fiee.hanziguard.ui.PantallaIntruso
import mx.uv.fiee.hanziguard.ui.PantallaMenu
import mx.uv.fiee.hanziguard.ui.TemaHanziGuard

private enum class Pantalla { HISTORIA, MENU, ESCANER, INTRUSO, AJUSTES, AYUDA }

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val oscuro = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = oscuro, navigationBarStyle = oscuro)
        super.onCreate(savedInstanceState)
        setContent { TemaHanziGuard { Aplicacion(vm, alSalir = ::finish) } }
    }
}

@Composable
private fun Aplicacion(vm: AppViewModel, alSalir: () -> Unit) {
    val context = LocalContext.current
    // Una sola superficie OpenGL de fondo; las pantallas solo cambian lo que dibuja
    val vistaGl = remember { SceneView(context) }
    val dueno = LocalLifecycleOwner.current
    DisposableEffect(dueno, vistaGl) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) vistaGl.onResume()
            if (evento == Lifecycle.Event.ON_PAUSE) vistaGl.onPause()
        }
        dueno.lifecycle.addObserver(observador)
        onDispose { dueno.lifecycle.removeObserver(observador) }
    }

    // La app abre con la historia; "Salir" lleva al menú
    var pantalla by rememberSaveable { mutableStateOf(Pantalla.HISTORIA) }
    // A dónde regresar desde Ajustes (menú o escáner)
    var origenAjustes by rememberSaveable { mutableStateOf(Pantalla.MENU) }
    val menu = { pantalla = Pantalla.MENU }
    val jugar = {
        vm.reiniciar()
        pantalla = Pantalla.ESCANER
    }
    fun abrirAjustes(desde: Pantalla) {
        origenAjustes = desde
        pantalla = Pantalla.AJUSTES
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { vistaGl }, modifier = Modifier.fillMaxSize())
        when (pantalla) {
            Pantalla.HISTORIA -> {
                BackHandler(onBack = menu)
                PantallaHistoria(vistaGl, alTerminar = jugar, alSalir = menu)
            }
            Pantalla.MENU -> PantallaMenu(
                vistaGl,
                alHistoria = { pantalla = Pantalla.HISTORIA },
                alEscanear = jugar,
                alVerIntruso = { pantalla = Pantalla.INTRUSO },
                alAjustes = { abrirAjustes(Pantalla.MENU) },
                alAyuda = { pantalla = Pantalla.AYUDA },
                alSalir = alSalir,
            )
            Pantalla.ESCANER -> PantallaEscaner(
                vm, vistaGl,
                alSalir = menu,
                alAjustes = {
                    vm.pausar(true)
                    abrirAjustes(Pantalla.ESCANER)
                },
            )
            Pantalla.INTRUSO -> {
                BackHandler(onBack = menu)
                PantallaIntruso(vistaGl, menu)
            }
            Pantalla.AJUSTES -> {
                val volver = { pantalla = origenAjustes }
                BackHandler(onBack = volver)
                PantallaAjustes(vm, vistaGl, volver)
            }
            Pantalla.AYUDA -> {
                BackHandler(onBack = menu)
                PantallaAyuda(vistaGl, menu)
            }
        }
    }
}
