# Salvia-Fukkum


## 📱 Description
An Android SMS testing tool designed for developers to test SMS-related features in their applications.

## 🛠️ Build Instructions
1. Open the project in Android Studio Hedgehog or newer
2. Sync Gradle files
3. Build → Build Bundle(s) / APK(s) → Build APK(s)
4. The debug APK will be located at: `app/build/outputs/apk/debug/app-debug.apk`

## 📋 Requirements
- Android Studio Hedgehog (2023.1.1) or newer
- Kotlin 1.9+
- Min SDK: 26 (Android 8.0)
- Target SDK: 34 (Android 14)

## 🔧 Technical Notes
- The app must be set as the **Default SMS App** to write to the SMS database
- On Android 14+, additional permissions may be required
- Tested on Xiaomi Note 14 Pro 4G and other Xiaomi devices

## 📄 License
Educational use only. Not for commercial or malicious distribution.
