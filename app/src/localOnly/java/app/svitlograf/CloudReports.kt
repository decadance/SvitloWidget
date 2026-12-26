package app.svitlograf

import android.content.Context

internal object CloudReports {
    const val available = false
    fun resumeMonitoring(ctx: Context) = Unit
    fun enabled(ctx: Context) = false
    fun enable(ctx: Context, value: Boolean) = false
    fun beginHomeDraw(ctx: Context): (() -> Unit)? = null
    fun send(ctx: Context, category: Int, body: String): Int = 0
}
