package app.liftmatrix.android.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** The installed build's `versionName` and `versionCode`. */
internal data class AppVersion(val name: String, val code: Long)

/** Reads the installed version from the package manager, so BuildConfig isn't needed. */
internal fun appVersion(context: Context): AppVersion {
    val manager = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        manager.getPackageInfo(context.packageName, 0)
    }
    return AppVersion(info.versionName.orEmpty(), info.longVersionCode)
}
