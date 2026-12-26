package app.svitlograf

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.install(this)
        CloudReports.resumeMonitoring(this)
        Prefs(this).removeOrphans()
        DynamicColors.applyToActivitiesIfAvailable(this)
        // 2.0: light / dark / system theme chosen in Settings.
        AppCompatDelegate.setDefaultNightMode(
            getSharedPreferences(Prefs.NAME, MODE_PRIVATE).getInt(THEME_KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
        )
    }

    companion object { const val THEME_KEY = "theme_mode" }
}
