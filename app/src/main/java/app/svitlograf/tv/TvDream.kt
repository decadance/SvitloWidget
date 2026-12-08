package app.svitlograf.tv

import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import app.svitlograf.R
import app.svitlograf.localized
import com.google.android.material.color.DynamicColors
import kotlin.random.Random

/** Screensaver: the same board, dark, nudged every minute against burn-in. */
class TvDream : DreamService() {
    private var board: TvBoard? = null
    private var content: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val shift = object : Runnable {
        override fun run() {
            val d = resources.displayMetrics.density
            content?.animate()?.translationX(Random.nextInt(-16, 17) * d)?.translationY(Random.nextInt(-10, 11) * d)
                ?.setDuration(2_000)?.start()
            board?.next()
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val base = localized()
        val cfg = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val themed = DynamicColors.wrapContextIfAvailable(
            ContextThemeWrapper(base.createConfigurationContext(cfg), R.style.Theme_Svitlograf_Tv),
        )
        val root = LayoutInflater.from(themed).inflate(R.layout.tv_board, null)
        root.findViewById<View>(R.id.tv_actions).visibility = View.GONE
        content = root.findViewById(R.id.tv_content)
        setContentView(root)
        board = TvBoard(root, interactive = false)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        board?.start()
        handler.postDelayed(shift, 60_000)
    }

    override fun onDreamingStopped() {
        handler.removeCallbacks(shift)
        board?.stop()
        super.onDreamingStopped()
    }
}
