package com.focuslauncher.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class LaunchableAppsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile
    private var cachedApps: List<LaunchableApp>? = null
    private val mutex = Mutex()

    init {
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    invalidateCache()
                }
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {
            // Receiver registration fallback
        }
    }

    suspend fun loadApps(forceRefresh: Boolean = false): List<LaunchableApp> {
        if (!forceRefresh) {
            cachedApps?.let { return it }
        }
        return mutex.withLock {
            if (!forceRefresh) {
                cachedApps?.let { return it }
            }
            withContext(Dispatchers.IO) {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val packageManager = context.packageManager
                val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.queryIntentActivities(intent, 0)
                }

                val distinctActivities = activities.distinctBy { it.activityInfo.packageName }

                val apps = distinctActivities.map { resolveInfo ->
                    async(Dispatchers.IO) {
                        try {
                            LaunchableApp(
                                label = resolveInfo.loadLabel(packageManager).toString(),
                                packageName = resolveInfo.activityInfo.packageName,
                                icon = resolveInfo.loadIcon(packageManager).toBitmap()
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull().sortedBy { it.label.lowercase() }

                cachedApps = apps
                apps
            }
        }
    }

    fun loadApp(packageName: String): LaunchableApp? {
        cachedApps?.firstOrNull { it.packageName == packageName }?.let { return it }
        val packageManager = context.packageManager
        return try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            val resolveInfo = intent?.let {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.resolveActivity(it, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.resolveActivity(it, 0)
                }
            }

            if (resolveInfo != null) {
                LaunchableApp(
                    label = resolveInfo.loadLabel(packageManager).toString(),
                    packageName = packageName,
                    icon = resolveInfo.loadIcon(packageManager).toBitmap()
                )
            } else {
                val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getApplicationInfo(packageName, 0)
                }
                LaunchableApp(
                    label = packageManager.getApplicationLabel(appInfo).toString(),
                    packageName = packageName,
                    icon = packageManager.getApplicationIcon(appInfo).toBitmap()
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun loadAppsForPackages(packageNames: List<String>): List<LaunchableApp> {
        val currentCache = cachedApps?.associateBy { it.packageName }.orEmpty()
        return packageNames.mapNotNull { pkg ->
            currentCache[pkg] ?: loadApp(pkg)
        }
    }

    fun invalidateCache() {
        cachedApps = null
    }
}
