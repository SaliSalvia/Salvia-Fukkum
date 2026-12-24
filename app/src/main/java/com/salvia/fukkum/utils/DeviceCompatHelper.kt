package com.salvia.fukkum.utils

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class DeviceDiagnostic(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val osSkinLabel: String?,
    val isXiaomiFamily: Boolean,
    val isHyperOs: Boolean,
    val isAndroid15OrNewer: Boolean
) {
    val summaryLine: String
        get() = buildString {
            append("$manufacturer $model • Android $androidVersion (API $sdkInt)")
            if (!osSkinLabel.isNullOrBlank()) {
                append(" • $osSkinLabel")
            }
        }
}

object DeviceCompatHelper {

    fun diagnose(): DeviceDiagnostic {
        val mfg = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        val sdk = Build.VERSION.SDK_INT
        val release = Build.VERSION.RELEASE.orEmpty()

        val brandLower = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        val isXiaomi = brandLower.contains("xiaomi") ||
            brandLower.contains("redmi") ||
            brandLower.contains("poco")

        val hyperOsVer = readSystemProperty("ro.mi.os.version.name")
        val miuiVer = readSystemProperty("ro.miui.ui.version.name")
        val oneUiVer = readSystemProperty("ro.build.version.oneui")

        val skinLabel = when {
            !hyperOsVer.isNullOrBlank() -> "HyperOS $hyperOsVer"
            !miuiVer.isNullOrBlank() -> "MIUI $miuiVer"
            !oneUiVer.isNullOrBlank() -> "One UI"
            else -> null
        }

        val isHyperOs = !hyperOsVer.isNullOrBlank() || (isXiaomi && sdk >= 34)

        return DeviceDiagnostic(
            manufacturer = mfg,
            model = model,
            androidVersion = release,
            sdkInt = sdk,
            osSkinLabel = skinLabel,
            isXiaomiFamily = isXiaomi,
            isHyperOs = isHyperOs,
            isAndroid15OrNewer = sdk >= 35
        )
    }

    /**
     * Opens Xiaomi HyperOS / MIUI Autostart screen with safe fallbacks for all ROM versions.
     */
    fun openAutostartSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            },
            Intent("miui.intent.action.OP_AUTO_START").apply {
                addCategory(Intent.CATEGORY_DEFAULT)
            },
            Intent().apply {
                component = ComponentName(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                )
            },
            Intent().apply {
                component = ComponentName(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                )
            },
            appDetailsIntent(context)
        )
        return launchFirstAvailable(context, candidates)
    }

    /**
     * Opens Xiaomi HyperOS / MIUI "Other permissions" screen (floating & lock-screen notifications).
     */
    fun openPopupAndLockscreenPermissions(context: Context): Boolean {
        val candidates = listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity"
                )
                putExtra("extra_pkgname", context.packageName)
            },
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.AppPermissionsEditorActivity"
                )
                putExtra("extra_pkgname", context.packageName)
            },
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            },
            appDetailsIntent(context)
        )
        return launchFirstAvailable(context, candidates)
    }

    /**
     * Opens standard Android battery optimization list so users can set Unrestricted mode.
     */
    fun openBatterySettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            appDetailsIntent(context)
        )
        return launchFirstAvailable(context, candidates)
    }

    /**
     * Opens Default Apps settings with App Details fallback.
     */
    fun openDefaultAppsSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            appDetailsIntent(context)
        )
        return launchFirstAvailable(context, candidates)
    }

    fun appDetailsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }

    private fun launchFirstAvailable(context: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next fallback intent
            }
        }
        return false
    }

    private fun readSystemProperty(key: String): String? {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getMethod("get", String::class.java)
            (method.invoke(null, key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
