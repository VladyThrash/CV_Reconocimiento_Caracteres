package mx.uv.fiee.hanziguard

import mx.uv.fiee.hanziguard.camera.Recorte
import mx.uv.fiee.hanziguard.camera.Rectangulo
import mx.uv.fiee.hanziguard.camera.RegionPixeles
import mx.uv.fiee.hanziguard.game.Estabilizador
import mx.uv.fiee.hanziguard.net.ClienteReconocimiento
import mx.uv.fiee.hanziguard.net.Ficha
import mx.uv.fiee.hanziguard.net.Reconocimiento
import mx.uv.fiee.hanziguard.net.Salud
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EscaneoTest {

    @Test
    fun `una reticula cuadrada en pantalla recorta un cuadrado de la imagen`() {
        // Imagen vertical 960x1280 mostrada en una pantalla 1080x2400
        val recorte = Recorte.centrado(960, 1280, 1080, 2400)
        assertEquals(0.6f, recorte.escalaX, 0.001f)
        assertEquals(1f, recorte.escalaY, 0f)
        val lado = 756f
        val reticula = Rectangulo((1080 - lado) / 2 / 1080, 0.4f, lado / 1080, lado / 2400)
        val px = RegionPixeles.de(recorte.vistaAImagen(reticula), 960, 1280)
        assertEquals(px.ancho.toFloat(), px.alto.toFloat(), 1.5f)
        assertEquals(480f, px.x + px.ancho / 2f, 1.5f)
    }

    @Test
    fun `una vista mas ancha que la imagen recorta en vertical`() {
        val recorte = Recorte.centrado(960, 1280, 1000, 1000)
        assertEquals(1f, recorte.escalaX, 0f)
        assertEquals(0.75f, recorte.escalaY, 0.001f)
    }

    @Test
    fun `la region nunca sale de la imagen`() {
        val px = RegionPixeles.de(Rectangulo(-0.2f, 0.9f, 1.5f, 0.5f), 100, 200)
        assertEquals(0, px.x)
        assertEquals(100, px.ancho)
        assertEquals(200, px.y + px.alto)
    }

    @Test
    fun `el estabilizador exige repeticiones con confianza`() {
        val e = Estabilizador()
        assertNull(e.observar("山", 0.9f))
        assertEquals("山", e.observar("山", 0.8f))
        assertNull(e.observar("水", 0.9f))
        assertNull(e.observar("水", 0.2f))
        assertNull(e.observar("水", 0.9f))
        assertNull(e.observar(null, 0f))
    }

    @Test
    fun `lee la respuesta del servidor`() {
        val r = Reconocimiento.desdeJson(
            """{"modelo_cargado":true,"hay_trazo":true,"caja":{"x":0.1,"y":0.2,"w":0.5,"h":0.6},
               "candidatos":[{"caracter":"山","confianza":0.91},{"caracter":"出","confianza":0.04}],
               "vista_modelo":null,"ms":12.5}""",
        )
        assertEquals("山", r.principal?.caracter)
        assertEquals(0.6f, r.caja!!.alto, 0.0001f)
        assertNull(r.vistaModelo)
    }

    @Test
    fun `lee respuestas sin trazo y sin modelo`() {
        val r = Reconocimiento.desdeJson(
            """{"modelo_cargado":false,"hay_trazo":false,"caja":null,"candidatos":[],"vista_modelo":null,"ms":3}""",
        )
        assertNull(r.caja)
        assertNull(r.principal)
        val s = Salud.desdeJson("""{"estado":"ok","modelo_cargado":false,"clases":0,"detalle":"falta"}""")
        assertEquals("falta", s.detalle)
    }

    @Test
    fun `normaliza direcciones de servidor`() {
        assertEquals("http://192.168.1.5:8000", ClienteReconocimiento.normalizar(" 192.168.1.5:8000/ "))
        assertEquals("https://ejemplo.mx", ClienteReconocimiento.normalizar("https://ejemplo.mx"))
        assertNull(ClienteReconocimiento.normalizar(""))
        assertNull(ClienteReconocimiento.normalizar("ftp://x"))
    }

    @Test
    fun `lee la ficha de un caracter`() {
        val f = Ficha.desdeJson(
            """{"caracter":"好","pinyin":["hǎo"],"significado":"bueno, bien","idioma":"es","sin_revisar":true,
               "radical":{"caracter":"女","pinyin":["nǚ"],"significado":"mujer","idioma":"es"},
               "componentes":[{"caracter":"子","pinyin":[],"significado":null,"idioma":null}]}""",
        )
        assertEquals(listOf("hǎo"), f.pinyin)
        assertEquals("mujer", f.radical?.significado)
        assertNull(f.componentes.single().significado)
        assertEquals(true, f.sinRevisar)
        // Un servidor sin actualizar no manda la familia
        assertEquals(emptyList<String>(), f.familia.map { it.caracter })
    }

    @Test
    fun `lee la familia de un caracter`() {
        val f = Ficha.desdeJson(
            """{"caracter":"好","pinyin":["hǎo"],"significado":null,"idioma":null,"radical":null,"componentes":[],
               "familia":[{"caracter":"她","pinyin":["tā"],"significado":"ella","idioma":"es"}]}""",
        )
        assertEquals("ella", f.familia.single().significado)
    }
}
