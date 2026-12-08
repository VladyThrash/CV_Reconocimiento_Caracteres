package mx.uv.fiee.hanziguard.cine

import mx.uv.fiee.hanziguard.gl.CamaraCine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinematicaTest {
    private fun Reproductor.correr(segundos: Float) {
        repeat((segundos * 10).toInt()) { avanzar(0.1f) }
    }

    @Test
    fun `dura entre minuto y medio y tres minutos`() {
        assertTrue(Reproductor(GUION).duracionTotal in 90f..180f)
    }

    @Test
    fun `fotogramas y subtitulos caben en su acto sin encimarse`() {
        for (acto in GUION) {
            val tiempos = acto.fotogramas.map { it.segundo }
            assertEquals(0f, tiempos.first(), 0f)
            assertEquals(tiempos.sorted().distinct(), tiempos)
            assertTrue(tiempos.last() <= acto.duracion)
            acto.subtitulos.zipWithNext().forEach { (a, b) -> assertTrue(a.texto, a.hasta <= b.desde) }
            for (s in acto.subtitulos) {
                assertTrue(s.texto, s.hasta <= acto.duracion)
                // Ritmo de lectura cómodo
                assertTrue(s.texto, s.texto.length / (s.hasta - s.desde) <= 18f)
            }
        }
    }

    @Test
    fun `el villano muestra al menos cuatro gestos`() {
        val gestos = GUION.flatMap { it.fotogramas }.filter { it.villano }.map { it.expresion }.toSet()
        assertTrue(gestos.size >= 4)
    }

    @Test
    fun `interpola camara e intensidades entre dos fotogramas`() {
        val claves = listOf(
            Fotograma(0f, CamaraCine(0f, 0f, 2f, 0f)),
            Fotograma(4f, CamaraCine(90f, 10f, 6f, 1f), villano = true, lluvia = 1f),
        )
        val medio = Reproductor.interpolar(claves, 2f)
        assertEquals(45f, medio.camara.orbita, 1e-3f)
        assertEquals(4f, medio.camara.distancia, 1e-3f)
        assertEquals(0.5f, medio.lluvia, 1e-3f)
        assertFalse(medio.villano)
        assertTrue(Reproductor.interpolar(claves, 4f).villano)
    }

    @Test
    fun `recorre los actos en orden y termina`() {
        val r = Reproductor(GUION)
        val vistos = mutableListOf(r.cuadro().acto)
        while (!r.terminado) {
            r.avanzar(0.1f)
            if (r.cuadro().acto != vistos.last()) vistos.add(r.cuadro().acto)
        }
        assertEquals(GUION.indices.toList(), vistos)
        assertEquals(1f, r.cuadro().avance, 1e-3f)
    }

    @Test
    fun `la pausa detiene el reloj y reiniciar vuelve al principio`() {
        val r = Reproductor(GUION)
        r.correr(25f)
        val antes = r.cuadro()
        assertEquals(1, antes.acto)
        r.pausado = true
        r.correr(10f)
        assertEquals(antes, r.cuadro())
        r.reiniciar()
        assertEquals(0, r.cuadro().acto)
        assertEquals(0f, r.cuadro().segundo, 0f)
        assertFalse(r.pausado)
    }

    @Test
    fun `la camara de frente queda sobre el eje z`() {
        val (x, y, z) = CamaraCine(0f, 0f, 3f, 0.5f).posicion()
        assertEquals(0f, x, 1e-4f)
        assertEquals(0.5f, y, 1e-4f)
        assertEquals(3f, z, 1e-4f)
    }
}
