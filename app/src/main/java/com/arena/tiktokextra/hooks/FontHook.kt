package com.arena.tiktokextra.hooks

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.widget.TextView
import com.arena.tiktokextra.MainHook
import com.arena.tiktokextra.Prefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Applies a user-selected custom font across TikTok.
 *
 * Strategy:
 *  - Cache the custom Typeface loaded from the imported font file.
 *  - Hook TextView.setTypeface(...) so any text view uses the custom font.
 *  - Hook Typeface.create(...) / Typeface$Builder.build() so newly created
 *    typefaces resolve to the custom one as well (covers Compose/Paint paths).
 *
 * Notes:
 *  - If the font file is missing/invalid, the hook quietly does nothing.
 *  - Some icon-font glyphs may be replaced too; the user can toggle the
 *    feature off in Extra Optionen if something looks off.
 */
object FontHook {

    @Volatile private var cachedTypeface: Typeface? = null
    @Volatile private var cachedPath: String? = null
    @Volatile private var cachedMtime: Long = -1L

    // Cache derived styles so we don't allocate endlessly.
    private val styleCache = ConcurrentHashMap<Int, Typeface>()

    fun install(classLoader: ClassLoader) {
        hookTextView()
        hookTypefaceCreate()
        hookTypefaceBuilder()
        hookPaint()
        MainHook.log("FontHook installed")
    }

    /**
     * Returns the custom typeface if the feature is enabled and the font file is valid.
     */
    private fun getCustomTypeface(): Typeface? {
        if (!Prefs.isFontEnabled()) return null
        val path = Prefs.fontPath()
        if (path.isBlank()) return null

        val file = File(path)
        if (!file.exists() || !file.canRead() || file.length() <= 0) return null

        val mtime = file.lastModified()
        val current = cachedTypeface
        if (current != null && cachedPath == path && cachedMtime == mtime) {
            return current
        }

        return try {
            val tf = Typeface.createFromFile(file)
            cachedTypeface = tf
            cachedPath = path
            cachedMtime = mtime
            styleCache.clear()
            MainHook.log("Font loaded: $path")
            tf
        } catch (t: Throwable) {
            MainHook.log("Font load failed ($path): ${t.message}")
            cachedTypeface = null
            cachedPath = path
            cachedMtime = mtime
            null
        }
    }

    private fun getStyled(base: Typeface, style: Int): Typeface {
        val s = style and 3
        return styleCache.getOrPut(s) {
            try {
                Typeface.create(base, s)
            } catch (_: Throwable) {
                base
            }
        }
    }

    private fun isLikelyIconTextView(tv: TextView): Boolean {
        return try {
            val clsName = tv.javaClass.name
            // Tux icon views / icon fonts - don't replace.
            if (clsName.contains("TuxIcon", ignoreCase = true)) return true
            if (clsName.contains("IconView", ignoreCase = true)) return true
            // Heuristic: very short single-char private-use glyphs are usually icons.
            val text = tv.text?.toString() ?: return false
            if (text.length in 1..2) {
                val c = text[0].code
                if (c in 0xE000..0xF8FF || c in 0xF0000..0xFFFFD) return true
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun hookTextView() {
        // setTypeface(Typeface)
        try {
            XposedHelpers.findAndHookMethod(
                TextView::class.java,
                "setTypeface",
                Typeface::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val custom = getCustomTypeface() ?: return
                        val tv = param.thisObject as? TextView ?: return
                        if (isLikelyIconTextView(tv)) return
                        val incoming = param.args[0] as? Typeface
                        val style = incoming?.style ?: tv.typeface?.style ?: Typeface.NORMAL
                        param.args[0] = getStyled(custom, style)
                    }
                }
            )
        } catch (t: Throwable) {
            MainHook.log("Hook TextView.setTypeface(Typeface) failed: ${t.message}")
        }

        // setTypeface(Typeface, int)
        try {
            XposedHelpers.findAndHookMethod(
                TextView::class.java,
                "setTypeface",
                Typeface::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val custom = getCustomTypeface() ?: return
                        val tv = param.thisObject as? TextView ?: return
                        if (isLikelyIconTextView(tv)) return
                        val style = (param.args[1] as? Int) ?: Typeface.NORMAL
                        param.args[0] = getStyled(custom, style)
                        param.args[1] = style
                    }
                }
            )
        } catch (t: Throwable) {
            MainHook.log("Hook TextView.setTypeface(Typeface,int) failed: ${t.message}")
        }
    }

    private fun hookTypefaceCreate() {
        // Typeface.create(Typeface, int)
        try {
            XposedHelpers.findAndHookMethod(
                Typeface::class.java,
                "create",
                Typeface::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val custom = getCustomTypeface() ?: return
                        val result = param.result as? Typeface ?: return
                        if (isOurTypeface(result, custom)) return
                        val style = (param.args[1] as? Int) ?: result.style
                        param.result = getStyled(custom, style)
                    }
                }
            )
        } catch (t: Throwable) {
            MainHook.log("Hook Typeface.create(Typeface,int) failed: ${t.message}")
        }

        // Typeface.create(String, int)  (family name)
        try {
            XposedHelpers.findAndHookMethod(
                Typeface::class.java,
                "create",
                String::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val custom = getCustomTypeface() ?: return
                        val style = (param.args[1] as? Int) ?: Typeface.NORMAL
                        param.result = getStyled(custom, style)
                    }
                }
            )
        } catch (t: Throwable) {
            MainHook.log("Hook Typeface.create(String,int) failed: ${t.message}")
        }

        // Typeface.create(Typeface, int, boolean) - API 28+
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                XposedHelpers.findAndHookMethod(
                    Typeface::class.java,
                    "create",
                    Typeface::class.java,
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val custom = getCustomTypeface() ?: return
                            val result = param.result as? Typeface ?: return
                            if (isOurTypeface(result, custom)) return
                            val style = (param.args[1] as? Int) ?: result.style
                            param.result = getStyled(custom, style)
                        }
                    }
                )
            } catch (t: Throwable) {
                MainHook.log("Hook Typeface.create(Typeface,int,bool) failed: ${t.message}")
            }
        }
    }

    private fun hookTypefaceBuilder() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val builderClass = Typeface.Builder::class.java
            XposedBridge.hookAllMethods(builderClass, "build", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val custom = getCustomTypeface() ?: return
                    val result = param.result as? Typeface ?: return
                    if (isOurTypeface(result, custom)) return
                    // Preserve weight/style best-effort.
                    val style = try { result.style } catch (_: Throwable) { Typeface.NORMAL }
                    param.result = getStyled(custom, style)
                }
            })
        } catch (t: Throwable) {
            MainHook.log("Hook Typeface.Builder.build failed: ${t.message}")
        }
    }

    private fun hookPaint() {
        // Paint.setTypeface is a good catch-all for custom drawing.
        try {
            XposedHelpers.findAndHookMethod(
                Paint::class.java,
                "setTypeface",
                Typeface::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val custom = getCustomTypeface() ?: return
                        val incoming = param.args[0] as? Typeface
                        val style = incoming?.style ?: Typeface.NORMAL
                        // Only override if not already ours (avoid churn).
                        if (incoming != null && isOurTypeface(incoming, custom)) return
                        param.args[0] = getStyled(custom, style)
                    }
                }
            )
        } catch (t: Throwable) {
            MainHook.log("Hook Paint.setTypeface failed: ${t.message}")
        }
    }

    private fun isOurTypeface(tf: Typeface?, custom: Typeface): Boolean {
        if (tf === custom) return true
        if (tf == null) return false
        // Also match derived styles we created.
        return styleCache.values.any { it === tf }
    }
}
