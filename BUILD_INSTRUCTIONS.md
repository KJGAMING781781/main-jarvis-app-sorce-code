# JARVIS — Build & Release APK Instructions

## Prerequisites
- **Android Studio**: Ladybug / Meerkat or newer (JDK 11+)
- **Android SDK**: `compileSdk 36`, `targetSdk 36`, `minSdk 24`

## 1. Setup Gemini API Key (In-App)
No API keys are hardcoded in the source code. After launching **JARVIS**:
1. Open the **Settings** tab.
2. Under **GEMINI AI CONFIGURATION**, enter your Google Gemini API key.
3. Tap **Save Key** (encrypted locally using Android Keystore AES-256-GCM) and **Test Connection**.

## 2. Build Debug APK (Command Line)
```bash
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## 3. Build Release APK / AAB (Android Studio)
1. Open the project in Android Studio and let Gradle sync.
2. Select **Build -> Generate Signed Bundle / APK...**
3. Choose **APK** (or **Android App Bundle** for Google Play), select or create your `.jks` keystore, and choose the **release** build variant.
4. Or via command line with signing environment variables configured:
```bash
gradle :app:assembleRelease
```

## 4. Xiaomi / Redmi / Samsung Background & Home Screen Setup
For silent `"Hey JARVIS"` background wake-word listening and Gemini-style Home Screen overlay:
1. Enable **Background Wake-Word Listening**, **Silent Acoustic Mode**, and **Home Screen Bottom Sheet Overlay** in **JARVIS -> Settings**.
2. Grant **Microphone**, **Notifications**, and **Display Over Other Apps** (`Allow Home Overlay`) when prompted so JARVIS pops up smoothly at the bottom of your mobile home screen.
3. Optional: Tap **Set Default Assistant** in Settings to launch JARVIS directly from Android's bottom navigation bar Home long-press / corner swipe gesture.
4. On Xiaomi/Redmi (MIUI/HyperOS) or Samsung (OneUI), tap **Optimize** in Settings to set Battery Saver to **No restrictions** and enable **Autostart** if available.
