package mx.uv.fiee.hanziguard.gl

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Programa GLSL compilado, con caché de ubicaciones de uniformes. */
class ShaderProgram(vertices: String, fragmentos: String) {
    val id: Int
    private val uniformes = HashMap<String, Int>()

    init {
        val vs = compilar(GLES30.GL_VERTEX_SHADER, vertices)
        val fs = compilar(GLES30.GL_FRAGMENT_SHADER, fragmentos)
        id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, vs)
        GLES30.glAttachShader(id, fs)
        GLES30.glLinkProgram(id)
        val estado = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, estado, 0)
        check(estado[0] == GLES30.GL_TRUE) { "Error al enlazar shaders: ${GLES30.glGetProgramInfoLog(id)}" }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
    }

    fun usar() = GLES30.glUseProgram(id)

    fun uniforme(nombre: String): Int = uniformes.getOrPut(nombre) { GLES30.glGetUniformLocation(id, nombre) }

    fun atributo(nombre: String): Int = GLES30.glGetAttribLocation(id, nombre)

    private fun compilar(tipo: Int, codigo: String): Int {
        val shader = GLES30.glCreateShader(tipo)
        // La directiva #version debe ser el primer texto del shader
        GLES30.glShaderSource(shader, codigo.trimIndent().trimStart())
        GLES30.glCompileShader(shader)
        val estado = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, estado, 0)
        check(estado[0] == GLES30.GL_TRUE) { "Error al compilar shader: ${GLES30.glGetShaderInfoLog(shader)}" }
        return shader
    }
}

fun bufferDeFlotantes(tamano: Int): FloatBuffer =
    ByteBuffer.allocateDirect(tamano * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

/** Conecta un atributo a un buffer intercalado en memoria del cliente. */
fun FloatBuffer.enlazarAtributo(ubicacion: Int, componentes: Int, desplazamiento: Int, paso: Int) {
    if (ubicacion < 0) return
    position(desplazamiento)
    GLES30.glEnableVertexAttribArray(ubicacion)
    GLES30.glVertexAttribPointer(ubicacion, componentes, GLES30.GL_FLOAT, false, paso * Float.SIZE_BYTES, this)
}
