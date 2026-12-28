<div align="center">

# Salvia-Fukkum
### Android SMS Simulator & OEM Compatibility Test Suite

**A bilingual (EN/FA) developer tool for simulating inbound SMS and diagnosing OEM restrictions — engineered for Android 8–16 (API 26–36) incl. Xiaomi HyperOS/MIUI, Samsung One UI and stock Android.**

[![Build Android APK](https://github.com/SaliSalvia/Salvia-Fukkum/actions/workflows/build-apk.yml/badge.svg)](https://github.com/SaliSalvia/Salvia-Fukkum/actions/workflows/build-apk.yml)
![Android](https://img.shields.io/badge/Android-8%20%E2%80%93%2016%20(API%2026%E2%80%9336)-3DDC84?logo=android&logoColor=white)
![Bilingual](https://img.shields.io/badge/UI-English%20%2B%20%D9%81%D8%A7%D8%B1%D8%B3%DB%8C-0A7F5A)
![License](https://img.shields.io/badge/License-MIT-0A7F5A)

</div>

---

## Why this exists

Testing SMS-driven flows (2FA UX, notification rendering, inbox apps, automation pipelines) on real devices is hard: Android 15/16 and OEM ROMs like HyperOS restrict who can write to the SMS database. This app implements a **4-tier insertion fallback chain** and ships **device diagnostics**, making it a practical reference implementation of Android SMS internals and OEM fragmentation workarounds.

## Key features

- **4-tier SMS creation fallback** (Android 15/16 & HyperOS ready):
  1. `System DB (Full)` — typed `Telephony.Sms` insert with `thread_id`, `date_sent`, `sub_id`
  2. `System DB (Safe)` — generic `CONTENT_URI` insert, omitting columns rejected by strict OEM schemas
  3. `System DB (Minimal)` — core-only insert, provider auto-assigns `thread_id`
  4. `Local Simulation + Realistic Alert` — always works; realistic `MessagingStyle` notification with sound, vibration and a native-style full-screen preview
- **HyperOS/MIUI & Android 15/16 diagnostics:** auto-detects OS/OEM, one-tap shortcuts for Autostart, popup/lock-screen notifications, battery unrestricted, default apps
- **Idempotent delayed timer** (5–60 s): `AlarmManager.setAndAllowWhileIdle` + token-guarded in-process fallback so alerts fire exactly once
- **Live SMS bubble preview & full-screen viewer**, dual-SIM slot selection where supported
- **History management** by insertion tier (System/Fallback/Inbox/Sent), replay, delete from both local history and the system inbox
- **Post-insert verification** confirming the message exists in the SMS database
- **Bilingual UI:** instant English (LTR) / Persian (RTL) switcher, Plus Jakarta Sans + Vazirmatn, Material 3 day/night themes

## Build

GitHub Actions: Actions tab → **Build Android APK** → artifact `Salvia-Fukkum-debug-apk`.

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```

## Project structure

```
.github/workflows/build-apk.yml   app/src/main/java/com/salvia/fukkum/
                                   ├── data/    models, bilingual templates, SQLite v2
                                   ├── ui/      preview renderer, full-screen dialog
                                   ├── utils/   DeviceCompatHelper, LocaleHelper
                                   └── SmsDatabaseHelper / SmsScheduler / Receivers
```

## Disclaimer

Intended strictly for harmless entertainment, pranks between friends, and developer SMS testing. Do **not** use this app to impersonate banks, government institutions or verification/OTP codes.

## License

MIT — see [LICENSE](LICENSE).

---

<div dir="rtl">

# Salvia-Fukkum
### ابزار شبیه‌سازی پیامک و تست سازگاری OEM برای اندروید

**ابزار دوزبانهٔ توسعه‌دهنده برای شبیه‌سازی پیامک ورودی و عیب‌یابی محدودیت‌های سازندگان — سازگار با اندروید ۸ تا ۱۶ (API 26–36) شامل HyperOS/MIUI شیائومی، One UI سامسونگ و اندروید خالص.**

## چرا این ابزار؟

تست جریان‌های مبتنی بر پیامک (تجربهٔ 2FA، رندر اعلان، اپ‌های پیامک و خطوط اتوماسیون) روی دستگاه واقعی سخت است: اندروید ۱۵/۱۶ و رام‌های OEM مثل HyperOS نوشتن در دیتابیس پیامک را محدود می‌کنند. این اپ یک **زنجیرهٔ فال‌بک ۴ مرحله‌ای** پیاده کرده و **ابزار عیب‌یابی دستگاه** دارد — مرجعی عملی برای سازه‌های داخلی SMS اندروید و دور زدن محدودیت‌های OEM.

## قابلیت‌ها

- زنجیرهٔ فال‌بک ۴ مرحله‌ای: درج کامل در دیتابیس سیستم ← طرح امن ← درج حداقلی ← شبیه‌سازی محلی با اعلان واقعی MessagingStyle و پیش‌نمایش تمام‌صفحه
- تشخیص خودکار نسخهٔ اندروید و HyperOS + میانبرهای مستقیم تنظیمات (شروع خودکار، اعلان شناور، باتری بدون محدودیت، برنامه‌های پیش‌فرض)
- زمان‌بند تأخیری ضدتکرار (۵ تا ۶۰ ثانیه) با AlarmManager و فال‌بک idempotent
- پیش‌نمایش زندهٔ حباب پیامک، انتخاب سیم‌کارت، مدیریت تاریخچه بر اساس لایهٔ درج، تأیید پس از درج
- دوزبانهٔ کامل انگلیسی (LTR) و فارسی (RTL) با فونت‌های Plus Jakarta Sans و Vazirmatn

## ساخت

تب Actions ← Build Android APK ← دریافت Artifact؛ یا خط فرمان: `gradle :app:assembleDebug`

## سلب مسئولیت

این اپ صرفاً برای سرگرمی بی‌آزار، شوخی بین دوستان و تست توسعه‌دهنده است. از آن برای جعل هویت بانک‌ها، نهادهای دولتی یا کدهای تأیید استفاده نکنید.

## مجوز

MIT — فایل [LICENSE](LICENSE).

</div>
