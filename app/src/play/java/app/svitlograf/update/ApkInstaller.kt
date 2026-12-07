package app.svitlograf.update

import android.content.Context
import java.io.File

/** Google Play updates the app itself; this build never installs APKs. */
object ApkInstaller : UpdateInstaller {
    override fun canInstall(ctx: Context): Boolean = false

    override fun openInstallPermission(ctx: Context) = Unit

    override fun install(ctx: Context, apk: File) = Unit
}
