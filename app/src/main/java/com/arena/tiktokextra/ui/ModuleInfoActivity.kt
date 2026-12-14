package com.arena.tiktokextra.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Simple info screen shown when the module icon is opened.
 * The actual hooks run inside TikTok, not here.
 */
class ModuleInfoActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val bg = Color.parseColor("#0F0F0F")
        val card = Color.parseColor("#1A1A1A")
        val text = Color.WHITE
        val secondary = Color.parseColor("#A8A8A8")
        val accent = Color.parseColor("#FE2C55")
        val cyan = Color.parseColor("#25F4EE")

        fun dp(v: Int): Int = Math.round(v * resources.displayMetrics.density)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(24), dp(48), dp(24), dp(32))
        }

        root.addView(TextView(this).apply {
            this.text = "TikTok Extra"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            setTextColor(text)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            this.text = "Optionen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            setTextColor(accent)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        })
        root.addView(TextView(this).apply {
            this.text = "LSPosed / LSPatch Modul • v1.0.0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(secondary)
            setPadding(0, 0, 0, dp(28))
        })

        fun cardBlock(title: String, body: String, titleColor: Int = cyan) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(card)
                setPadding(dp(18), dp(16), dp(18), dp(16))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            }
            box.addView(TextView(this).apply {
                this.text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTextColor(titleColor)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setPadding(0, 0, 0, dp(8))
            })
            box.addView(TextView(this).apply {
                this.text = body
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(text)
                setLineSpacing(dp(3).toFloat(), 1f)
            })
            root.addView(box)
        }

        cardBlock(
            "So funktioniert's",
            "1. Installiere dieses Modul-APK.\n" +
                    "2. Öffne LSPatch (kein Root) oder LSPosed (mit Root).\n" +
                    "3. Aktiviere das Modul für TikTok (com.zhiliaoapp.musically).\n" +
                    "4. Bei LSPatch: TikTok patchen und die gepatchte Version installieren.\n" +
                    "5. TikTok öffnen → Profil → ☰ → Einstellungen und Privatsphäre → ganz unten: \"Extra Optionen\"."
        )

        cardBlock(
            "Funktionen",
            "• Schriftart — eigene .ttf/.otf Schrift hochladen und in TikTok anwenden.\n" +
                    "• Glas Design — untere Navbar im Glas-/Frosted-Look.",
            accent
        )

        cardBlock(
            "Hinweis",
            "Dieses Modul verändert nur die lokale TikTok-UI auf deinem Gerät. " +
                    "Es wird keine modifizierte TikTok-APK verteilt. " +
                    "Die Nutzung erfolgt auf eigenes Risiko. " +
                    "Nach Updates von TikTok kann es sein, dass ein Hook angepasst werden muss."
        )

        root.addView(TextView(this).apply {
            this.text = "Made for Arena.ai Agent Mode"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#666666"))
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, 0)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
    }
}
