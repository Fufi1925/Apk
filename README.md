# TikTok Extra Optionen (LSPosed / LSPatch Modul)

Ein kleines Xposed-Modul, das in die **offiziellen TikTok-Einstellungen** einen neuen Eintrag **„Extra Optionen"** einfügt (ganz unten).  
Dort gibt es aktuell:

- **Schriftart** – eigene `.ttf` / `.otf` / `.ttc` Schriftart auswählen/importieren und in TikTok anwenden
- **Glas Design** – untere Navigationsleiste (Navbar) im Glas-/Frosted-Look

> ⚠️ **Wichtig:** Dieses Projekt ist **kein** gepatchtes TikTok-APK und enthält **keinen** TikTok-Code.  
> Es ist ein eigenes Modul, das du mit **LSPatch** (ohne Root) oder **LSPosed** (mit Root) in deine TikTok-App lädst.

---

## Screens / Verhalten

- **Ort:** TikTok → Profil → ☰ → *Einstellungen und Privatsphäre* → ganz unten **„Extra Optionen"**
- **Stil:** Dialog/Eintrag im TikTok-Look (passt sich Hell/Dunkel an)
- **Schriftart:** wird global über Typeface-Hooks angewendet
- **Glas Design:** macht die untere Navbar transparent/glasig (Stärke über Regler einstellbar)

---

## Voraussetzungen

- Android 8.0+ (minSdk 26)
- TikTok (global): `com.zhiliaoapp.musically` (alternativ `com.ss.android.ugc.trill`)
- **LSPatch** (ohne Root) *oder* **LSPosed** (mit Root)

---

## APK bauen

### Option A: GitHub Actions (am einfachsten, ohne Android Studio)

1. Dieses Projekt in ein GitHub-Repository hochladen.
2. In GitHub auf **Actions** gehen.
3. Den Workflow **„Build APK"** ausführen (oder auf `main` pushen).
4. Die fertige APK aus den **Artifacts** herunterladen (`TikTokExtraMod-debug`).

### Option B: Lokal bauen (Android Studio / Gradle)

Voraussetzungen: JDK 17 + Android SDK (Platform 34, Build-Tools 34.0.0)

```bash
./gradlew :app:assembleDebug
```

Die APK liegt dann hier:

```
app/build/outputs/apk/debug/app-debug.apk
```

---

## Installation & Nutzung

### Variante 1: LSPatch (ohne Root) – empfohlen

1. **LSPatch** installieren.
2. In LSPatch auf **+** → **APK patchen**.
3. Deine TikTok-APK auswählen.
4. Als Modul **TikTok Extra Optionen** auswählen (dieses Modul-APK).
5. Patchen lassen und die gepatchte TikTok-Version installieren.
6. TikTok öffnen → Profil → ☰ → **Einstellungen und Privatsphäre** → nach unten scrollen → **Extra Optionen**.

### Variante 2: LSPosed (mit Root)

1. Modul-APK installieren.
2. In LSPosed das Modul aktivieren.
3. Scope: **TikTok** (`com.zhiliaoapp.musically`) auswählen.
4. TikTok force-stoppen und neu öffnen.
5. In TikTok zu den Einstellungen scrollen → **Extra Optionen**.

---

## Schriftart verwenden

1. In **Extra Optionen** auf **Schriftart** tippen.
2. Entweder über die **System-Dateiauswahl (empfohlen)** eine `.ttf`/`.otf` auswählen  
   oder im eingebauten Dateibrowser zu deiner Font-Datei navigieren.
3. Die Schrift wird importiert und aktiviert.
4. TikTok einmal komplett neu starten (damit alle Screens die Schrift übernehmen).

**Tipp:** Lege die Font-Datei z. B. in `Downloads` ab, damit du sie leicht findest.

---

## Glas Design (Navbar)

- Schalter **„Glas Design"** aktivieren.
- Mit dem Regler **Glas-Transparenz** die Stärke anpassen.
- Danach Bildschirm wechseln oder TikTok neu starten.

Das Glas-Design wird per Hook auf die untere TikTok-Navigationsleiste angewendet (transparenter/glassiger Look).

---

## Kompatibilität / Hinweise

- TikTok ändert intern oft Klassen-/View-Namen (Obfuskation).  
  Das Modul nutzt deshalb **heuristische Hooks** (mehrere Strategien), damit es über Versionen hinweg möglichst stabil bleibt.
- Falls der Eintrag **„Extra Optionen"** nicht in der Liste erscheint, zeigt das Modul einen kleinen Fallback-Button unten im Einstellungsbildschirm an (damit die Funktion trotzdem erreichbar ist).
- Bei manchen TikTok-Versionen kann es sein, dass nach einem Update ein Hook angepasst werden muss.
- **Icon-Fonts:** In seltenen Fällen können Icon-Zeichen beeinflusst werden, wenn eine sehr aggressive Font-Ersetzung greift. Dann die Schriftart kurz deaktivieren.
- Nach Änderungen an der Schriftart: TikTok **komplett** neu starten (nicht nur in den Hintergrund).

---

## Projektstruktur

```text
app/src/main/java/com/arena/tiktokextra/
  MainHook.kt                 # Xposed Entry-Point
  Prefs.kt                    # Einstellungen (SharedPreferences)
  hooks/
    SettingsInjector.kt       # Fügt "Extra Optionen" in TikTok-Einstellungen ein
    FontHook.kt               # Wendet die Custom-Font an
    GlassNavHook.kt           # Glas-Design für die Navbar
  ui/
    ExtraOptionsDialog.kt     # UI für die Extra-Optionen (TikTok-Style)
    ModuleInfoActivity.kt     # Info-Screen der Modul-App
```

---

## Rechtlicher Hinweis

- Dieses Projekt ist **inoffiziell** und steht in keiner Verbindung zu TikTok/ByteDance.
- Es wird **keine** modifizierte TikTok-APK bereitgestellt.
- Die Nutzung von Modulen/Patched Apps kann gegen TikTok-Nutzungsbedingungen verstoßen.
- Nutzung auf eigene Gefahr.

---

## Lizenz

MIT (für diesen Modul-Code)
