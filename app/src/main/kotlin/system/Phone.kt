package com.crazifiedstudios.focuslens.system

import android.annotation.SuppressLint
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.crazifiedstudios.focuslens.R
import com.crazifiedstudios.focuslens.data.UsageSource

enum class Protect { OFF, WARN, PIN }

/** What is switched on right now. Always read from Android, never remembered. */
data class Access(val usage: Boolean = true, val background: Boolean = true, val shorts: Boolean = false, val protect: Protect = Protect.OFF)

/** Shows a warning before FocusLens can be removed. It has no other device admin powers. */
class Admin : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence = context.getString(R.string.admin_warning)
}

/** Android's own settings pages, and what they currently say. */
class Phone(private val context: Context, private val source: UsageSource) {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, Admin::class.java)

    fun access() = Access(
        source.allowed(),
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
        shortsOn(),
        when {
            canRequirePin && dpm.isUninstallBlocked(admin, context.packageName) -> Protect.PIN
            dpm.isAdminActive(admin) -> Protect.WARN
            else -> Protect.OFF
        },
    )

    private fun shortsOn(): Boolean {
        if (!SHORTS) return false
        val want = ComponentName(context, ShortsService::class.java)
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == want }
    }

    /** True after a parent has made FocusLens the phone's manager from a computer. */
    val canRequirePin get() = dpm.isDeviceOwnerApp(context.packageName)

    /** True when done. False means a person has to do something first. */
    @Suppress("DEPRECATION")
    fun protect(to: Protect): Boolean {
        when (to) {
            Protect.PIN -> if (canRequirePin) dpm.setUninstallBlocked(admin, context.packageName, true) else return false
            Protect.WARN -> {
                if (canRequirePin) dpm.setUninstallBlocked(admin, context.packageName, false)
                return dpm.isAdminActive(admin)
            }
            Protect.OFF -> {
                if (canRequirePin) {
                    dpm.setUninstallBlocked(admin, context.packageName, false)
                    dpm.clearDeviceOwnerApp(context.packageName)
                }
                if (dpm.isAdminActive(admin)) dpm.removeActiveAdmin(admin)
            }
        }
        return true
    }

    private val self = Uri.fromParts("package", context.packageName, null)
    private val appInfo get() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self)

    fun usageIntents() = listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, self), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    // Not distributed on Google Play, whose policy limits this request. Phones that close background apps need it.
    @SuppressLint("BatteryLife")
    fun batteryIntents() = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        appInfo,
    )

    fun shortsIntents() = listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    fun appInfoIntents() = listOf(appInfo)
    fun installIntents() = listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, self), appInfo)
    fun adminIntents() = listOf(
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.admin_about)),
    )

    /** The brand's own autostart page where there is one, then App info, which every phone has. */
    fun autostartIntents(): List<Intent> = when (brand) {
        Brand.XIAOMI -> listOf("com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity")
        Brand.VIVO -> listOf(
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
        )
        else -> emptyList()
    }.map { (p, c) -> Intent().setClassName(p, c) } + appInfo

    enum class Brand(val steps: List<String>) {
        SAMSUNG(listOf("Tap Battery", "Choose Unrestricted")),
        XIAOMI(listOf("Turn on Autostart for FocusLens", "In App info, tap Battery saver", "Choose No restrictions")),
        VIVO(listOf("Turn on Autostart or Auto launch", "Tap Battery usage", "Allow background activity")),
        OTHER(listOf("Tap Battery, or App battery usage", "Choose Unrestricted")),
    }

    val brand: Brand = when (Build.MANUFACTURER.lowercase()) {
        "samsung" -> Brand.SAMSUNG
        "xiaomi", "redmi", "poco" -> Brand.XIAOMI
        "vivo", "iqoo", "oppo", "realme", "oneplus" -> Brand.VIVO
        else -> Brand.OTHER
    }
}
