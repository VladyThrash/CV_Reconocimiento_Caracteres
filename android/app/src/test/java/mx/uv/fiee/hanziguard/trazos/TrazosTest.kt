package mx.uv.fiee.hanziguard.trazos

import mx.uv.fiee.hanziguard.game.Fase
import mx.uv.fiee.hanziguard.game.MotorPartida
import mx.uv.fiee.hanziguard.net.Trazos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class TrazosTest {
    // Un trazo horizontal inventado: rectángulo de 800 × 100 escrito de izquierda a derecha
    private val barra = "M 112 338 L 912 338 L 912 438 Q 512 438 112 438 Z"
    private val recorrido = listOf(normalizar(150f, 388f), normalizar(874f, 388f))

    private fun areaDeTriangulos(puntos: List<Punto>): Float {
        val indices = triangular(puntos)
        return (indices.indices step 3).sumOf {
            abs(area(listOf(puntos[indices[it]], puntos[indices[it + 1]], puntos[indices[it + 2]]))).toDouble()
        }.toFloat()
    }

    @Test
    fun `el contorno queda antihorario y los triangulos lo cubren sin sobrar`() {
        val alReves = "M 112 438 L 912 438 L 912 338 L 112 338 Z"
        for (trazado in listOf(barra, alReves)) {
            val puntos = poligono(trazado)
            val esperada = (800f / 1024f) * (100f / 1024f)
            assertEquals(esperada, area(puntos), 1e-3f)
            assertEquals(esperada, areaDeTriangulos(puntos), 1e-3f)
        }
    }

    @Test
    fun `el avance de los vertices sigue el sentido de escritura`() {
        val trazo = construir("一", listOf(barra), listOf(recorrido)).trazos.single()
        val vertices = (0 until trazo.total).map { i ->
            trazo.vertices[i * PASO] to trazo.vertices[i * PASO + 6]
        }
        assertTrue(vertices.all { it.second in 0f..1f })
        assertTrue(vertices.filter { it.first < -0.35f }.all { it.second < 0.15f })
        assertTrue(vertices.filter { it.first > 0.35f }.all { it.second > 0.85f })
        assertTrue(trazo.verticesFrente in 1 until trazo.total)
    }

    @Test
    fun `la linea de tiempo recorre los trazos en orden y se retira al final`() {
        val linea = LineaDeTiempo(listOf(1f, 0.5f))
        assertEquals(Momento(0, 0f, false), linea.en(0f))
        assertEquals(0.5f, linea.en(LineaDeTiempo.ESPERA_INICIAL + 0.5f).avance, 1e-4f)
        val segundo = linea.en(LineaDeTiempo.ESPERA_INICIAL + 1f + LineaDeTiempo.PAUSA + 0.25f)
        assertEquals(1, segundo.trazo)
        assertEquals(0.5f, segundo.avance, 1e-4f)
        assertTrue(linea.en(linea.total).terminado)
        assertFalse(linea.en(linea.total - 0.01f).terminado)
        assertEquals(linea.total + LineaDeTiempo.PERMANENCIA, linea.cierre, 1e-4f)
    }

    @Test
    fun `mientras se dibuja no empieza ninguna intrusion`() {
        val motor = MotorPartida()
        repeat(600) { motor.avanzar(0.5f, true, enEspera = true) }
        assertEquals(Fase.VIGILANCIA, motor.estado.fase)
        // La cuenta quedó donde iba y después se asegura un margen
        motor.avanzar(11.9f, true)
        motor.asegurarEspera(5f)
        motor.avanzar(4.9f, true)
        assertEquals(Fase.VIGILANCIA, motor.estado.fase)
        motor.avanzar(0.2f, true)
        assertEquals(Fase.INTRUSION, motor.estado.fase)
    }

    @Test
    fun `lee la respuesta del servidor`() {
        val t = Trazos.desdeJson(
            """{"caracter":"一","contornos":["$barra"],"medianas":[[[150,388],[874,388]]]}""",
        )
        assertEquals("一", t.caracter)
        assertEquals(recorrido, t.medianas.single())
    }

    /** Recorre todos los datos reales, si están descargados en base_datos. */
    @Test
    fun `todos los caracteres de la fuente se pueden construir`() {
        val archivo = File("../../base_datos/datos/makemeahanzi_trazos/graphics.txt")
        assumeTrue(archivo.isFile)
        var caracteres = 0
        var trazos = 0
        var imperfectos = 0
        var masVertices = 0
        var masSegundos = 0f
        archivo.forEachLine { linea ->
            // La respuesta del servidor solo cambia los nombres de los campos
            val t = Trazos.desdeJson(
                linea.replace("\"character\"", "\"caracter\"").replace("\"strokes\"", "\"contornos\"")
                    .replace("\"medians\"", "\"medianas\""),
            )
            val modelo = construir(t.caracter, t.contornos, t.medianas)
            caracteres++
            trazos += modelo.trazos.size
            masVertices = maxOf(masVertices, modelo.trazos.sumOf { it.total })
            masSegundos = maxOf(masSegundos, modelo.linea.total)
            for (contorno in t.contornos) {
                val puntos = poligono(contorno)
                if (areaDeTriangulos(puntos) > area(puntos) * 1.03f) imperfectos++
            }
        }
        println("caracteres=$caracteres trazos=$trazos imperfectos=$imperfectos vertices=$masVertices segundos=$masSegundos")
        assertTrue(caracteres > 9000)
        assertTrue("$imperfectos de $trazos trazos mal triangulados", imperfectos < trazos / 200)
    }
}
