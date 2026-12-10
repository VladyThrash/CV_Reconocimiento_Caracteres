package mx.uv.fiee.hanziguard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import mx.uv.fiee.hanziguard.Alfabeto
import mx.uv.fiee.hanziguard.AppViewModel
import mx.uv.fiee.hanziguard.ModoTrazo
import mx.uv.fiee.hanziguard.game.Frecuencia
import mx.uv.fiee.hanziguard.gl.Escena
import mx.uv.fiee.hanziguard.gl.SceneView
import mx.uv.fiee.hanziguard.net.ClienteReconocimiento

@Composable
private fun Pagina(titulo: String, vistaGl: SceneView, alSalir: () -> Unit, contenido: @Composable () -> Unit) {
    SideEffect { vistaGl.escena = Escena() }
    LineasEscaneo(Colores.Cian, Modifier.fillMaxSize())
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BotonNeon("‹ VOLVER", alSalir)
            Spacer(Modifier.width(12.dp))
            TextoHud(titulo, color = Colores.Cian, tamano = 18, negrita = true)
        }
        Column(
            Modifier.fillMaxSize().padding(top = 12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            contenido()
        }
    }
}

@Composable
fun PantallaAjustes(vm: AppViewModel, vistaGl: SceneView, alSalir: () -> Unit) {
    val ajustes by vm.ajustes.collectAsStateWithLifecycle()
    var servidor by rememberSaveable { mutableStateOf(ajustes.servidor) }
    var resultado by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var probando by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val foco = LocalFocusManager.current
    val valida = ClienteReconocimiento.normalizar(servidor)

    fun guardarServidor() {
        valida?.let { vm.cambiarAjustes(vm.ajustes.value.copy(servidor = it)) }
    }

    fun probar() {
        val destino = valida ?: return
        probando = true
        alcance.launch {
            resultado = vm.consultarSalud(destino).fold(
                onSuccess = {
                    if (it.modeloCargado) "Conectado. Modelo cargado con ${it.clases} clases." to true
                    else "Conectado, pero sin modelo: ${it.detalle ?: "falta best.pt"}" to false
                },
                onFailure = { "Sin conexión: ${it.message}" to false },
            )
            probando = false
        }
    }
    val context = LocalContext.current
    // La prueba se hace aunque se niegue: 127.0.0.1 no necesita el permiso de red local
    val pedirRed = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { probar() }

    Pagina("AJUSTES", vistaGl, alSalir = {
        guardarServidor()
        alSalir()
    }) {
        PanelNeon(Modifier.fillMaxWidth()) {
            TextoHud("SERVIDOR DE RECONOCIMIENTO", color = Colores.Cian, negrita = true)
            OutlinedTextField(
                value = servidor,
                onValueChange = {
                    servidor = it
                    resultado = null
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                singleLine = true,
                isError = valida == null,
                label = { TextoHud("Dirección (http://IP:puerto)", tamano = 11) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    guardarServidor()
                    foco.clearFocus()
                }),
            )
            BotonNeon(
                if (probando) "PROBANDO…" else "GUARDAR Y PROBAR CONEXIÓN",
                alPulsar = {
                    foco.clearFocus()
                    guardarServidor()
                    val red = Permisos.redLocal
                    if (red != null && !Permisos.concedido(context, red)) pedirRed.launch(red) else probar()
                },
                modifier = Modifier.fillMaxWidth(),
                habilitado = valida != null && !probando,
            )
            resultado?.let { (texto, bien) ->
                TextoHud(texto, Modifier.padding(top = 8.dp), color = if (bien) Colores.Verde else Colores.Ambar, tamano = 12)
            }
            TextoHud(
                "Emulador: http://10.0.2.2:8000\n" +
                    "Teléfono por USB: http://127.0.0.1:8000 (con adb reverse)\n" +
                    "Teléfono por Wi-Fi: http://IP-de-tu-computadora:8000",
                Modifier.padding(top = 8.dp), color = Colores.Tenue, tamano = 11,
            )
        }

        PanelNeon(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextoHud("ESCÁNER", color = Colores.Cian, negrita = true)
                TextoHud("Instrumento de escritura", tamano = 12)
                Selector(ModoTrazo.entries, ajustes.modo, { it.etiqueta }) { vm.cambiarAjustes(ajustes.copy(modo = it)) }
                TextoHud("Conjunto de caracteres", tamano = 12)
                Selector(Alfabeto.entries, ajustes.alfabeto, { it.etiqueta }) {
                    vm.cambiarAjustes(ajustes.copy(alfabeto = it))
                }
                TextoHud("Para responder intrusiones usa Hanzi o Todo.", color = Colores.Tenue, tamano = 11)
            }
        }

        PanelNeon(Modifier.fillMaxWidth(), color = Colores.Carmesi) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextoHud("INTRUSO", color = Colores.Carmesi, negrita = true)
                Chip(
                    if (ajustes.intrusiones) "Intrusiones activadas" else "Intrusiones desactivadas",
                    ajustes.intrusiones, { vm.cambiarAjustes(ajustes.copy(intrusiones = !ajustes.intrusiones)) },
                    color = Colores.Carmesi,
                )
                TextoHud("Frecuencia de ataques", tamano = 12)
                Selector(Frecuencia.entries, ajustes.frecuencia, { it.etiqueta }) {
                    vm.cambiarAjustes(ajustes.copy(frecuencia = it))
                }
                Chip(
                    if (ajustes.vibracion) "Vibración activada" else "Vibración desactivada",
                    ajustes.vibracion, { vm.cambiarAjustes(ajustes.copy(vibracion = !ajustes.vibracion)) },
                )
            }
        }
    }
}

@Composable
fun PantallaAyuda(vistaGl: SceneView, alSalir: () -> Unit) {
    Pagina("CÓMO JUGAR", vistaGl, alSalir) {
        val secciones = listOf(
            "1 · ESCANEAR Y FIJAR" to
                "Coloca un carácter dentro del marco, sin que toque los bordes. El modelo se entrenó con " +
                "escritura a mano: funciona mejor con pluma o plumón oscuro sobre papel blanco y buena luz.",
            "2 · DECODIFICAR" to
                "La caja marca el trazo detectado. Cuando la lectura se repite con suficiente confianza, " +
                "el objetivo queda fijado y verás su ficha: pinyin, significado, radical y partes, junto a la " +
                "imagen que analiza el modelo. Después el carácter aparece en 3D y se escribe trazo a trazo; mientras " +
                "tanto no hay intrusiones. La ficha y los trazos necesitan la base de datos encendida.",
            "3 · CONTRAATACAR" to
                "El Intruso Virtual secuestra el visor de vez en cuando y exige un carácter. Escríbelo o búscalo " +
                "y escanéalo antes de que acabe el tiempo. Tres parches correctos lo neutralizan.",
            "4 · CUIDAR EL CORTAFUEGOS" to
                "Pierdes integridad mientras dura el ataque, al fijar un carácter equivocado (−6) y al agotarse " +
                "el tiempo (−20). Se recupera lentamente en calma. Si llega a cero, pierdes.",
        )
        secciones.forEach { (titulo, texto) ->
            PanelNeon(Modifier.fillMaxWidth()) {
                TextoHud(titulo, color = Colores.Cian, negrita = true)
                TextoHud(texto, Modifier.padding(top = 6.dp))
            }
        }
    }
}
