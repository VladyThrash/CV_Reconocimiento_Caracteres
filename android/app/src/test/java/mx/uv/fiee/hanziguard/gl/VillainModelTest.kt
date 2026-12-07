package mx.uv.fiee.hanziguard.gl

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

/**
 * Compara la traducción a Kotlin con la salida del programa original en C
 * (`referencia_villano.txt`, generada compilando sus propias funciones).
 */
class VillainModelTest {
    private val malla = File("src/main/assets/enemigo/malla.txt").bufferedReader().use(MallaRostro::leer)

    private val referencia: Map<String, List<FloatArray>> = run {
        val secciones = LinkedHashMap<String, MutableList<FloatArray>>()
        var actual = mutableListOf<FloatArray>()
        javaClass.getResourceAsStream("/referencia_villano.txt")!!.bufferedReader().forEachLine { linea ->
            if (linea.first().isLetter()) {
                actual = mutableListOf()
                secciones[linea] = actual
            } else {
                actual.add(linea.split(' ').map { it.toFloat() }.toFloatArray())
            }
        }
        secciones
    }

    @Test
    fun `la malla tiene el tamano del original`() {
        assertEquals(478, malla.totalNodos)
        assertEquals(917, malla.totalTriangulos)
        assertEquals(37, malla.borde.size)
    }

    @Test
    fun `las seis expresiones coinciden con el programa en C`() {
        val animador = AnimadorRostro(malla)
        val salida = FloatArray(malla.nodos.size)
        Expresion.entries.forEachIndexed { indice, expresion ->
            animador.calcular(expresion, salida)
            val esperado = referencia.getValue("expresion ${indice + 1}")
            assertEquals(478, esperado.size)
            for (i in esperado.indices) for (k in 0..2) {
                assertEquals("$expresion nodo $i eje $k", esperado[i][k], salida[i * 3 + k], 1e-4f)
            }
        }
    }

    @Test
    fun `la nuca y la capucha coinciden con el programa en C`() {
        val animador = AnimadorRostro(malla)
        val pose = FloatArray(malla.nodos.size)
        animador.calcular(Expresion.LOCURA, pose)
        val geometria = GeometriaVillano(malla)
        geometria.reconstruir(pose)

        for ((nombre, buffer) in listOf("nuca" to geometria.nuca, "capucha" to geometria.capucha)) {
            val esperado = referencia.getValue(nombre)
            assertEquals(nombre, esperado.size * 6, buffer.vertices)
            // El primer vértice de cada par de triángulos es el punto (anillo, columna)
            esperado.forEachIndexed { i, punto ->
                val base = i * 6 * BufferVertices.PASO
                for (k in 0..2) assertEquals("$nombre punto $i", punto[k], buffer.datos[base + k], 1e-4f)
            }
        }
    }

    @Test
    fun `las normales son unitarias`() {
        val geometria = GeometriaVillano(malla)
        geometria.reconstruir(AnimadorRostro(malla).posiciones)
        for (buffer in listOf(geometria.cara, geometria.nuca, geometria.capucha, geometria.bordeCapucha)) {
            for (v in 0 until buffer.vertices) {
                val b = v * BufferVertices.PASO
                val x = buffer.datos[b + 3]
                val y = buffer.datos[b + 4]
                val z = buffer.datos[b + 5]
                val largo = sqrt(x * x + y * y + z * z)
                // Un triángulo degenerado (punta de la nuca) deja la normal en cero
                if (largo > 0f) assertEquals(1f, largo, 1e-3f)
            }
        }
    }

    @Test
    fun `la transicion llega exactamente a la expresion destino`() {
        val animador = AnimadorRostro(malla)
        val destino = FloatArray(malla.nodos.size)
        animador.calcular(Expresion.FELIZ, destino)
        animador.cambiar(Expresion.FELIZ)
        repeat(40) { animador.avanzar(0.016f) }
        for (i in destino.indices) assertEquals(destino[i], animador.posiciones[i], 1e-5f)
        assertEquals(false, animador.avanzar(0.016f))
    }
}
