package com.arena.tiktokextra.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Environment
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.arena.tiktokextra.MainHook
import com.arena.tiktokextra.Prefs
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers

/**
 * The "Extra Optionen" screen shown inside TikTok.
 *
 * Built programmatically (no XML inflation) because module resources are not
 * available in the host app context.
 *
 * Features:
 *  - Schriftart: pick/import a custom font (.ttf / .otf)
 *  - Glas Design: toggle frosted-glass look for the bottom navbar
 */
object ExtraOptionsDialog {

    fun show(activity: Activity) {
        val ctx = activity as Context
        val dark = isDark(ctx)

        val bgColor = if (dark) Color.parseColor("#121212") else Color.WHITE
        val surfaceColor = if (dark) Color.parseColor("#1E1E1E") else Color.parseColor("#F7F7F7")
        val textColor = if (dark) Color.WHITE else Color.parseColor("#161823")
        val secondary = if (dark) Color.parseColor("#A8A8A8") else Color.parseColor("#86878B")
        val dividerColor = if (dark) Color.parseColor("#2A2A2A") else Color.parseColor("#E8E8E8")
        val accent = Color.parseColor("#FE2C55")

        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int): Int = Math.round(v * density)

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            val pad = dp(20)
            setPadding(pad, dp(16), pad, dp(8))
        }

        // Header
        val title = TextView(ctx).apply {
            text = "Extra Optionen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(textColor)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) }
        }
        root.addView(title)

        val subtitle = TextView(ctx).apply {
            text = "Passe TikTok nach deinem Geschmack an."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(secondary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(18) }
        }
        root.addView(subtitle)

        // Card container
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surfaceColor, dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // ========== FONT ROW ==========
        val fontStatus = TextView(ctx).apply {
            text = currentFontLabel()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(secondary)
        }

        // We'll wire the switch after it's created.
        lateinit var fontSwitchRef: Switch
        var suppressFontToggle = false

        val fontRow = makeRow(
            ctx = ctx,
            title = "Schriftart",
            subtitleView = fontStatus,
            textColor = textColor,
            secondary = secondary,
            bgColor = Color.TRANSPARENT,
            chevron = true
        ) {
            showFontPicker(activity, dark, bgColor, surfaceColor, textColor, secondary, dividerColor, accent) {
                fontStatus.text = currentFontLabel()
                // Auto-enable: importFont() already set enabled=true in prefs.
                if (::fontSwitchRef.isInitialized && !fontSwitchRef.isChecked && Prefs.isFontEnabled()) {
                    suppressFontToggle = true
                    fontSwitchRef.isChecked = true
                    suppressFontToggle = false
                }
            }
        }
        card.addView(fontRow)

        card.addView(divider(ctx, dividerColor, dp(16)))

        // Font enable/disable toggle
        val (fontSwitchRow, fontSwitch) = makeSwitchRow(
            ctx = ctx,
            title = "Schriftart aktivieren",
            subtitle = "Wendet die ausgewählte Schriftart in TikTok an.",
            textColor = textColor,
            secondary = secondary,
            checked = Prefs.isFontEnabled(),
            accent = accent
        ) { checked, sw ->
            if (suppressFontToggle) return@makeSwitchRow
            if (checked && Prefs.resolveFontFile() == null) {
                Toast.makeText(ctx, "Bitte zuerst eine Schriftart auswählen.", Toast.LENGTH_SHORT).show()
                suppressFontToggle = true
                sw.isChecked = false
                suppressFontToggle = false
                Prefs.setFontEnabled(false)
            } else {
                Prefs.setFontEnabled(checked)
                toastRestart(ctx)
            }
        }
        fontSwitchRef = fontSwitch
        card.addView(fontSwitchRow)

        // Reset font button
        val resetFontRow = makeActionRow(ctx, "Schriftart zurücksetzen", accent) {
            Prefs.clearFont()
            fontStatus.text = currentFontLabel()
            if (::fontSwitchRef.isInitialized && fontSwitchRef.isChecked) {
                suppressFontToggle = true
                fontSwitchRef.isChecked = false
                suppressFontToggle = false
            }
            Toast.makeText(ctx, "Schriftart zurückgesetzt. TikTok neu starten.", Toast.LENGTH_SHORT).show()
        }
        card.addView(divider(ctx, dividerColor, dp(16)))
        card.addView(resetFontRow)

        root.addView(card)

        // Spacer
        root.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14))
        })

        // ========== GLASS CARD ==========
        val glassCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surfaceColor, dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val (glassSwitchRow, _) = makeSwitchRow(
            ctx = ctx,
            title = "Glas Design",
            subtitle = "Macht die untere Navbar transparent im Glas-Look.",
            textColor = textColor,
            secondary = secondary,
            checked = Prefs.isGlassEnabled(),
            accent = accent
        ) { checked, _ ->
            Prefs.setGlassEnabled(checked)
            Toast.makeText(
                ctx,
                if (checked) "Glas Design aktiviert. Bildschirm wechseln oder TikTok neu starten."
                else "Glas Design deaktiviert. Bildschirm wechseln oder TikTok neu starten.",
                Toast.LENGTH_SHORT
            ).show()
        }
        glassCard.addView(glassSwitchRow)

        glassCard.addView(divider(ctx, dividerColor, dp(16)))

        // Opacity slider
        val opacityHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }
        val opacityLabel = TextView(ctx).apply {
            text = "Glas-Transparenz"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(textColor)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val opacityValue = TextView(ctx).apply {
            text = "${Prefs.glassOpacity()}%"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(secondary)
        }
        opacityHeader.addView(opacityLabel)
        opacityHeader.addView(opacityValue)
        glassCard.addView(opacityHeader)

        val opacitySeek = SeekBar(ctx).apply {
            max = 100
            progress = Prefs.glassOpacity()
            setPadding(dp(16), dp(4), dp(16), dp(16))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    opacityValue.text = "$progress%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val v = seekBar?.progress ?: return
                    Prefs.setGlassOpacity(v)
                }
            })
        }
        glassCard.addView(opacitySeek)

        root.addView(glassCard)

        // Note
        val note = TextView(ctx).apply {
            text = "Hinweis: Einige Änderungen werden erst nach einem Neustart von TikTok vollständig sichtbar. " +
                    "Die Navbar-Glas-Effekte werden beim nächsten Bildschirmwechsel angewendet."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(secondary)
            setPadding(dp(4), dp(16), dp(4), dp(8))
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(note)

        // Footer: version
        val footer = TextView(ctx).apply {
            text = "TikTok Extra Optionen • v1.0.0 • für LSPatch / LSPosed"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.argb(120, Color.red(secondary), Color.green(secondary), Color.blue(secondary)))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(footer)

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            addView(root)
        }

        val dialog = AlertDialog.Builder(activity)
            .setView(scroll)
            .setPositiveButton("Fertig", null)
            .create()

        dialog.setOnShowListener {
            val btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btn?.setTextColor(accent)
            btn?.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        dialog.show()
        // Make dialog background match
        dialog.window?.setBackgroundDrawable(rounded(bgColor, dp(20)))
    }

    // ---------- Row builders ----------

    private fun makeRow(
        ctx: Context,
        title: String,
        subtitleView: TextView,
        textColor: Int,
        secondary: Int,
        bgColor: Int,
        chevron: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = Math.round(v * d)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
            isFocusable = true
            background = selectableBg(ctx)
            setOnClickListener { onClick() }
        }

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(textColor)
        }
        textCol.addView(titleView)
        textCol.addView(subtitleView)
        row.addView(textCol)

        if (chevron) {
            val chev = TextView(ctx).apply {
                text = "›"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTextColor(secondary)
                setPadding(dp(8), 0, 0, 0)
            }
            row.addView(chev)
        }
        return row
    }

    private fun makeSwitchRow(
        ctx: Context,
        title: String,
        subtitle: String,
        textColor: Int,
        secondary: Int,
        checked: Boolean,
        accent: Int,
        onChange: (isChecked: Boolean, switchView: Switch) -> Unit
    ): Pair<LinearLayout, Switch> {
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = Math.round(v * d)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(textColor)
        }
        val subView = TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(secondary)
            setPadding(0, dp(2), dp(8), 0)
        }
        textCol.addView(titleView)
        textCol.addView(subView)
        row.addView(textCol)

        val sw = Switch(ctx).apply {
            isChecked = checked
            // Tint the switch in TikTok pink where possible.
            try {
                if (Build.VERSION.SDK_INT >= 21) {
                    val thumbStates = android.content.res.ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(accent, Color.parseColor("#CCCCCC"))
                    )
                    val trackStates = android.content.res.ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent)), Color.parseColor("#888888"))
                    )
                    thumbTintList = thumbStates
                    trackTintList = trackStates
                }
            } catch (_: Throwable) {}
        }
        sw.setOnCheckedChangeListener { _, isChecked ->
            onChange(isChecked, sw)
        }
        row.addView(sw)
        // Make the whole row toggle the switch
        row.isClickable = true
        row.setOnClickListener { sw.toggle() }
        return Pair(row, sw)
    }

    private fun makeActionRow(ctx: Context, text: String, color: Int, onClick: () -> Unit): View {
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = Math.round(v * d)
        return TextView(ctx).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
            isFocusable = true
            background = selectableBg(ctx)
            setOnClickListener { onClick() }
        }
    }

    // ---------- Font picker ----------

    private fun showFontPicker(
        activity: Activity,
        dark: Boolean,
        bgColor: Int,
        surfaceColor: Int,
        textColor: Int,
        secondary: Int,
        dividerColor: Int,
        accent: Int,
        onPicked: () -> Unit
    ) {
        val ctx = activity as Context
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int): Int = Math.round(v * density)

        val startDir = pickStartDir()
        val browser = FontBrowserState(startDir)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
        }

        val pathView = TextView(ctx).apply {
            text = browser.currentDir.absolutePath
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(secondary)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            maxLines = 2
        }
        container.addView(pathView)

        val listView = ListView(ctx).apply {
            divider = null
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)
            )
        }
        container.addView(listView)

        val safBtn = TextView(ctx).apply {
            text = "📂  System-Dateiauswahl öffnen (empfohlen)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(accent)
            setPadding(dp(16), dp(10), dp(16), dp(6))
            isClickable = true
            isFocusable = true
            background = selectableBg(ctx)
        }
        container.addView(safBtn)

        val manualBtn = TextView(ctx).apply {
            text = "Pfad manuell eingeben…"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(accent)
            setPadding(dp(16), dp(6), dp(16), dp(16))
            isClickable = true
            isFocusable = true
            background = selectableBg(ctx)
        }
        container.addView(manualBtn)

        fun refresh() {
            pathView.text = browser.currentDir.absolutePath
            val items = browser.listItems()
            val adapter = object : ArrayAdapter<FontBrowserItem>(ctx, android.R.layout.simple_list_item_1, items) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val tv = (super.getView(position, convertView, parent) as TextView)
                    val item = items[position]
                    tv.text = when {
                        item.isUp -> "📁  .."
                        item.file.isDirectory -> "📁  ${item.file.name}"
                        else -> "🔤  ${item.file.name}"
                    }
                    tv.setTextColor(if (item.file.isDirectory || item.isUp) textColor else accent)
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    tv.setPadding(dp(16), dp(12), dp(16), dp(12))
                    return tv
                }
            }
            listView.adapter = adapter
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle("Schriftart auswählen")
            .setView(container)
            .setNegativeButton("Abbrechen", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val items = browser.listItems()
            val item = items.getOrNull(position) ?: return@setOnItemClickListener
            when {
                item.isUp -> {
                    browser.goUp()
                    refresh()
                }
                item.file.isDirectory -> {
                    browser.enter(item.file)
                    refresh()
                }
                item.file.isFile -> {
                    importFont(ctx, item.file)
                    onPicked()
                    dialog.dismiss()
                }
            }
        }

        manualBtn.setOnClickListener {
            showManualPathDialog(activity, dark, bgColor, textColor, secondary, accent) { file ->
                importFont(ctx, file)
                onPicked()
                dialog.dismiss()
            }
        }

        safBtn.setOnClickListener {
            try {
                launchSafPicker(activity) { uri ->
                    if (uri != null) {
                        val name = queryDisplayName(ctx, uri) ?: "custom_font.ttf"
                        val imported = importFontFromUri(ctx, uri, name)
                        if (imported) {
                            onPicked()
                            dialog.dismiss()
                        }
                    }
                }
            } catch (t: Throwable) {
                MainHook.log("SAF picker failed: ${t.message}")
                Toast.makeText(ctx, "Dateiauswahl konnte nicht geöffnet werden: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(secondary)
        }

        refresh()
        dialog.show()
        dialog.window?.setBackgroundDrawable(rounded(bgColor, dp(16)))
    }

    private data class FontBrowserItem(val file: File, val isUp: Boolean = false)

    private class FontBrowserState(start: File) {
        var currentDir: File = start

        fun listItems(): List<FontBrowserItem> {
            val items = mutableListOf<FontBrowserItem>()
            val parent = currentDir.parentFile
            if (parent != null && currentDir.absolutePath != "/") {
                items.add(FontBrowserItem(parent, isUp = true))
            }
            val children = try {
                currentDir.listFiles()?.toList().orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }
            val dirs = children.filter { it.isDirectory && !it.name.startsWith(".") }
                .sortedBy { it.name.lowercase() }
            val fonts = children.filter { it.isFile && isFontFile(it) }
                .sortedBy { it.name.lowercase() }
            dirs.forEach { items.add(FontBrowserItem(it)) }
            fonts.forEach { items.add(FontBrowserItem(it)) }
            return items
        }

        fun enter(dir: File) {
            if (dir.isDirectory && dir.canRead()) currentDir = dir
        }

        fun goUp() {
            val parent = currentDir.parentFile ?: return
            if (parent.canRead()) currentDir = parent
        }
    }

    private fun isFontFile(file: File): Boolean {
        val n = file.name.lowercase()
        return n.endsWith(".ttf") || n.endsWith(".otf") || n.endsWith(".ttc")
    }

    private fun pickStartDir(): File {
        val candidates = listOf(
            File("/sdcard/Download"),
            File("/sdcard/Downloads"),
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath),
            File("/sdcard/Fonts"),
            File("/sdcard"),
            Environment.getExternalStorageDirectory()
        )
        for (c in candidates) {
            try {
                if (c.exists() && c.isDirectory && c.canRead()) return c
            } catch (_: Throwable) {}
        }
        return File("/sdcard")
    }

    private fun showManualPathDialog(
        activity: Activity,
        dark: Boolean,
        bgColor: Int,
        textColor: Int,
        secondary: Int,
        accent: Int,
        onPicked: (File) -> Unit
    ) {
        val ctx = activity as Context
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = Math.round(v * density)

        val input = EditText(ctx).apply {
            hint = "/sdcard/Download/meine-schrift.ttf"
            setHintTextColor(secondary)
            setTextColor(textColor)
            setSingleLine(true)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val container = FrameLayout(ctx).apply {
            setPadding(dp(20), dp(8), dp(20), dp(0))
            addView(input)
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle("Font-Pfad eingeben")
            .setView(container)
            .setPositiveButton("Übernehmen") { _, _ ->
                val path = input.text?.toString()?.trim().orEmpty()
                if (path.isBlank()) return@setPositiveButton
                val file = File(path)
                if (!file.exists() || !file.isFile) {
                    Toast.makeText(ctx, "Datei nicht gefunden: $path", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (!isFontFile(file)) {
                    Toast.makeText(ctx, "Bitte eine .ttf/.otf/.ttc Datei wählen.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                onPicked(file)
            }
            .setNegativeButton("Abbrechen", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(accent)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(secondary)
        }
        dialog.show()
        dialog.window?.setBackgroundDrawable(rounded(bgColor, dp(16)))
    }

    private fun importFont(ctx: Context, source: File) {
        try {
            val target = Prefs.importedFontFile(ctx)
            FileInputStream(source).use { inp ->
                FileOutputStream(target).use { out ->
                    inp.copyTo(out)
                }
            }
            Prefs.setFont(target.absolutePath, source.name)
            Toast.makeText(ctx, "Schriftart importiert: ${source.name}", Toast.LENGTH_SHORT).show()
            toastRestart(ctx)
        } catch (t: Throwable) {
            // Fallback: use the source path directly.
            try {
                Prefs.setFont(source.absolutePath, source.name)
                Toast.makeText(ctx, "Schriftart gesetzt: ${source.name}", Toast.LENGTH_SHORT).show()
                toastRestart(ctx)
            } catch (e: Throwable) {
                MainHook.log("importFont failed: ${e.message}")
                Toast.makeText(ctx, "Fehler beim Import: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- SAF (system file picker) ----------

    private const val SAF_REQUEST_CODE = 0x7E21

    private fun launchSafPicker(activity: Activity, onResult: (android.net.Uri?) -> Unit) {
        var unhook: XC_MethodHook.Unhook? = null
        val callback = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    val req = param.args.getOrNull(0) as? Int ?: return
                    val res = param.args.getOrNull(1) as? Int ?: return
                    val data = param.args.getOrNull(2) as? Intent
                    if (req != SAF_REQUEST_CODE) return

                    val uri = if (res == Activity.RESULT_OK) data?.data else null
                    // Unhook ourselves
                    try { unhook?.unhook() } catch (_: Throwable) {}

                    // Deliver result on UI thread
                    activity.runOnUiThread { onResult(uri) }
                } catch (t: Throwable) {
                    MainHook.log("SAF onActivityResult hook error: ${t.message}")
                    try { unhook?.unhook() } catch (_: Throwable) {}
                }
            }
        }

        // Hook onActivityResult on the concrete activity class.
        try {
            unhook = XposedHelpers.findAndHookMethod(
                activity.javaClass,
                "onActivityResult",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Intent::class.java,
                callback
            )
        } catch (t: Throwable) {
            // Fallback: try hooking the base Activity class
            try {
                unhook = XposedHelpers.findAndHookMethod(
                    Activity::class.java,
                    "onActivityResult",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Intent::class.java,
                    callback
                )
            } catch (e: Throwable) {
                MainHook.log("Could not hook onActivityResult: ${e.message}")
                Toast.makeText(activity, "Dateiauswahl nicht verfügbar. Nutze den Dateibrowser oder Pfad-Eingabe.", Toast.LENGTH_LONG).show()
                return
            }
        }

        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "font/ttf", "font/otf", "font/ttc",
                "application/x-font-ttf", "application/x-font-otf",
                "application/octet-stream",
                "application/font-sfnt"
            ))
        }
        activity.startActivityForResult(intent, SAF_REQUEST_CODE)
    }

    private fun queryDisplayName(ctx: Context, uri: android.net.Uri): String? {
        return try {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun importFontFromUri(ctx: Context, uri: android.net.Uri, displayName: String): Boolean {
        return try {
            val safeName = if (isFontFileName(displayName)) displayName else "$displayName.ttf"
            val target = Prefs.importedFontFile(ctx)
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(target).use { out -> inp.copyTo(out) }
            } ?: throw IllegalStateException("InputStream war null")

            Prefs.setFont(target.absolutePath, safeName)
            Toast.makeText(ctx, "Schriftart importiert: $safeName", Toast.LENGTH_SHORT).show()
            toastRestart(ctx)
            true
        } catch (t: Throwable) {
            MainHook.log("importFontFromUri failed: ${t.message}")
            Toast.makeText(ctx, "Fehler beim Import: ${t.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun isFontFileName(name: String): Boolean {
        val n = name.lowercase()
        return n.endsWith(".ttf") || n.endsWith(".otf") || n.endsWith(".ttc")
    }

    // ---------- Helpers ----------

    private fun currentFontLabel(): String {
        val name = Prefs.fontName()
        val path = Prefs.fontPath()
        return when {
            name.isNotBlank() && Prefs.isFontEnabled() -> "Aktiv: $name"
            name.isNotBlank() -> "Ausgewählt: $name (deaktiviert)"
            path.isNotBlank() -> path
            else -> "Standard (keine eigene Schriftart)"
        }
    }

    private fun toastRestart(ctx: Context) {
        Toast.makeText(ctx, "Tipp: TikTok komplett neu starten, damit alles sauber übernommen wird.", Toast.LENGTH_SHORT).show()
    }

    private fun isDark(ctx: Context): Boolean {
        return try {
            val mode = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            mode == Configuration.UI_MODE_NIGHT_YES
        } catch (_: Throwable) {
            true
        }
    }

    private fun rounded(color: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(color)
        }
    }

    private fun divider(ctx: Context, color: Int, marginH: Int): View {
        val d = ctx.resources.displayMetrics.density
        return View(ctx).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(d * 1f))
            ).apply {
                leftMargin = marginH
                rightMargin = marginH
            }
        }
    }

    private fun selectableBg(ctx: Context): android.graphics.drawable.Drawable? {
        return try {
            val attrs = intArrayOf(android.R.attr.selectableItemBackground)
            val ta = ctx.obtainStyledAttributes(attrs)
            val bg = ta.getDrawable(0)
            ta.recycle()
            bg
        } catch (_: Throwable) {
            null
        }
    }
}
