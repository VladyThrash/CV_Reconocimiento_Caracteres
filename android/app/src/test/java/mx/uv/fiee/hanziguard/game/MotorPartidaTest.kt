package mx.uv.fiee.hanziguard.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class MotorPartidaTest {
    private val motor = MotorPartida(Random(7))

    private fun atacar(disponible: Boolean = true): Objetivo {
        motor.iniciarIntrusion(disponible)
        return motor.estado.objetivo!!
    }

    private fun erroneo() = OBJETIVOS.first { it != motor.estado.objetivo }.caracter

    @Test
    fun `la primera intrusion llega sola`() {
        repeat(11) { motor.avanzar(1f, true) }
        assertEquals(Fase.VIGILANCIA, motor.estado.fase)
        motor.avanzar(1.5f, true)
        assertEquals(Fase.INTRUSION, motor.estado.fase)
        assertEquals(Suceso.INTRUSION, motor.estado.aviso?.suceso)
    }

    @Test
    fun `sin intrusiones no hay ataques automaticos`() {
        motor.intrusionesActivas = false
        repeat(300) { motor.avanzar(1f, true) }
        assertEquals(Fase.VIGILANCIA, motor.estado.fase)
    }

    @Test
    fun `tres parches correctos neutralizan al intruso`() {
        repeat(2) {
            motor.fijar(atacar().caracter)
            assertEquals(Fase.VIGILANCIA, motor.estado.fase)
            assertEquals(Suceso.ATAQUE_REPELIDO, motor.estado.aviso?.suceso)
        }
        motor.fijar(atacar().caracter)
        assertEquals(Fase.VICTORIA, motor.estado.fase)
        assertEquals(0f, motor.estado.intruso, 0f)
    }

    @Test
    fun `cada caracter equivocado se penaliza una sola vez por ataque`() {
        atacar()
        val mal = erroneo()
        motor.fijar(mal)
        motor.fijar(mal)
        assertEquals(94f, motor.estado.cortafuegos, 0.001f)
        assertEquals(Fase.INTRUSION, motor.estado.fase)
    }

    @Test
    fun `agotar el tiempo dana el cortafuegos`() {
        atacar()
        repeat(30) { motor.avanzar(1f, true) }
        assertEquals(Fase.VIGILANCIA, motor.estado.fase)
        assertEquals(Suceso.TIEMPO_AGOTADO, motor.estado.aviso?.suceso)
        assertEquals(100f - 30f - 20f, motor.estado.cortafuegos, 0.001f)
    }

    @Test
    fun `sin reconocimiento el ataque no causa dano`() {
        atacar(disponible = false)
        motor.fijar(erroneo())
        repeat(12) { motor.avanzar(1f, false) }
        assertEquals(Fase.VIGILANCIA, motor.estado.fase)
        assertEquals(Suceso.INTRUSO_SE_RETIRA, motor.estado.aviso?.suceso)
        assertEquals(100f, motor.estado.cortafuegos, 0f)
    }

    @Test
    fun `perder la conexion a mitad del ataque detiene el dano`() {
        atacar()
        repeat(30) { motor.avanzar(1f, false) }
        assertEquals(100f, motor.estado.cortafuegos, 0f)
        assertEquals(Suceso.INTRUSO_SE_RETIRA, motor.estado.aviso?.suceso)
    }

    @Test
    fun `el cortafuegos en cero es derrota y reiniciar restaura todo`() {
        motor.intrusionesActivas = false
        repeat(3) {
            if (motor.estado.fase == Fase.VIGILANCIA) {
                motor.iniciarIntrusion(true)
                motor.avanzar(30f, true)
            }
        }
        assertEquals(Fase.DERROTA, motor.estado.fase)
        assertEquals(0f, motor.estado.cortafuegos, 0f)
        motor.reiniciar()
        assertEquals(EstadoPartida(), motor.estado)
    }

    @Test
    fun `no repite el objetivo anterior y fuera de un ataque no pasa nada`() {
        var anterior: Objetivo? = null
        repeat(40) {
            val objetivo = atacar()
            assertNotEquals(anterior, objetivo)
            anterior = objetivo
            motor.avanzar(30f, false)
        }
        motor.fijar("山")
        assertNull(motor.estado.objetivo)
        assertEquals(100f, motor.estado.intruso, 0f)
    }
}
