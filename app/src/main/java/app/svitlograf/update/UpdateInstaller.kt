package app.svitlograf.update

import android.content.Context
import java.io.File

/**
 * What the app needs from the APK installer. Each flavor provides an `ApkInstaller` object that
 * implements it: the GitHub build hands APKs to the system installer, the Play build never
 * installs anything.
 */
interface UpdateInstaller {
    /** False until the user allows installs from this app (Android asks once). */
    fun canInstall(ctx: Context): Boolean

    fun openInstallPermission(ctx: Context)

    fun install(ctx: Context, apk: File)
}
