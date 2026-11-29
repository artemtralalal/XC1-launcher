package com.xc1.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

class AppRepository(private val context: Context) {
    fun loadApps(): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved.mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName ?: return@mapNotNull null
            val label = ri.loadLabel(pm)?.toString() ?: pkg
            val icon = ri.loadIcon(pm) ?: pm.defaultActivityIcon
            val appInfo = try { pm.getApplicationInfo(pkg, 0) } catch (_: Exception) { null }
            val isGame = appInfo?.category == ApplicationInfo.CATEGORY_GAME
            AppEntry(label, pkg, icon, isGame)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
}
