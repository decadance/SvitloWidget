package app.svitlograf.ui.main

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import app.svitlograf.R
import app.svitlograf.update.ApkInstaller
import java.io.File

/**
 * Carries out the view model's [MainEffect]s that need the activity: the installer and system
 * settings. The main screen shows the messages itself, as snackbars.
 */
class MainEffectHandler(private val activity: Activity) {
    fun handle(effect: MainEffect) {
        when (effect) {
            MainEffect.AskInstallPermission -> {
                Toast.makeText(activity, R.string.update_allow, Toast.LENGTH_LONG).show()
                ApkInstaller.openInstallPermission(activity)
            }
            is MainEffect.Install -> ApkInstaller.install(activity, File(effect.apkPath))
            MainEffect.OpenPromotionSettings -> openPromotionSettings()
            MainEffect.UpToDate,
            MainEffect.BadChannelLink,
            is MainEffect.UpdateFailed -> Unit
        }
    }

    /** Android 16+: the status bar chip can be switched off per app; this is where it is on. */
    private fun openPromotionSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return

        val settings = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)

        runCatching { activity.startActivity(settings) }
    }
}
