package com.vpnclient.app.data.local

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

data class BypassAppItem(
    val packageName: String,
    val label: String,
    val isBypassed: Boolean
)

object SplitTunnelingHelper {

    val DEFAULT_IRANIAN_PACKAGES = setOf(
        "com.snapp.passenger",
        "ir.divar",
        "com.digikala",
        "ir.mci.ecareapp",
        "com.mtnirancell.myirancell",
        "com.asanpardakht.android",
        "ir.sep.android.mobile",
        "com.fardapay",
        "ir.tejaratbank.mobile",
        "com.samanpr.mobile",
        "ir.bmi.mobile",
        "com.mellat.mobile",
        "ir.bsi.mobile",
        "ir.bankpasargad.mobile",
        "ir.blu.app",
        "com.sibche.aspardproject.app",
        "ir.nasim",
        "ir.eitaa.messenger",
        "ir.rubika.app"
    )

    fun initDefaultBypassAppsIfNeeded(context: Context, prefs: PreferenceManager) {
        if (prefs.hasInitializedDefaultBypassApps) return
        val pm = context.packageManager
        val installedDefaults = DEFAULT_IRANIAN_PACKAGES.filter { pkg ->
            try {
                pm.getApplicationInfo(pkg, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }.toSet()
        prefs.disallowedApps = prefs.disallowedApps + installedDefaults
        prefs.hasInitializedDefaultBypassApps = true
    }

    fun getInstalledUserApps(
        context: Context,
        prefs: PreferenceManager,
        includeSystemApps: Boolean = false
    ): List<BypassAppItem> {
        initDefaultBypassAppsIfNeeded(context, prefs)
        val pm = context.packageManager
        val selectedApps = prefs.disallowedApps
        val ownPkg = context.packageName
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { app ->
                app.packageName != ownPkg &&
                (includeSystemApps || (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)
            }
            .map { app ->
                BypassAppItem(
                    packageName = app.packageName,
                    label = pm.getApplicationLabel(app).toString(),
                    isBypassed = selectedApps.contains(app.packageName)
                )
            }
            .sortedWith(compareByDescending<BypassAppItem> { it.isBypassed }.thenBy { it.label.lowercase() })
    }
}
