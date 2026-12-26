package app.svitlograf

import android.os.BatteryManager
import android.os.SystemClock
import android.widget.TextView
import kotlin.math.roundToInt

/** The samples cover the whole device. Bracket motion with two still periods to reduce drift. */
internal class MeadowPower(private val view: MeadowView, private val button: TextView) : Runnable {
    private val battery = button.context.getSystemService(BatteryManager::class.java)
    private var started = 0L
    private var running = false
    private val still = ArrayList<Int>()
    private val live = ArrayList<Int>()
    private val ctx get() = button.context

    init {
        button.setOnClickListener {
            if (running) stop() else {
                still.clear()
                live.clear()
                started = SystemClock.elapsedRealtime()
                running = true
                button.keepScreenOn = true
                run()
            }
        }
    }

    override fun run() {
        if (!running) return
        val seconds = ((SystemClock.elapsedRealtime()-started)/1000L).toInt()
        val current = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (!view.canMeasure() || battery.isCharging || current == Int.MIN_VALUE || current > 0) {
            stop(ctx.getString(R.string.meadow_unavailable))
            return
        }
        if (seconds >= 90) {
            if (still.size < 25 || live.size < 25) stop(ctx.getString(R.string.meadow_unavailable))
            else stop(ctx.getString(R.string.meadow_result, (still.average()/1000).roundToInt(), (live.average()/1000).roundToInt()))
            return
        }
        val active = seconds in 24..65
        view.hold = !active
        if (current < 0) when (seconds) {
            in 6..23, in 72..89 -> still.add(-current)
            in 30..65 -> live.add(-current)
        }
        button.text = ctx.getString(if (active) R.string.meadow_running else R.string.meadow_still, 90-seconds)
        button.postDelayed(this,1000)
    }

    fun stop(message: String = ctx.getString(R.string.meadow_measure)) {
        if (!running) return
        running = false
        button.removeCallbacks(this)
        button.keepScreenOn = false
        view.hold = false
        button.text = message
    }
}
