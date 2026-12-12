package com.crazifiedstudios.focuslens.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.crazifiedstudios.focuslens.domain.YOUTUBE

enum class Category(val label: String) {
    GAME("Game"), EDUCATION("Education"), VIDEO("Video"), SOCIAL("Social"), BROWSER("Browser"), MUSIC("Music"),
    PHOTOS("Photos"), NEWS("News"), MAPS("Maps"), WORK("Productivity"), OTHER("Not sure");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/** Names, icons and categories, always read from the phone. Nothing is bundled or downloaded. */
class Apps(private val context: Context) {
    private val pm = context.packageManager

    private fun <T> find(block: () -> T): T? = try { block() } catch (_: PackageManager.NameNotFoundException) { null }

    fun label(pkg: String): String? = find { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
    fun icon(pkg: String): Drawable? = find { pm.getApplicationIcon(pkg) }
    fun installedAt(pkg: String): Long? = find { pm.getPackageInfo(pkg, 0).firstInstallTime }

    /** What Android or a short list of well-known apps says. Anything else stays "Not sure", never "Game". */
    @Suppress("DEPRECATION")
    fun category(pkg: String): Category {
        known[pkg]?.let { return it }
        val i = find { pm.getApplicationInfo(pkg, 0) } ?: return Category.OTHER
        if (i.flags and ApplicationInfo.FLAG_IS_GAME != 0) return Category.GAME
        return when (i.category) {
            ApplicationInfo.CATEGORY_GAME -> Category.GAME
            ApplicationInfo.CATEGORY_VIDEO -> Category.VIDEO
            ApplicationInfo.CATEGORY_AUDIO -> Category.MUSIC
            ApplicationInfo.CATEGORY_IMAGE -> Category.PHOTOS
            ApplicationInfo.CATEGORY_SOCIAL -> Category.SOCIAL
            ApplicationInfo.CATEGORY_NEWS -> Category.NEWS
            ApplicationInfo.CATEGORY_MAPS -> Category.MAPS
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> Category.WORK
            else -> Category.OTHER
        }
    }

    /** Home screens, system surfaces and FocusLens itself are not app use. */
    @Suppress("DEPRECATION")
    fun ignored(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(home, PackageManager.ResolveInfoFlags.of(0))
        else pm.queryIntentActivities(home, 0)
        // The Settings app registers a fallback home screen, but using Settings is app use.
        return launchers.mapTo(HashSet()) { it.activityInfo.packageName } - "com.android.settings" +
            setOf("com.android.systemui", "android", context.packageName)
    }

    private companion object {
        val known = mapOf(
            YOUTUBE to Category.VIDEO,
            "com.google.android.apps.youtube.kids" to Category.VIDEO,
            "com.android.chrome" to Category.BROWSER,
            "org.mozilla.firefox" to Category.BROWSER,
            "com.sec.android.app.sbrowser" to Category.BROWSER,
            "com.google.android.apps.classroom" to Category.EDUCATION,
            "org.khanacademy.android" to Category.EDUCATION,
            "com.byjus.thelearningapp" to Category.EDUCATION,
            "com.duolingo" to Category.EDUCATION,
        )
    }
}
