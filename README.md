# Sift: an offline SMS organizer for Android

A replacement for Microsoft SMS Organizer, which is being shut down. Built with Kotlin and Jetpack Compose.
Sorting runs entirely on the phone. The app has **no INTERNET permission**.

## v0.1 (MVP) features

| Feature | Status |
|---|---|
| Default SMS app: receive, send, delete, mark read, "respond via message" | ✅ |
| Tabs: Personal · Transactions · OTPs · Promotions | ✅ |
| TRAI sender suffix sorting (`-P` promo, `-S`/`-T` service, `-G` govt) | ✅ |
| OTP extraction, plus a "Copy OTP" button in the notification and the chat | ✅ |
| Auto-copy OTP (opt-in), auto-delete old OTPs (24h / 2d / 7d, opt-in) | ✅ |
| Transaction chips (−₹ debit / +₹ credit), bill & travel tags | ✅ |
| Monthly spent/received card (from bank SMS, approximate) | ✅ |
| Block senders and keywords; Spam & blocked view | ✅ |
| Move a conversation to another tab (choice is remembered), pin, star messages | ✅ |
| Search (body + sender, highlighted) | ✅ |
| Dual-SIM send picker, SMS part counter, delivery status, retry failed | ✅ |
| Inline reply from notification; promotions silent by default | ✅ |
| Material You + dark mode | ✅ |
| Shows existing MMS (text + images) | ✅ |
| Download **incoming** MMS / send MMS | ⏳ v0.2 |
| Bill/EMI due-date reminders, PNR/flight cards | ⏳ v0.2 |
| Backup/restore, import from SMS Organizer export | ⏳ v0.3 |
| Scheduled SMS, smart replies | ⏳ v0.3 |

Not possible for any third-party app: **RCS** (Google does not expose it).

## Build

1. Install **Android Studio** (latest stable) and open this folder.
2. Let Gradle sync. If Studio offers to upgrade AGP or library versions, accept.
3. Run on a real phone (an emulator can't receive real SMS; use the emulator's "Extended controls → Phone" to fake one).
4. Tap **Set as default SMS app**, then allow contacts / notifications / phone.

Unit tests for the classifier: `./gradlew test`.

Release build: *Build → Generate Signed App Bundle* (Play needs an `.aab`).

## Code map

```
classify/MessageClassifier.kt   pure-Kotlin rules: sender parsing, OTP, money, bill, travel, promo
data/SmsRepository.kt           all reads/writes to the Android SMS provider, sending, OTP cleanup
data/LocalDb.kt                 Room: blocked senders/keywords, starred, per-thread tab overrides
receiver/Receivers.kt           SMS_DELIVER, WAP_PUSH (MMS), sent/delivered status, notification actions
service/HeadlessSmsSendService  "respond via message" (required for default SMS role)
work/OtpCleanupWorker.kt        periodic OTP auto-delete
notify/Notifier.kt              channels per category, Copy OTP / Reply / Mark read actions
ui/                             Compose screens + ViewModels
```

Messages always stay in the system SMS store, so switching back to Google Messages loses nothing.

## Tuning the classifier

Add real (anonymised) SMS to `app/src/test/.../ClassifierCases.kt` and run `./gradlew test`.
All 18 current samples pass.
