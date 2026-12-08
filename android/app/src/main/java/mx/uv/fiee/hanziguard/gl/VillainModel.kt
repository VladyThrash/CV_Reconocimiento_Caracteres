package mx.uv.fiee.hanziguard.gl

import java.io.BufferedReader
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Expresiones del programa original (teclas 1 a 6). */
enum class Expresion(val etiqueta: String) {
    NEUTRO("Neutro"),
    FELIZ("Feliz"),
    ENOJADO("Enojado"),
    TRISTE("Triste"),
    LOCURA("Locura"),
    MALICIA("Malicia"),
}

/** Malla del rostro: 478 nodos, 917 triángulos y el contorno abierto de 37 nodos. */
class MallaRostro(val nodos: FloatArray, val triangulos: IntArray, val borde: IntArray) {
    val totalNodos get() = nodos.size / 3
    val totalTriangulos get() = triangulos.size / 3

    companion object {
        /** Lee el formato que genera `herramientas/extraer_malla.py`. */
        fun leer(lector: BufferedReader): MallaRostro {
            fun encabezado(nombre: String): Int {
                val partes = lector.readLine().trim().split(' ')
                require(partes[0] == nombre) { "Se esperaba la sección $nombre" }
                return partes[1].toInt()
            }

            val totalNodos = encabezado("nodos")
            val nodos = FloatArray(totalNodos * 3)
            for (i in 0 until totalNodos) {
                val p = lector.readLine().trim().split(' ')
                for (k in 0..2) nodos[i * 3 + k] = p[k].toFloat()
            }
            val totalTriangulos = encabezado("triangulos")
            val triangulos = IntArray(totalTriangulos * 3)
            for (i in 0 until totalTriangulos) {
                val p = lector.readLine().trim().split(' ')
                for (k in 0..2) triangulos[i * 3 + k] = p[k].toInt()
            }
            val totalBorde = encabezado("borde")
            val borde = lector.readLine().trim().split(' ').map { it.toInt() }.toIntArray()
            require(borde.size == totalBorde)
            return MallaRostro(nodos, triangulos, borde)
        }
    }
}

/**
 * Deformación de la malla por expresiones. Traducción directa de `aplicar_estado`,
 * `desplazar_region`, `desplazar_mandibula` y `cambiar_expresion` del programa en C.
 */
class AnimadorRostro(private val malla: MallaRostro) {
    /** Posiciones actuales (x, y, z por nodo). */
    val posiciones: FloatArray = FloatArray(malla.nodos.size)
    private val origen = FloatArray(malla.nodos.size)
    private val destino = FloatArray(malla.nodos.size)
    private var progreso = 1f
    private var duracion = DURACION_TRANSICION

    var expresion = Expresion.NEUTRO
        private set

    init {
        calcular(Expresion.NEUTRO, posiciones)
    }

    /** Inicia la transición hacia otra expresión desde la pose actual. */
    fun cambiar(nueva: Expresion, segundos: Float = DURACION_TRANSICION) {
        if (nueva == expresion) return
        duracion = segundos
        expresion = nueva
        posiciones.copyInto(origen)
        calcular(nueva, destino)
        progreso = 0f
    }

    /** Avanza la transición. Devuelve true si los nodos se movieron. */
    fun avanzar(segundos: Float): Boolean {
        if (progreso >= 1f) return false
        progreso = (progreso + segundos / duracion).coerceAtMost(1f)
        val s = progreso * progreso * (3f - 2f * progreso)
        for (i in posiciones.indices) posiciones[i] = origen[i] + (destino[i] - origen[i]) * s
        return true
    }

    /** Copia la pose actual en [salida] bajando la mandíbula, más cuanto más cerca de la boca. */
    fun conBoca(apertura: Float, salida: FloatArray) {
        posiciones.copyInto(salida)
        val cx = malla.nodos[NODO_BOCA * 3]
        val cy = malla.nodos[NODO_BOCA * 3 + 1]
        for (i in 0 until malla.totalNodos) {
            if (!esMandibula(i)) continue
            val dx = malla.nodos[i * 3] - cx
            val dy = malla.nodos[i * 3 + 1] - cy
            val distancia = sqrt(dx * dx + dy * dy)
            if (distancia < RADIO_BOCA) salida[i * 3 + 1] -= apertura * (1f - distancia / RADIO_BOCA)
        }
    }

    /** Pose final de una expresión (incluye los rasgos fijos de la máscara). */
    fun calcular(e: Expresion, salida: FloatArray) {
        malla.nodos.copyInto(salida)

        fun region(nodo: Int, dx: Float, dy: Float, dz: Float, radio: Float, soloMandibula: Boolean = false) {
            val cx = malla.nodos[nodo * 3]
            val cy = malla.nodos[nodo * 3 + 1]
            for (i in 0 until malla.totalNodos) {
                if (soloMandibula && !esMandibula(i)) continue
                val distX = malla.nodos[i * 3] - cx
                val distY = malla.nodos[i * 3 + 1] - cy
                val dist = sqrt(distX * distX + distY * distY)
                if (dist < radio) {
                    val peso = 1f - dist / radio
                    salida[i * 3] += dx * peso
                    salida[i * 3 + 1] += dy * peso
                    salida[i * 3 + 2] += dz * peso
                }
            }
        }

        fun mandibula(nodo: Int, dx: Float, dy: Float, dz: Float, radio: Float) =
            region(nodo, dx, dy, dz, radio, soloMandibula = true)

        // Rasgos de la máscara de Anonymous (siempre puestos)
        region(61, -0.03f, 0.07f, 0.02f, 0.22f)
        region(291, 0.03f, 0.07f, 0.02f, 0.22f)
        region(205, 0.00f, 0.03f, 0.06f, 0.20f)
        region(425, 0.00f, 0.03f, 0.06f, 0.20f)
        region(50, 0.00f, 0.00f, 0.05f, 0.20f)
        region(280, 0.00f, 0.00f, 0.05f, 0.20f)
        region(1, 0.00f, -0.01f, 0.09f, 0.14f)
        region(152, 0.00f, 0.00f, 0.08f, 0.18f)
        region(66, 0.00f, 0.00f, 0.03f, 0.20f)
        region(296, 0.00f, 0.00f, 0.03f, 0.20f)
        region(468, 0.00f, 0.00f, -0.02f, 0.13f)
        region(473, 0.00f, 0.00f, -0.02f, 0.13f)

        when (e) {
            Expresion.NEUTRO -> Unit
            Expresion.FELIZ -> {
                region(61, -0.07f, 0.12f, 0.03f, 0.22f)
                region(291, 0.07f, 0.12f, 0.03f, 0.22f)
                mandibula(16, 0.0f, -0.12f, 0.0f, 0.34f)
                region(205, 0.0f, 0.05f, 0.05f, 0.20f)
                region(425, 0.0f, 0.05f, 0.05f, 0.20f)
                region(145, 0.0f, 0.025f, 0.0f, 0.10f)
                region(374, 0.0f, 0.025f, 0.0f, 0.10f)
            }
            Expresion.ENOJADO -> {
                region(55, 0.03f, -0.11f, 0.06f, 0.22f)
                region(285, -0.03f, -0.11f, 0.06f, 0.22f)
                region(63, -0.03f, 0.05f, 0.00f, 0.20f)
                region(293, 0.03f, 0.05f, 0.00f, 0.20f)
                region(159, 0.0f, -0.03f, 0.0f, 0.10f)
                region(386, 0.0f, -0.03f, 0.0f, 0.10f)
                region(61, 0.0f, -0.08f, 0.0f, 0.20f)
                region(291, 0.0f, -0.08f, 0.0f, 0.20f)
                mandibula(16, 0.0f, -0.07f, 0.02f, 0.30f)
            }
            Expresion.TRISTE -> {
                region(55, 0.0f, 0.10f, 0.03f, 0.22f)
                region(285, 0.0f, 0.10f, 0.03f, 0.22f)
                region(63, 0.0f, -0.04f, 0.0f, 0.20f)
                region(293, 0.0f, -0.04f, 0.0f, 0.20f)
                region(159, 0.0f, -0.035f, 0.0f, 0.10f)
                region(386, 0.0f, -0.035f, 0.0f, 0.10f)
                region(61, 0.02f, -0.11f, 0.0f, 0.20f)
                region(291, -0.02f, -0.11f, 0.0f, 0.20f)
                mandibula(17, 0.0f, 0.04f, 0.05f, 0.22f)
            }
            Expresion.LOCURA -> {
                region(65, 0.0f, 0.10f, 0.03f, 0.25f)
                region(295, 0.0f, 0.14f, 0.03f, 0.25f)
                region(159, 0.0f, 0.05f, 0.0f, 0.10f)
                region(386, 0.0f, 0.05f, 0.0f, 0.10f)
                region(145, 0.0f, -0.03f, 0.0f, 0.10f)
                region(374, 0.0f, -0.03f, 0.0f, 0.10f)
                region(468, 0.0f, 0.0f, 0.06f, 0.16f)
                region(473, 0.0f, 0.0f, 0.06f, 0.16f)
                region(61, -0.10f, 0.17f, 0.04f, 0.26f)
                region(291, 0.10f, 0.17f, 0.04f, 0.26f)
                region(205, 0.0f, 0.06f, 0.05f, 0.20f)
                region(425, 0.0f, 0.06f, 0.05f, 0.20f)
                mandibula(16, 0.0f, -0.22f, 0.0f, 0.38f)
            }
            Expresion.MALICIA -> {
                region(61, -0.06f, 0.13f, 0.03f, 0.22f)
                region(291, 0.02f, -0.03f, 0.0f, 0.18f)
                region(295, 0.0f, 0.12f, 0.03f, 0.22f)
                region(65, 0.0f, -0.05f, 0.05f, 0.20f)
                region(159, 0.0f, -0.035f, 0.0f, 0.10f)
                region(386, 0.0f, -0.02f, 0.0f, 0.10f)
                mandibula(16, 0.0f, -0.05f, 0.0f, 0.30f)
            }
        }
    }

    private fun esMandibula(i: Int) = i in LABIO_INFERIOR_INTERNO || malla.nodos[i * 3 + 1] < -0.40f

    private companion object {
        const val DURACION_TRANSICION = 0.28f
        const val NODO_BOCA = 16
        const val RADIO_BOCA = 0.36f
        val LABIO_INFERIOR_INTERNO = intArrayOf(95, 88, 178, 87, 14, 317, 402, 318, 324)
    }
}

/**
 * Vértices intercalados de un grupo de triángulos sin índices:
 * posición (3), normal (3), uv (2), baricéntrica (3).
 */
class BufferVertices(maxTriangulos: Int) {
    val datos = FloatArray(maxTriangulos * 3 * PASO)
    var vertices = 0
        private set

    fun vaciar() {
        vertices = 0
    }

    /** Agrega un triángulo con normal unitaria por faceta (producto cruz). */
    fun triangulo(
        a: FloatArray, b: FloatArray, c: FloatArray,
        ua: Float = 0f, va: Float = 0f,
        ub: Float = 0f, vb: Float = 0f,
        uc: Float = 0f, vc: Float = 0f,
    ) {
        val ux = b[0] - a[0]
        val uy = b[1] - a[1]
        val uz = b[2] - a[2]
        val vx = c[0] - a[0]
        val vy = c[1] - a[1]
        val vz = c[2] - a[2]
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val largo = sqrt(nx * nx + ny * ny + nz * nz)
        if (largo > 0f) {
            nx /= largo
            ny /= largo
            nz /= largo
        }
        vertice(a, nx, ny, nz, ua, va, 0)
        vertice(b, nx, ny, nz, ub, vb, 1)
        vertice(c, nx, ny, nz, uc, vc, 2)
    }

    private fun vertice(p: FloatArray, nx: Float, ny: Float, nz: Float, u: Float, v: Float, esquina: Int) {
        var i = vertices * PASO
        datos[i++] = p[0]
        datos[i++] = p[1]
        datos[i++] = p[2]
        datos[i++] = nx
        datos[i++] = ny
        datos[i++] = nz
        datos[i++] = u
        datos[i++] = v
        datos[i++] = if (esquina == 0) 1f else 0f
        datos[i++] = if (esquina == 1) 1f else 0f
        datos[i] = if (esquina == 2) 1f else 0f
        vertices++
    }

    companion object {
        const val PASO = 11
    }
}

/** Construye las tres piezas del villano: cara, nuca y capucha (cascarón y borde). */
class GeometriaVillano(private val malla: MallaRostro) {
    private val n = malla.borde.size

    val cara = BufferVertices(malla.totalTriangulos)
    val nuca = BufferVertices(n * ANILLOS_NUCA * 2)
    val capucha = BufferVertices(n * ANILLOS_CAPUCHA * 2)
    val bordeCapucha = BufferVertices(n * LADOS_BORDE * 2)

    /** La (u, v) se calcula una sola vez con la pose original para que la textura siga a la piel. */
    private val u = FloatArray(malla.totalNodos) { (malla.nodos[it * 3] - UV_X0) / UV_DX }
    private val v = FloatArray(malla.totalNodos) { (malla.nodos[it * 3 + 1] - UV_Y0) / UV_DY }

    fun reconstruir(pos: FloatArray) {
        construirCara(pos)
        var cx = 0f
        var cy = 0f
        var zMin = 1000f
        for (i in malla.borde) {
            cx += pos[i * 3]
            cy += pos[i * 3 + 1]
            if (pos[i * 3 + 2] < zMin) zMin = pos[i * 3 + 2]
        }
        cx /= n
        cy /= n
        construirNuca(pos, cx, cy, zMin - PROFUNDIDAD_NUCA)
        construirCapucha(pos, cx, cy, zMin - PROFUNDIDAD_CAPUCHA)
    }

    private fun nodo(pos: FloatArray, i: Int, salida: FloatArray) {
        salida[0] = pos[i * 3]
        salida[1] = pos[i * 3 + 1]
        salida[2] = pos[i * 3 + 2]
    }

    private fun construirCara(pos: FloatArray) {
        cara.vaciar()
        val a = FloatArray(3)
        val b = FloatArray(3)
        val c = FloatArray(3)
        for (t in 0 until malla.totalTriangulos) {
            val n1 = malla.triangulos[t * 3]
            val n2 = malla.triangulos[t * 3 + 1]
            val n3 = malla.triangulos[t * 3 + 2]
            nodo(pos, n1, a)
            nodo(pos, n2, b)
            nodo(pos, n3, c)
            cara.triangulo(a, b, c, u[n1], v[n1], u[n2], v[n2], u[n3], v[n3])
        }
    }

    private fun construirNuca(pos: FloatArray, cx: Float, cy: Float, zAtras: Float) {
        nuca.vaciar()
        fun punto(r: Int, j: Int): FloatArray {
            val b = malla.borde[j]
            val ang = r * (PI / 2f) / ANILLOS_NUCA
            return floatArrayOf(
                cx + (pos[b * 3] - cx) * cos(ang),
                cy + (pos[b * 3 + 1] - cy) * cos(ang),
                pos[b * 3 + 2] + (zAtras - pos[b * 3 + 2]) * sin(ang),
            )
        }
        for (r in 0 until ANILLOS_NUCA) {
            for (j in 0 until n) {
                val j2 = (j + 1) % n
                val a = punto(r, j)
                val b = punto(r, j2)
                val c = punto(r + 1, j2)
                val d = punto(r + 1, j)
                val i1 = malla.borde[j]
                val i2 = malla.borde[j2]
                nuca.triangulo(a, b, c, u[i1], v[i1], u[i2], v[i2], u[i2], v[i2])
                nuca.triangulo(a, c, d, u[i1], v[i1], u[i2], v[i2], u[i1], v[i1])
            }
        }
    }

    private fun construirCapucha(pos: FloatArray, cx: Float, cy: Float, zAtras: Float) {
        capucha.vaciar()
        bordeCapucha.vaciar()
        val pesos = floatArrayOf(1f, 2f, 3f, 2f, 1f)

        fun punto(r: Int, j: Int): FloatArray {
            // Se suaviza el contorno promediando cada nodo con dos vecinos por lado
            var bx = 0f
            var by = 0f
            var bz = 0f
            for (k in -2..2) {
                val i = malla.borde[(j + k + n) % n]
                bx += pesos[k + 2] * pos[i * 3]
                by += pesos[k + 2] * pos[i * 3 + 1]
                bz += pesos[k + 2] * pos[i * 3 + 2]
            }
            bx /= 9f
            by /= 9f
            bz /= 9f
            val ang = r * (PI / 2f) / ANILLOS_CAPUCHA
            val pliegue = 1f + 0.04f * sin(j * 2f * PI * 5f / n) * sin(ang)
            val z0 = bz + 0.10f
            return floatArrayOf(
                cx + (bx - cx) * ESCALA_CAPUCHA * pliegue * cos(ang),
                cy + (by - cy) * ESCALA_CAPUCHA * pliegue * cos(ang),
                z0 + (zAtras - z0) * sin(ang),
            )
        }

        for (r in 0 until ANILLOS_CAPUCHA) {
            for (j in 0 until n) {
                val j2 = (j + 1) % n
                val a = punto(r, j)
                val b = punto(r, j2)
                val c = punto(r + 1, j2)
                val d = punto(r + 1, j)
                capucha.triangulo(a, b, c)
                capucha.triangulo(a, c, d)
            }
        }

        // Borde enrollado: un tubo delgado que sigue el contorno
        val tubo = Array(n) { j ->
            val p = punto(0, j)
            var rx = p[0] - cx
            var ry = p[1] - cy
            val largo = sqrt(rx * rx + ry * ry)
            rx /= largo
            ry /= largo
            Array(LADOS_BORDE) { t ->
                val ang = t * 2f * PI / LADOS_BORDE
                floatArrayOf(
                    p[0] + RADIO_BORDE * cos(ang) * rx,
                    p[1] + RADIO_BORDE * cos(ang) * ry,
                    p[2] + RADIO_BORDE * sin(ang),
                )
            }
        }
        for (j in 0 until n) {
            val j2 = (j + 1) % n
            for (t in 0 until LADOS_BORDE) {
                val t2 = (t + 1) % LADOS_BORDE
                bordeCapucha.triangulo(tubo[j][t], tubo[j2][t], tubo[j2][t2])
                bordeCapucha.triangulo(tubo[j][t], tubo[j2][t2], tubo[j][t2])
            }
        }
    }

    private companion object {
        const val PI = Math.PI.toFloat()
        const val UV_X0 = -0.66f
        const val UV_DX = 1.32f
        const val UV_Y0 = -0.82f
        const val UV_DY = 1.64f
        const val ANILLOS_NUCA = 5
        const val PROFUNDIDAD_NUCA = 0.45f
        const val ANILLOS_CAPUCHA = 6
        const val ESCALA_CAPUCHA = 1.14f
        const val PROFUNDIDAD_CAPUCHA = 0.75f
        const val LADOS_BORDE = 8
        const val RADIO_BORDE = 0.05f
    }
}
