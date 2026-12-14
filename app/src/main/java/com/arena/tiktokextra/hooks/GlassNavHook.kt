package com.arena.tiktokextra.hooks

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.arena.tiktokextra.MainHook
import com.arena.tiktokextra.Prefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference

/**
 * Applies a "glass" (frosted / translucent) look to TikTok's bottom navigation bar.
 *
 * Since we don't own TikTok's layout, we identify the bottom bar heuristically:
 *  - by known class-name fragments ("BottomTab", "MainTab", "TabBar")
 *  - by resource-id name fragments ("bottom", "main_tab")
 *  - by position/shape (full-width view near the bottom of the screen)
 *
 * The effect is a semi-transparent background with a subtle top highlight stroke.
 * Opacity and "strength" are configurable from Extra Optionen.
 */
object GlassNavHook {

    private val MAIN = Handler(Looper.getMainLooper())
    private val taggedViews = java.util.Collections.newSetFromMap(
        java.util.WeakHashMap<View, Boolean>()
    )
    // Store original backgrounds so we can restore when the feature is toggled off.
    private val originalBackgrounds = java.util.WeakHashMap<View, android.graphics.drawable.Drawable?>()

    // Common class name fragments used by TikTok for the bottom nav across versions.
    private val CLASS_HINTS = listOf(
        "BottomTab", "MainBottomTab", "MainTabBar", "BottomTabBar",
        "TabContainer", "bottomtab"
    )

    // Common resource-id name fragments.
    private val ID_HINTS = listOf(
        "bottom_tab", "main_tab", "bottom_bar", "tab_bar",
        "homepage_bottom", "main_bottom"
    )

    fun install(classLoader: ClassLoader) {
        hookViewGroupAdd()
        hookActivityResume()
        MainHook.log("GlassNavHook installed")
    }

    private fun hookViewGroupAdd() {
        val callback = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val child = param.args.getOrNull(0) as? View ?: return
                // Fast path: if feature is off and we've never tagged anything, skip.
                if (!Prefs.isGlassEnabled() && taggedViews.isEmpty()) return
                maybeApply(child)
                // Also check a bit later in case children are attached after.
                val ref = WeakReference(child)
                MAIN.postDelayed({ ref.get()?.let { scanAndApply(it) } }, 500)
            }
        }
        try {
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "addView",
                View::class.java, Int::class.javaPrimitiveType, ViewGroup.LayoutParams::class.java,
                callback
            )
        } catch (_: Throwable) {}
        try {
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "addView",
                View::class.java, ViewGroup.LayoutParams::class.java,
                callback
            )
        } catch (_: Throwable) {}
        try {
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "addView",
                View::class.java,
                callback
            )
        } catch (_: Throwable) {}
    }

    private fun hookActivityResume() {
        try {
            XposedBridge.hookAllMethods(Activity::class.java, "onResume", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val act = param.thisObject as? Activity ?: return
                    val ref = WeakReference(act)
                    MAIN.postDelayed({
                        val a = ref.get() ?: return@postDelayed
                        try {
                            if (!Prefs.isGlassEnabled() && taggedViews.isEmpty()) return@postDelayed
                            val decor = a.window?.decorView as? ViewGroup ?: return@postDelayed
                            scanAndApply(decor)
                        } catch (_: Throwable) {}
                    }, 800)
                }
            })
        } catch (t: Throwable) {
            MainHook.log("GlassNavHook.onResume hook failed: ${t.message}")
        }
    }

    private fun scanAndApply(root: View) {
        try {
            val enabled = Prefs.isGlassEnabled()
            if (isBottomNavCandidate(root)) {
                if (enabled) applyGlass(root) else restoreOriginal(root)
            }
            if (root is ViewGroup) {
                for (i in 0 until root.childCount) {
                    val child = root.getChildAt(i) ?: continue
                    scanAndApply(child)
                }
            }
        } catch (_: Throwable) {
            // ignore per-node errors
        }
    }

    private fun maybeApply(view: View) {
        val enabled = Prefs.isGlassEnabled()
        if (isBottomNavCandidate(view)) {
            if (enabled) applyGlass(view) else restoreOriginal(view)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                if (isBottomNavCandidate(child)) {
                    if (enabled) applyGlass(child) else restoreOriginal(child)
                }
            }
        }
    }

    private fun isBottomNavCandidate(view: View): Boolean {
        try {
            val cls = view.javaClass.name

            // 1) Class name match (strong signal)
            for (hint in CLASS_HINTS) {
                if (cls.contains(hint, ignoreCase = true)) {
                    // Avoid false positives like "BottomTabItem" (single tab) - prefer containers.
                    if (view is ViewGroup) return true
                    // Some implementations use a custom View (not ViewGroup) for the whole bar.
                    if (cls.endsWith("BottomTab") || cls.endsWith("BottomTabBar") || cls.endsWith("MainTabBar")) return true
                }
            }

            // 2) Resource ID name match
            val idName = getIdName(view)
            if (idName != null) {
                for (hint in ID_HINTS) {
                    if (idName.contains(hint, ignoreCase = true)) {
                        if (view is ViewGroup && view.childCount >= 3) return true
                    }
                }
            }

            // 3) Heuristic: full-width bar near bottom of a main activity
            // Only consider ViewGroups with 4-6 children that look like tab containers.
            if (view is ViewGroup && view.childCount in 4..6) {
                if (idName != null && (idName.contains("tab") || idName.contains("bottom"))) {
                    return true
                }
            }
        } catch (_: Throwable) {}
        return false
    }

    private fun getIdName(view: View): String? {
        return try {
            val id = view.id
            if (id == View.NO_ID) return null
            view.resources.getResourceEntryName(id)
        } catch (_: Throwable) {
            null
        }
    }

    private fun applyGlass(view: View) {
        try {
            if (!taggedViews.contains(view)) {
                originalBackgrounds[view] = view.background
            }
            val drawable = buildGlassDrawable(view)
            view.background = drawable
            // Make sure the bar itself doesn't clip children badly.
            view.clipToOutline = false
            if (view is ViewGroup) {
                view.clipChildren = false
                view.clipToPadding = false
            }
            // Small elevation looks nice for glass.
            view.elevation = dp(view, 8).toFloat()

            if (!taggedViews.contains(view)) {
                taggedViews.add(view)
                MainHook.log("Glass applied to ${view.javaClass.name} (id=${getIdName(view)})")
            }
        } catch (t: Throwable) {
            MainHook.log("GlassNavHook.applyGlass failed: ${t.message}")
        }
    }

    private fun restoreOriginal(view: View) {
        try {
            if (!taggedViews.contains(view)) return
            val original = originalBackgrounds[view]
            view.background = original
            taggedViews.remove(view)
            originalBackgrounds.remove(view)
            MainHook.log("Glass removed from ${view.javaClass.name}")
        } catch (_: Throwable) {}
    }

    /**
     * Build a glassmorphism-style drawable.
     *
     * @param view Used to detect light/dark context heuristically.
     */
    private fun buildGlassDrawable(view: View): LayerDrawable {
        val opacity = Prefs.glassOpacity() // 0..100
        // Map opacity: 0 = almost transparent, 100 = almost solid.
        val alpha = ((opacity / 100f) * 255).toInt().coerceIn(20, 245)

        val isDark = isDarkContext(view)

        val baseColor = if (isDark) {
            Color.argb(alpha, 18, 18, 18)       // dark glass
        } else {
            Color.argb(alpha, 255, 255, 255)    // light glass
        }

        // Subtle top highlight line to sell the "glass" look.
        val strokeAlpha = if (isDark) 60 else 90
        val strokeColor = if (isDark) {
            Color.argb(strokeAlpha, 255, 255, 255)
        } else {
            Color.argb(strokeAlpha, 0, 0, 0)
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(baseColor)
            // Slight gradient for depth (top slightly brighter).
            if (isDark) {
                colors = intArrayOf(
                    Color.argb((alpha * 0.95f).toInt().coerceIn(0, 255), 45, 45, 45),
                    baseColor
                )
            } else {
                colors = intArrayOf(
                    Color.argb((alpha * 0.95f).toInt().coerceIn(0, 255), 255, 255, 255),
                    baseColor
                )
            }
            orientation = GradientDrawable.Orientation.TOP_BOTTOM
        }

        // Top border (1dp) as a separate layer.
        val topBorder = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.TRANSPARENT)
            setStroke(dp(view, 1).coerceAtLeast(1), strokeColor)
        }

        val layers = LayerDrawable(arrayOf(bg, topBorder))
        // Inset the border so only the top line is visible.
        val strokeW = dp(view, 1).coerceAtLeast(1)
        layers.setLayerInset(1, 0, 0, 0, -strokeW) // hide left/right/bottom stroke
        return layers
    }

    private fun isDarkContext(view: View): Boolean {
        return try {
            // Heuristic 1: check background luminance of the view or its parents.
            var v: View? = view
            for (i in 0..5) {
                val bg = v?.background
                if (bg is android.graphics.drawable.ColorDrawable) {
                    val c = bg.color
                    val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c))
                    return lum < 128
                }
                val parent = v?.parent
                v = if (parent is View) parent else null
            }
            // Heuristic 2: system night mode.
            val nightMode = view.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK
            nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES
        } catch (_: Throwable) {
            true // TikTok is often dark; default to dark glass.
        }
    }

    private fun dp(view: View, v: Int): Int {
        return try {
            Math.round(v * view.resources.displayMetrics.density)
        } catch (_: Throwable) {
            v
        }
    }
}
