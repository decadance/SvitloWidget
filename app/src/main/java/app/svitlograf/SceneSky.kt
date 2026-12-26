package app.svitlograf

import android.graphics.*

/** Sun position changes continuously, but the gradient only depends on its exact ARGB stops. */
internal class SkyGradient(private val end: Float, private val stops: FloatArray) {
    private val current = IntArray(stops.size)
    private var cached: LinearGradient? = null

    fun shader(a: Int, b: Int, c: Int, d: Int, e: Int = 0): LinearGradient {
        val last = cached
        if (last != null && current[0] == a && current[1] == b && current[2] == c &&
            current[3] == d && (current.size == 4 || current[4] == e)) return last
        current[0] = a
        current[1] = b
        current[2] = c
        current[3] = d
        if (current.size == 5) current[4] = e
        return LinearGradient(0f, 0f, 0f, end, current.copyOf(), stops, Shader.TileMode.CLAMP).also { cached = it }
    }
}
