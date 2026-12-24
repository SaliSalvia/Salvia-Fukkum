# Salvia-Fukkum

[![Build Android APK](https://github.com/SaliSalvia/Salvia-Fukkum/actions/workflows/build-apk.yml/badge.svg)](https://github.com/SaliSalvia/Salvia-Fukkum/actions/workflows/build-apk.yml)

**Bilingual (English LTR / Persian RTL) Android SMS prank, entertainment & developer testing app** — engineered for broad compatibility across **Android 8–16 (API 26–36)** including **Xiaomi HyperOS / MIUI**, Samsung One UI, and stock Android.

---

## Key Features (English)

- **4-Tier SMS Creation Fallback (Android 15/16 & HyperOS Ready)**:
  1. `System DB (Full)`: Typed `Telephony.Sms` insert with `thread_id`, `date_sent`, `sub_id`, and numeric contact ID.
  2. `System DB (Safe Fallback)`: Generic `Telephony.Sms.CONTENT_URI` omitting optional columns rejected by strict OEM schemas.
  3. `System DB (Minimal Fallback)`: Core-only insert allowing `TelephonyProvider` to auto-assign `thread_id`.
  4. `Local Simulation + Realistic Alert`: Always works even when Android 15/16 or HyperOS blocks Default SMS role changes — triggers a realistic `MessagingStyle` notification with sound, vibration, and a native-style **Full-Screen Preview**.
- **Xiaomi HyperOS / MIUI & Android 15/16 Diagnostics**:
  - Auto-detects Android version, manufacturer, and HyperOS/MIUI version.
  - One-tap shortcuts for **Autostart**, **Popup & Lock-Screen Notifications**, **Battery Unrestricted**, and **Default Apps**.
- **Dual-Mechanism Delayed Prank Timer**:
  - Combines `AlarmManager.setAndAllowWhileIdle` with an idempotent token-guarded in-process fallback timer (5s–60s) so alerts fire reliably and never duplicate.
- **Full Bilingual Support (English LTR & Persian RTL)**:
  - Instant in-app language switcher (`System Default` / `English (LTR)` / `فارسی (RTL)`).
  - Paired typography: **Plus Jakarta Sans** for English and **Vazirmatn** for Persian, full Day/Night Material 3 theme.
- **Live SMS Bubble Preview & Full-Screen Messages Viewer**.
- **History Management**: Filter by System DB / Fallback / Inbox / Sent, replay alerts, open full-screen preview, or delete from both local history and the system SMS inbox.
- **Dual-SIM Slot Selection** (`Auto` / `SIM 1` / `SIM 2`) where supported.
- **Post-Insert Verification** confirming created messages exist in Android's SMS database.

---

## ویژگی‌های کلیدی (فارسی)

- **زنجیره فال‌بک ۴ مرحله‌ای برای اندروید ۱۵ و ۱۶ و هایپراواس شیائومی**:
  - ثبت کامل در دیتابیس سیستم ← طرح امن ← درج حداقلی ← شبیه‌سازی محلی به‌همراه اعلان واقعی `MessagingStyle` و پیش‌نمایش تمام‌صفحه.
- **دوزبانه کامل انگلیسی (LTR) و فارسی (RTL)** با فونت‌های **Plus Jakarta Sans** و **Vazirmatn** و پشتیبانی از حالت شب.
- **عیب‌یابی هوشمند دستگاه** با میانبر مستقیم شروع خودکار، اعلان شناور/صفحه قفل، باتری بدون محدودیت و برنامه‌های پیش‌فرض در شیائومی و سایر برندها.
- **زمان‌بندی تأخیری ضدتکرار** (۵ تا ۶۰ ثانیه) مناسب شوخی و تست.
- **پیش‌نمایش زنده حباب پیامک + پیش‌نمایش تمام‌صفحه** شبیه اپلیکیشن اصلی پیام‌ها.

---

## Build with GitHub Actions

1. Push this repository to GitHub.
2. Open the **Actions** tab → **Build Android APK**.
3. Wait for the workflow (`testDebugUnitTest` + `assembleDebug`) to finish.
4. Download the **`Salvia-Fukkum-debug-apk`** artifact (`app-debug.apk`).

## Local Build

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Project Structure

```text
.
├── .github/
│   ├── ISSUE_TEMPLATE/
│   └── workflows/build-apk.yml
├── app/
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/salvia/fukkum/
│       │   │   ├── data/        # Models, bilingual templates & local SQLite v2
│       │   │   ├── ui/          # Adapters, preview renderer, full-screen dialog & guide controller
│       │   │   ├── utils/       # DeviceCompatHelper (HyperOS), LocaleHelper, DateTimeUtils
│       │   │   ├── MainActivity.kt
│       │   │   ├── SmsDatabaseHelper.kt
│       │   │   ├── SmsNotificationHelper.kt
│       │   │   ├── SmsScheduler.kt
│       │   │   ├── SmsReceiver.kt
│       │   │   ├── MmsReceiver.kt
│       │   │   ├── SmsService.kt
│       │   │   ├── ScheduledSmsReceiver.kt
│       │   │   └── NotificationActionReceiver.kt
│       │   └── res/             # EN (LTR) + FA (RTL), Day/Night themes, fonts, drawables
│       └── test/                # JVM unit tests
├── build.gradle
├── gradle.properties
└── settings.gradle
```

## Disclaimer

Intended strictly for harmless pranks, entertainment, and developer SMS testing. Do **not** use this app to impersonate banks, government institutions, or verification/OTP codes.
