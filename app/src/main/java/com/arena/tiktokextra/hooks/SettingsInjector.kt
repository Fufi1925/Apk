package com.arena.tiktokextra.hooks

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.arena.tiktokextra.MainHook
import com.arena.tiktokextra.ui.ExtraOptionsDialog
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference

/**
 * Injects an "Extra Optionen" row into TikTok's official settings screen.
 *
 * Strategy (multi-pronged, because TikTok's settings layout varies by version):
 *  1. Hook Activity.onResume: when a "Settings" activity is visible, scan the
 *     view hierarchy for the settings list and append our row.
 *  2. Hook ViewGroup.addView / addViewInLayout: when a view is being added into
 *     a container that looks like the settings list, append our row.
 *
 * The row is styled to blend in with TikTok's native settings rows.
 */
object SettingsInjector {

    private const val ROW_TAG = "tt_extra_options_row"
    private val MAIN = Handler(Looper.getMainLooper())
    @Volatile private var floatingRowRef: WeakReference<View>? = null

    // Activity class name fragments that identify the TikTok settings screen.
    private val SETTINGS_ACTIVITY_HINTS = listOf(
        "SettingNewVersion",
        "SettingsActivity",
        "SettingActivity",
        "NewSettings",
        "TikTokSetting",
        "SettingMain"
    )

    fun install(classLoader: ClassLoader) {
        hookActivityResume()
        hookViewGroupAdd()
        hookFragmentOnViewCreated(classLoader)
        MainHook.log("SettingsInjector installed")
    }

    private fun hookActivityResume() {
        try {
            XposedBridge.hookAllMethods(Activity::class.java, "onResume", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val act = param.thisObject as? Activity ?: return
                    if (!isSettingsActivity(act)) return
                    val ref = WeakReference(act)
                    // Run a few times with delays because the list may render asynchronously.
                    MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 300)
                    MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 900)
                    MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 1800)
                }
            })
        } catch (t: Throwable) {
            MainHook.log("SettingsInjector hookActivityResume failed: ${t.message}")
        }
    }

    private fun hookViewGroupAdd() {
        val cb = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val container = param.thisObject as? ViewGroup ?: return
                val added = param.args.getOrNull(0) as? View ?: return
                val act = activityOf(container) ?: return
                if (!isSettingsActivity(act)) return
                // When something is added to a likely settings container, schedule injection.
                if (looksLikeSettingsContainer(container)) {
                    val ref = WeakReference(act)
                    MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 400)
                } else {
                    // Also check if the added view itself is a container we care about.
                    if (added is ViewGroup && looksLikeSettingsContainer(added)) {
                        val ref = WeakReference(act)
                        MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 400)
                    }
                }
            }
        }
        try {
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "addView",
                View::class.java, Int::class.javaPrimitiveType, ViewGroup.LayoutParams::class.java, cb
            )
        } catch (_: Throwable) {}
        try {
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "addView",
                View::class.java, ViewGroup.LayoutParams::class.java, cb
            )
        } catch (_: Throwable) {}
        try {
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "addViewInLayout",
                View::class.java, Int::class.javaPrimitiveType, ViewGroup.LayoutParams::class.java, Boolean::class.javaPrimitiveType, cb
            )
        } catch (_: Throwable) {}
    }

    private fun hookFragmentOnViewCreated(classLoader: ClassLoader) {
        // AndroidX Fragment
        try {
            val fragClass = XposedHelpers.findClass("androidx.fragment.app.Fragment", classLoader)
            XposedBridge.hookAllMethods(fragClass, "onViewCreated", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val frag = param.thisObject ?: return
                    val name = frag.javaClass.name
                    if (!name.contains("Setting", ignoreCase = true)) return
                    val act = runCatching {
                        XposedHelpers.callMethod(frag, "getActivity") as? Activity
                    }.getOrNull() ?: return
                    val ref = WeakReference(act)
                    MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 400)
                    MAIN.postDelayed({ ref.get()?.let { tryInject(it) } }, 1200)
                }
            })
        } catch (_: Throwable) {
            // androidx fragment not present in this classloader - ignore
        }
    }

    private fun isSettingsActivity(act: Activity): Boolean {
        val name = act.javaClass.name
        for (hint in SETTINGS_ACTIVITY_HINTS) {
            if (name.contains(hint, ignoreCase = true)) return true
        }
        // Fallback: some versions name it differently but it's still "settings"
        if (name.contains("Setting", ignoreCase = true) && !name.contains("PushSetting", ignoreCase = true)) {
            // Be a bit more selective: avoid hooking random setting sub-screens that aren't the main one.
            // The main settings screen usually has "NewVersion" / "Main" / "Settings" in it.
            if (name.contains("Main", ignoreCase = true) ||
                name.contains("NewVersion", ignoreCase = true) ||
                name.endsWith("SettingsActivity") ||
                name.endsWith("SettingActivity")
            ) {
                return true
            }
        }
        return false
    }

    private fun tryInject(act: Activity) {
        try {
            val root = act.window?.decorView as? ViewGroup ?: return
            // If a proper (non-floating) row is already injected, nothing to do.
            if (hasRealRow(root)) return

            // Strategy A: find a RecyclerView that is the main settings list.
            val recycler = findSettingsRecyclerView(root)
            if (recycler != null) {
                removeFloatingIfPresent(root)
                injectIntoRecyclerParent(act, recycler)
                if (hasRealRow(root)) return
            }

            // Strategy B: find a vertical LinearLayout that looks like a settings list.
            val linear = findSettingsLinearLayout(root)
            if (linear != null) {
                removeFloatingIfPresent(root)
                injectIntoLinearLayout(act, linear)
                if (hasRealRow(root)) return
            }

            // Strategy C: find any scrollable container and append.
            val scroll = findScrollContainer(root)
            if (scroll != null) {
                removeFloatingIfPresent(root)
                injectIntoContainer(act, scroll)
                if (hasRealRow(root)) return
            }

            // Strategy D (fallback): add a floating row at the bottom of the screen.
            // This ensures the feature is reachable even on Compose-based settings layouts.
            val floating = floatingRowRef?.get()
            val floatingAlive = floating != null && floating.parent != null
            if (!floatingAlive) floatingRowRef = null
            if (!hasRealRow(root) && floatingRowRef?.get() == null) {
                injectFloatingRow(act, root)
            }
        } catch (t: Throwable) {
            MainHook.log("SettingsInjector.tryInject failed: ${t.message}")
        }
    }

    private fun findSettingsRecyclerView(root: ViewGroup): ViewGroup? {
        val candidates = mutableListOf<ViewGroup>()
        collectViews(root) { v ->
            if (v is ViewGroup && v.javaClass.name.contains("RecyclerView")) {
                candidates.add(v)
            }
        }
        // Prefer the largest/tallest RecyclerView (the main list).
        return candidates.maxByOrNull { it.height * 1000 + it.childCount }
    }

    private fun findSettingsLinearLayout(root: ViewGroup): LinearLayout? {
        val candidates = mutableListOf<LinearLayout>()
        collectViews(root) { v ->
            if (v is LinearLayout && v.orientation == LinearLayout.VERTICAL && v.childCount >= 4) {
                // Looks like a settings list if it has several clickable rows.
                candidates.add(v)
            }
        }
        return candidates.maxByOrNull { it.childCount }
    }

    private fun findScrollContainer(root: ViewGroup): ViewGroup? {
        var best: ViewGroup? = null
        collectViews(root) { v ->
            if (v is ViewGroup) {
                val name = v.javaClass.name
                if (name.contains("ScrollView") || name.contains("NestedScrollView")) {
                    if (best == null || v.childCount >= (best?.childCount ?: 0)) best = v
                }
            }
        }
        return best
    }

    private fun injectIntoRecyclerParent(act: Activity, recycler: ViewGroup) {
        val parent = recycler.parent as? ViewGroup ?: return

        // If the RecyclerView is inside a LinearLayout, append after it.
        if (parent is LinearLayout && parent.orientation == LinearLayout.VERTICAL) {
            val row = buildRow(act, recycler)
            parent.addView(row)
            MainHook.log("Injected Extra Optionen row into LinearLayout parent of RecyclerView")
            return
        }

        // If parent is a FrameLayout/RelativeLayout/etc, wrap approach: add row below RecyclerView.
        // We add it as a sibling with bottom gravity / below anchor.
        try {
            val row = buildRow(act, recycler)
            if (parent is android.widget.FrameLayout) {
                val lp = android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM
                }
                // Add some bottom margin so it sits above nav bars / gesture area.
                lp.bottomMargin = dp(act, 24)
                row.layoutParams = lp
                parent.addView(row)
                MainHook.log("Injected Extra Optionen row into FrameLayout parent (bottom)")
                return
            }

            // Generic fallback: just add at the end of parent.
            parent.addView(row)
            MainHook.log("Injected Extra Optionen row into generic parent of RecyclerView")
        } catch (t: Throwable) {
            MainHook.log("injectIntoRecyclerParent failed: ${t.message}")
        }
    }

    private fun injectIntoLinearLayout(act: Activity, container: LinearLayout) {
        val row = buildRow(act, container)
        container.addView(row)
        MainHook.log("Injected Extra Optionen row into LinearLayout (childCount=${container.childCount})")
    }

    private fun injectIntoContainer(act: Activity, container: ViewGroup) {
        // If scroll view has a single LinearLayout child, append there.
        if (container.childCount == 1 && container.getChildAt(0) is LinearLayout) {
            injectIntoLinearLayout(act, container.getChildAt(0) as LinearLayout)
            return
        }
        // Otherwise append directly.
        val row = buildRow(act, container)
        container.addView(row)
        MainHook.log("Injected Extra Optionen row into scroll container")
    }

    private fun hasRealRow(root: ViewGroup): Boolean {
        val v = root.findViewWithTag<View>(ROW_TAG) ?: return false
        val floating = floatingRowRef?.get()
        return v !== floating
    }

    private fun removeFloatingIfPresent(root: ViewGroup) {
        try {
            val floating = floatingRowRef?.get() ?: return
            val parent = floating.parent as? ViewGroup ?: return
            parent.removeView(floating)
            floatingRowRef = null
            MainHook.log("Removed floating fallback row (replacing with integrated row)")
        } catch (_: Throwable) {}
    }

    /**
     * Fallback: place a floating "Extra Optionen" button at the bottom of the screen.
     * Used when we can't find a suitable list container (e.g. Compose-based settings).
     */
    private fun injectFloatingRow(act: Activity, root: ViewGroup) {
        try {
            if (root.findViewWithTag<View>(ROW_TAG) != null) return

            val ctx = act as Context
            val isDark = isDarkTheme(ctx, root)

            val row = LinearLayout(ctx).apply {
                tag = ROW_TAG
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val hPad = dp(ctx, 20)
                val vPad = dp(ctx, 14)
                setPadding(hPad, vPad, hPad, vPad)
                isClickable = true
                isFocusable = true

                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(ctx, 14).toFloat()
                    setColor(if (isDark) Color.argb(235, 30, 30, 30) else Color.argb(245, 255, 255, 255))
                    setStroke(dp(ctx, 1), if (isDark) Color.argb(60, 255, 255, 255) else Color.argb(40, 0, 0, 0))
                }
                background = bg
                elevation = dp(ctx, 10).toFloat()
            }

            val label = TextView(ctx).apply {
                text = "⚙  Extra Optionen"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTextColor(if (isDark) Color.WHITE else Color.parseColor("#161823"))
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(label)

            val chevron = TextView(ctx).apply {
                text = "›"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTextColor(if (isDark) Color.parseColor("#AAAAAA") else Color.parseColor("#8A8B91"))
            }
            row.addView(chevron)

            row.setOnClickListener {
                try {
                    ExtraOptionsDialog.show(act)
                } catch (t: Throwable) {
                    MainHook.log("Failed to open ExtraOptionsDialog: ${t.message}")
                }
            }

            val lp = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM
                leftMargin = dp(ctx, 16)
                rightMargin = dp(ctx, 16)
                bottomMargin = dp(ctx, 28)
            }

            // Add to the decor/root as a FrameLayout overlay.
            if (root is android.widget.FrameLayout) {
                row.tag = ROW_TAG
                floatingRowRef = WeakReference(row)
                root.addView(row, lp)
            } else {
                // Wrap in a FrameLayout overlay on top.
                val overlay = android.widget.FrameLayout(ctx).apply {
                    tag = ROW_TAG
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isClickable = false
                    isFocusable = false
                }
                row.tag = null
                floatingRowRef = WeakReference(overlay)
                overlay.addView(row, lp)
                root.addView(overlay)
            }

            MainHook.log("Injected floating Extra Optionen row (fallback)")
        } catch (t: Throwable) {
            MainHook.log("injectFloatingRow failed: ${t.message}")
        }
    }

    private fun isDarkTheme(ctx: Context, root: ViewGroup): Boolean {
        return try {
            val nightMode = ctx.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK
            if (nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES) return true
            // Fallback: sample background
            val bg = root.background
            if (bg is android.graphics.drawable.ColorDrawable) {
                val c = bg.color
                val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c))
                return lum < 128
            }
            true
        } catch (_: Throwable) { true }
    }

    /**
     * Build a row that visually matches TikTok's settings rows.
     * We try to clone padding/text size/color from an existing sibling row.
     */
    private fun buildRow(act: Activity, referenceList: ViewGroup): View {
        val ctx = act as Context

        // Try to find a reference text view to copy style from.
        val refText = findReferenceTextView(referenceList)
        val refRow = refText?.parent as? View

        val textSizeSp = if (refText != null) pxToSp(ctx, refText.textSize) else 16f
        val textColor = refText?.currentTextColor ?: resolvePrimaryText(ctx)
        val secondaryColor = resolveSecondaryText(ctx)

        val horizontalPad = refRow?.paddingLeft?.takeIf { it > 0 } ?: dp(ctx, 16)
        val verticalPad = refRow?.paddingTop?.takeIf { it > 0 } ?: dp(ctx, 16)

        val row = LinearLayout(ctx).apply {
            tag = ROW_TAG
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(horizontalPad, verticalPad, horizontalPad, verticalPad)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            // Ripple / pressed feedback in a simple way.
            try {
                val attrs = intArrayOf(android.R.attr.selectableItemBackground)
                val ta = ctx.obtainStyledAttributes(attrs)
                val bg = ta.getDrawable(0)
                ta.recycle()
                if (bg != null) background = bg
            } catch (_: Throwable) {}
        }

        val label = TextView(ctx).apply {
            text = "Extra Optionen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            setTextColor(textColor)
            typeface = refText?.typeface ?: Typeface.DEFAULT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(label)

        // Right-side chevron / hint
        val chevron = TextView(ctx).apply {
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp + 4f)
            setTextColor(secondaryColor)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        row.addView(chevron)

        row.setOnClickListener {
            try {
                ExtraOptionsDialog.show(act)
            } catch (t: Throwable) {
                MainHook.log("Failed to open ExtraOptionsDialog: ${t.message}")
                XposedBridge.log(t)
            }
        }

        // Subtle top divider to separate from last native item.
        val wrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = ROW_TAG
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val divider = View(ctx).apply {
            val c = if (isDarkColor(textColor)) {
                Color.argb(30, 255, 255, 255)
            } else {
                Color.argb(30, 0, 0, 0)
            }
            setBackgroundColor(c)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(ctx, 1)
            ).apply {
                leftMargin = horizontalPad
                rightMargin = horizontalPad
            }
        }
        wrapper.addView(divider)
        // Move the ROW_TAG to the wrapper but keep click on the row.
        row.tag = null
        wrapper.tag = ROW_TAG
        wrapper.addView(row)

        return wrapper
    }

    private fun findReferenceTextView(root: ViewGroup): TextView? {
        // BFS to find a "normal" looking text view (a settings label).
        val queue: ArrayDeque<View> = ArrayDeque()
        for (i in 0 until root.childCount) queue.add(root.getChildAt(i))
        while (queue.isNotEmpty()) {
            val v = queue.removeFirst()
            if (v is TextView) {
                val txt = v.text?.toString()?.trim().orEmpty()
                if (txt.length in 3..40 && v.textSize > 0 && !txt.contains("\n")) {
                    // Skip our own text if somehow already present.
                    if (txt != "Extra Optionen") return v
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
        }
        return null
    }

    private fun looksLikeSettingsContainer(container: ViewGroup): Boolean {
        val name = container.javaClass.name
        if (name.contains("RecyclerView")) return true
        val idName = getIdName(container)
        if (idName != null) {
            val n = idName.lowercase()
            if (n.contains("setting") && (n.contains("list") || n.contains("recycler") || n.contains("content"))) {
                return true
            }
        }
        // A vertical LinearLayout with many children is a possible settings container.
        if (container is LinearLayout && container.orientation == LinearLayout.VERTICAL && container.childCount >= 5) {
            return true
        }
        return false
    }

    private fun collectViews(root: View, out: (View) -> Unit) {
        out(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val c = root.getChildAt(i) ?: continue
                collectViews(c, out)
            }
        }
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

    private fun activityOf(view: View): Activity? {
        var ctx = view.context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    private fun dp(ctx: Context, v: Int): Int {
        return Math.round(v * ctx.resources.displayMetrics.density)
    }

    private fun pxToSp(ctx: Context, px: Float): Float {
        return px / ctx.resources.displayMetrics.scaledDensity
    }

    private fun resolvePrimaryText(ctx: Context): Int {
        return try {
            val tv = TypedValue()
            val theme = ctx.theme
            if (theme.resolveAttribute(android.R.attr.textColorPrimary, tv, true)) {
                if (tv.resourceId != 0) ctx.resources.getColor(tv.resourceId, theme) else tv.data
            } else {
                Color.parseColor("#FF161823") // TikTok dark text default
            }
        } catch (_: Throwable) {
            Color.parseColor("#FF161823")
        }
    }

    private fun resolveSecondaryText(ctx: Context): Int {
        return try {
            val tv = TypedValue()
            val theme = ctx.theme
            if (theme.resolveAttribute(android.R.attr.textColorSecondary, tv, true)) {
                if (tv.resourceId != 0) ctx.resources.getColor(tv.resourceId, theme) else tv.data
            } else {
                Color.parseColor("#FF8A8B91")
            }
        } catch (_: Throwable) {
            Color.parseColor("#FF8A8B91")
        }
    }

    private fun isDarkColor(color: Int): Boolean {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color))
        return lum > 160 // light text => dark theme
    }
}
