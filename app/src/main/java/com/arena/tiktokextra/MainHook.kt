package com.arena.tiktokextra

import android.app.Application
import android.content.Context
import com.arena.tiktokextra.hooks.FontHook
import com.arena.tiktokextra.hooks.GlassNavHook
import com.arena.tiktokextra.hooks.SettingsInjector
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Entry point for the LSPosed / LSPatch module.
 *
 * Installs three features into TikTok:
 *  - SettingsInjector: adds an "Extra Optionen" row at the bottom of TikTok's settings.
 *  - FontHook: applies a user-selected custom font across the app.
 *  - GlassNavHook: turns the bottom navigation bar into a "glass" (frosted) style.
 */
class MainHook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName !in TARGET_PACKAGES) return

        // Capture process context as early as possible (needed for prefs + file access).
        try {
            XposedHelpers.findAndHookMethod(
                Application::class.java,
                "attach",
                Context::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val ctx = param.args[0] as? Context ?: return
                        if (Prefs.appContext == null) {
                            Prefs.init(ctx)
                            log("Context captured: ${ctx.packageName} (process=${lpparam.processName})")
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            log("Failed to hook Application.attach: ${t.message}")
        }

        // Install hooks. Each is isolated so one failure doesn't break the others.
        safe("FontHook") { FontHook.install(lpparam.classLoader) }
        safe("GlassNavHook") { GlassNavHook.install(lpparam.classLoader) }
        safe("SettingsInjector") { SettingsInjector.install(lpparam.classLoader) }

        log("TikTok Extra Optionen loaded in ${lpparam.packageName}")
    }

    private inline fun safe(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            log("$name failed: ${t.message}")
            XposedBridge.log(t)
        }
    }

    companion object {
        val TARGET_PACKAGES = setOf(
            "com.zhiliaoapp.musically",   // TikTok global
            "com.ss.android.ugc.trill"     // TikTok (alternate / some regions)
        )

        const val TAG = "TikTokExtra"

        fun log(msg: String) {
            try {
                XposedBridge.log("[$TAG] $msg")
            } catch (_: Throwable) {
                // XposedBridge not available (e.g. running outside host) - ignore.
            }
        }
    }
}
