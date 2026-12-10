package mx.uv.fiee.hanziguard.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Colores {
    val Fondo = Color(0xFF050B12)
    val Panel = Color(0xC4081624)
    val Cian = Color(0xFF00E5FF)
    val Carmesi = Color(0xFFFF1744)
    val Verde = Color(0xFF39FF88)
    val Ambar = Color(0xFFFFC400)
    val Texto = Color(0xFFE8FBFF)
    val Tenue = Color(0xFF8FB3C2)
}

@Composable
fun TemaHanziGuard(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Colores.Cian,
            onPrimary = Colores.Fondo,
            background = Colores.Fondo,
            surface = Colores.Fondo,
            onBackground = Colores.Texto,
            onSurface = Colores.Texto,
            error = Colores.Carmesi,
        ),
        content = contenido,
    )
}

/** Texto del visor, en monoespaciada. */
@Composable
fun TextoHud(
    texto: String,
    modifier: Modifier = Modifier,
    color: Color = Colores.Texto,
    tamano: Int = 13,
    negrita: Boolean = false,
    centrado: Boolean = false,
    lineas: Int = Int.MAX_VALUE,
) {
    Text(
        text = texto,
        modifier = modifier,
        color = color,
        fontSize = tamano.sp,
        lineHeight = (tamano * 1.35f).sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (centrado) TextAlign.Center else TextAlign.Start,
        maxLines = lineas,
        overflow = TextOverflow.Ellipsis,
    )
}

private val FormaPanel = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)
private val FormaBoton = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)

@Composable
fun PanelNeon(
    modifier: Modifier = Modifier,
    color: Color = Colores.Cian,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(FormaPanel)
            .background(Colores.Panel)
            .border(BorderStroke(1.dp, color.copy(alpha = 0.7f)), FormaPanel)
            .padding(12.dp),
        content = contenido,
    )
}

@Composable
fun BotonNeon(
    texto: String,
    alPulsar: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Colores.Cian,
    relleno: Boolean = false,
    habilitado: Boolean = true,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .alpha(if (habilitado) 1f else 0.4f)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(FormaBoton)
            .background(if (relleno) color else Colores.Panel)
            .border(BorderStroke(1.5.dp, color), FormaBoton)
            .clickable(enabled = habilitado, role = Role.Button, onClick = alPulsar)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        TextoHud(texto, color = if (relleno) Colores.Fondo else color, tamano = 14, negrita = true, centrado = true)
    }
}

@Composable
fun Chip(
    texto: String,
    activo: Boolean,
    alPulsar: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Colores.Cian,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .clip(FormaBoton)
            .background(if (activo) color.copy(alpha = 0.9f) else Colores.Panel)
            .border(BorderStroke(1.dp, color.copy(alpha = if (activo) 1f else 0.5f)), FormaBoton)
            .clickable(role = Role.Button, onClick = alPulsar)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        TextoHud(texto, color = if (activo) Colores.Fondo else Colores.Texto, tamano = 12, negrita = activo)
    }
}

/** Fila de opciones mutuamente excluyentes. */
@Composable
fun <T> Selector(opciones: List<T>, elegida: T, etiqueta: (T) -> String, alElegir: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        opciones.forEach { Chip(etiqueta(it), it == elegida, { alElegir(it) }) }
    }
}

@Composable
fun BarraEnergia(etiqueta: String, valor: Float, color: Color, modifier: Modifier = Modifier) {
    val animado by animateFloatAsState((valor / 100f).coerceIn(0f, 1f), label = etiqueta)
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextoHud(etiqueta, color = color, tamano = 11, negrita = true)
            TextoHud("${kotlin.math.ceil(valor).toInt()}%", color = color, tamano = 11)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(Colores.Panel)
                .border(1.dp, color.copy(alpha = 0.6f)),
        ) {
            Box(Modifier.fillMaxWidth(animado).fillMaxHeight().background(color))
        }
    }
}

/** Líneas de escaneo sutiles sobre toda la pantalla. */
@Composable
fun LineasEscaneo(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val separacion = 4.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(color.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += separacion
        }
    }
}
