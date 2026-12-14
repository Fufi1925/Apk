package com.arena.tiktokextra

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/**
 * Shared preferences for the module.
 *
 * Stored inside the host app's private data dir so both LSPosed and LSPatch
 * can read/write without special permission tricks.
 */
object Prefs {

    private const val PREFS_NAME = "tt_extra_prefs"

    const val KEY_FONT_ENABLED = "font_enabled"
    const val KEY_FONT_PATH = "font_path"              // absolute path to the imported font file
    const val KEY_FONT_NAME = "font_name"              // display name
    const val KEY_GLASS_ENABLED = "glass_nav_enabled"
    const val KEY_GLASS_BLUR = "glass_blur_radius"     // 0-50
    const val KEY_GLASS_OPACITY = "glass_opacity"      // 0-100 (alpha of the glass overlay)

    @Volatile
    var appContext: Context? = null
        private set

    private var prefs: SharedPreferences? = null

    fun init(ctx: Context) {
        appContext = ctx.applicationContext ?: ctx
        prefs = try {
            appContext!!.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (t: Throwable) {
            MainHook.log("Prefs.init failed: ${t.message}")
            null
        }
    }

    private fun sp(): SharedPreferences? {
        if (prefs == null) {
            val ctx = appContext ?: return null
            prefs = try {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            } catch (_: Throwable) {
                null
            }
        }
        return prefs
    }

    fun isFontEnabled(): Boolean = sp()?.getBoolean(KEY_FONT_ENABLED, false) ?: false
    fun fontPath(): String = sp()?.getString(KEY_FONT_PATH, "") ?: ""
    fun fontName(): String = sp()?.getString(KEY_FONT_NAME, "") ?: ""

    fun isGlassEnabled(): Boolean = sp()?.getBoolean(KEY_GLASS_ENABLED, false) ?: false
    fun glassBlur(): Int = (sp()?.getInt(KEY_GLASS_BLUR, 25) ?: 25).coerceIn(0, 50)
    fun glassOpacity(): Int = (sp()?.getInt(KEY_GLASS_OPACITY, 40) ?: 40).coerceIn(0, 100)

    fun setFontEnabled(v: Boolean) = put { putBoolean(KEY_FONT_ENABLED, v) }
    fun setFont(path: String, name: String) = put {
        putString(KEY_FONT_PATH, path)
        putString(KEY_FONT_NAME, name)
        putBoolean(KEY_FONT_ENABLED, path.isNotBlank())
    }
    fun clearFont() = put {
        putString(KEY_FONT_PATH, "")
        putString(KEY_FONT_NAME, "")
        putBoolean(KEY_FONT_ENABLED, false)
    }

    fun setGlassEnabled(v: Boolean) = put { putBoolean(KEY_GLASS_ENABLED, v) }
    fun setGlassBlur(v: Int) = put { putInt(KEY_GLASS_BLUR, v.coerceIn(0, 50)) }
    fun setGlassOpacity(v: Int) = put { putInt(KEY_GLASS_OPACITY, v.coerceIn(0, 100)) }

    private inline fun put(block: SharedPreferences.Editor.() -> Unit) {
        try {
            sp()?.edit()?.apply {
                block()
                apply()
            }
        } catch (t: Throwable) {
            MainHook.log("Prefs.put failed: ${t.message}")
        }
    }

    /**
     * Where we store the imported font copy. Using the host app's private files dir
     * guarantees readability without storage permissions.
     */
    fun importedFontFile(ctx: Context): File {
        val dir = File(ctx.filesDir, "tt_extra")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "custom_font.ttf")
    }

    /**
     * Resolve the active font file. Returns null if none configured / missing.
     */
    fun resolveFontFile(): File? {
        val path = fontPath()
        if (path.isBlank()) return null
        val f = File(path)
        return if (f.exists() && f.canRead()) f else null
    }
}
