package com.lumenchord.pianoweave.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.res.Configuration
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.AppLanguage
import java.io.File

/** The app's data of a test: settings and files of its own, so the user's are neither read nor changed. */
class TestData(app: Context) : ContextWrapper(app) {
    private val dir = File(app.cacheDir, NAME)
    private val names = HashSet<String>()

    override fun getApplicationContext(): Context = this

    // Up to Android 13 a Context hands these to its application context, which is this one: without end
    override fun registerComponentCallbacks(callback: android.content.ComponentCallbacks?) = baseContext.applicationContext.registerComponentCallbacks(callback)

    override fun unregisterComponentCallbacks(callback: android.content.ComponentCallbacks?) = baseContext.applicationContext.unregisterComponentCallbacks(callback)
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        names += name
        return baseContext.getSharedPreferences("$NAME.$name", mode)
    }

    private fun folder(name: String) = File(dir, name).apply { mkdirs() }
    override fun getFilesDir(): File = folder("files")
    override fun getNoBackupFilesDir(): File = folder("no_backup")
    override fun getCacheDir(): File = folder("cache")
    override fun getExternalFilesDir(type: String?): File = folder("external/${type.orEmpty()}")
    override fun getExternalCacheDir(): File = folder("external_cache")

    fun delete() {
        dir.deleteRecursively()
        for (name in names) baseContext.deleteSharedPreferences("$NAME.$name")
    }

    private companion object { const val NAME = "layout_test" }
}

/**
 * [activity]'s screen as a phone [WIDTH_DP] dp wide (lying: as high), with the app's language, [fontScale] and [data].
 * Views made with it, and the dialogs they open, are laid out by it; the phone's own settings stay as they are.
 */
class SmallPhone(activity: Activity, fontScale: Float, private val data: TestData) : ContextThemeWrapper(activity, activity.theme) {
    init {
        val screen = activity.windowManager.currentWindowMetrics.bounds
        val dpi = minOf(screen.width(), screen.height()) * DisplayMetrics.DENSITY_DEFAULT / WIDTH_DP
        applyOverrideConfiguration(AppLanguage.override().apply {
            densityDpi = dpi
            this.fontScale = fontScale
            screenWidthDp = screen.width() * DisplayMetrics.DENSITY_DEFAULT / dpi
            screenHeightDp = screen.height() * DisplayMetrics.DENSITY_DEFAULT / dpi
            smallestScreenWidthDp = WIDTH_DP
            orientation = if (screen.width() > screen.height()) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
        })
    }

    override fun getApplicationContext(): Context = data
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = data.getSharedPreferences(name, mode)
    override fun getFilesDir(): File = data.filesDir
    override fun getNoBackupFilesDir(): File = data.noBackupFilesDir
    override fun getCacheDir(): File = data.cacheDir
    override fun getExternalFilesDir(type: String?): File = data.getExternalFilesDir(type)
    override fun getExternalCacheDir(): File = data.externalCacheDir

    companion object { val WIDTH_DP = InstrumentationRegistry.getArguments().getString("width")?.toInt() ?: 320 }
}
