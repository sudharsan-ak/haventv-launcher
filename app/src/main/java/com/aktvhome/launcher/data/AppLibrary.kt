package com.aktvhome.launcher.data

import android.content.Context

data class AppUsageEntry(val lastUsed: Long = 0L, val count: Long = 0L)

/** Local foreground visits, not task snapshots or time spent watching. */
object AppUsage {
    private const val PREFS = "app_library_usage"
    private var lastForeground: String? = null

    @Synchronized
    fun onForeground(context: Context, pkg: String) {
        if (pkg == lastForeground) return
        lastForeground = pkg
        if (pkg == context.packageName) return
        val pm = context.packageManager
        val launchable = runCatching {
            pm.getLeanbackLaunchIntentForPackage(pkg) != null ||
                pm.getLaunchIntentForPackage(pkg) != null
        }.getOrDefault(false)
        if (!launchable) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putLong("last:$pkg", System.currentTimeMillis())
            .putLong("count:$pkg", prefs.getLong("count:$pkg", 0L) + 1L).apply()
    }

    fun snapshot(context: Context): Map<String, AppUsageEntry> {
        val values = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
        return values.keys.filter { it.startsWith("last:") }.associate { key ->
            val pkg = key.removePrefix("last:")
            pkg to AppUsageEntry(values[key] as? Long ?: 0L, values["count:$pkg"] as? Long ?: 0L)
        }
    }
}

object AppLibrary {
    fun sorted(apps: Collection<AppEntry>, sort: AppsSort, usage: Map<String, AppUsageEntry>): List<AppEntry> {
        val alphabetical = compareBy<AppEntry> { it.label.lowercase() }.thenBy { it.pkg }
        val comparator = when (sort) {
            AppsSort.AZ -> alphabetical
            AppsSort.ZA -> compareByDescending<AppEntry> { it.label.lowercase() }.thenBy { it.pkg }
            AppsSort.RECENT -> compareByDescending<AppEntry> { usage[it.pkg]?.lastUsed ?: 0L }.then(alphabetical)
            AppsSort.MOST_USED -> compareByDescending<AppEntry> { usage[it.pkg]?.count ?: 0L }
                .thenByDescending { usage[it.pkg]?.lastUsed ?: 0L }.then(alphabetical)
        }
        return apps.sortedWith(comparator)
    }
}
