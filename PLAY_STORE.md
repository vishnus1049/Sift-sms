# Publishing Sift on Google Play

App ID: `com.vstechlabs.sift` · Developer: **VsTechLabs** · First version: 1.0.0
Privacy policy: https://vstechlabs-apps.github.io/Sift-sms/privacy.html (after GitHub Pages is turned on)

---

## Step 0 — One-time setup in GitHub (5 min)
1. **Turn on GitHub Pages** (for the privacy policy): repo → Settings → Pages → Source: *Deploy from a branch* → Branch `main`, folder `/docs` → Save. After a minute the policy is live at the link above.
2. **Add 4 secrets** (repo → Settings → Secrets and variables → Actions → New repository secret):
   | Name | Value |
   |---|---|
   | `KEYSTORE_BASE64` | contents of `KEYSTORE_BASE64.txt` |
   | `KEYSTORE_PASSWORD` | the upload key password |
   | `KEY_ALIAS` | `vstechlabs-upload` |
   | `KEY_PASSWORD` | the same password |
   From then on every push produces the artifact **sift-play-release** with `app-release.aab` (upload this to Play) and `app-release.apk` (to test the exact Play build).
3. **Keep `vstechlabs-upload.jks` and its password safe** (Google Drive + password manager). It's the upload key. If lost, Google can reset it, but it takes days.

## Step 1 — Create the developer account
1. Create the Gmail **vstechlabs.apps@gmail.com** (turn on 2-step verification), then go to https://play.google.com/console/signup signed in with it. Use your own legal name, address and ID.
2. Choose **Yourself** (personal account). Developer name: **VsTechLabs**.
3. Pay the one-time **US $25** fee (card).
4. Verify identity (Aadhaar/PAN/driving licence) and your phone number. Approval usually takes 1–3 days.
5. Personal accounts created after Nov 2023 must run a **closed test with at least 12 testers for 14 days** before going public. Start collecting 12 Gmail addresses (friends/family with Android phones).

## Step 2 — Create the app
Play Console → **Create app**:
- App name: **Sift: SMS, OTPs & Reminders**
- Default language: English (India) – en-IN
- App or game: **App** · Free or paid: **Free**
- Tick the declarations → Create.

## Step 3 — App content (Policy section)
| Item | Answer |
|---|---|
| Privacy policy | https://vstechlabs-apps.github.io/Sift-sms/privacy.html |
| App access | All functionality available without special access |
| Ads | **No ads** |
| Content rating | Questionnaire → category *Utility/Communication*; answer No to everything except "users can communicate" → **Yes** (SMS). Result is usually *Everyone / 3+*. |
| Target audience | **18 and over** (avoids extra child-safety rules) |
| News app | No |
| Data safety | Collected: **None** · Shared: **None** · Encrypted in transit: N/A · Deletion: data is removed on uninstall |
| Government app | No |
| Financial features | **None of these** (Sift reads bank SMS but offers no financial service) |
| Health | No |

### SMS & Call Log permissions declaration (most important)
App content → **Sensitive permissions → SMS and Call Log**:
- Core functionality: **Default SMS handler**
- Description (paste):
  > Sift is a full SMS client and must be the default SMS app. It receives, sends, stores and deletes SMS and MMS, and sorts them on the device into Personal, Transactions, OTPs and Promotions. No message ever leaves the phone; the app has no internet permission.
- **Video (required):** record the screen (Samsung: Quick panel → Screen recorder), 30–60 seconds:
  1. Fresh install → open Sift → tap **Set as default SMS app** → system dialog → choose Sift.
  2. Inbox appears with the tabs → open a chat → send an SMS.
  3. Show an OTP arriving with its notification.
  Upload to YouTube as **Unlisted** and paste the link.

### Contacts permission
If asked: *"Shows contact names and photos in conversations and lets the user search and start chats by name."*

## Step 4 — Store listing (Grow → Store presence → Main store listing)
- **App name:** Sift: SMS, OTPs & Reminders
- **Short description (80):** Smart SMS app: auto-sorted inbox, OTP copy, bill reminders, spends. No internet.
- **Full description:** see below.
- **App icon:** `sift-icon-512.png`
- **Feature graphic:** `sift-feature-graphic-1024x500.png`
- **Phone screenshots (2–8, needed from your phone):** inbox (Personal tab), OTP notification, a chat with time + SIM, Reminders, Finance Overview, Finance Accounts, Bin. Use Light *or* Dark consistently; hide real names/amounts if you like (Show balance off).
- **Category:** Communication · **Tags:** SMS, Messaging
- **Contact email:** vstechlabs.apps@gmail.com (shown publicly). Website: https://vstechlabs-apps.github.io/Sift-sms/

### Full description (paste)
```
Sift is a fast, private SMS app that keeps your inbox tidy — like SMS Organizer, and it works completely offline.

📥 AUTO-SORTED INBOX
• Personal, Transactions, OTPs, Promotions and Starred tabs
• Swipe actions, pin, archive, multi-select, mute, drafts
• Search with highlighted results
• Dual SIM: see which SIM each message came on and choose the SIM to send from

🔑 OTPs MADE EASY
• Big OTP in the notification with one-tap Copy
• Optional auto-copy, hide OTPs on the lock screen, auto-delete old OTPs
• Home-screen widget with the latest OTP

💸 FINANCE FROM YOUR BANK SMS
• Red/green debit & credit alerts
• Accounts, debit cards and credit cards with balances (hidden until you tap Show balance)
• Spending by category, monthly trend, search, CSV export
• Credit card bills and EMIs with due dates

⏰ REMINDERS
• Bill and EMI due dates, prepaid recharge expiry
• Amazon, Flipkart, Ajio deliveries with a Track button
• Train, flight and bus trips · add your own reminders

🛡️ SAFE & PRIVATE
• Scam warnings for fake KYC, electricity, parcel and traffic-challan messages
• Block senders and words (also at phone level)
• App lock with fingerprint
• Bin keeps deleted messages for 30 days
• NO internet permission — your messages never leave your phone. No ads, no tracking, no account.

✨ MORE
• Scheduled SMS, quick replies, MMS pictures
• 10 colour themes, dark mode, display density, app icon choices
• Backup & restore to a file (compatible with SMS Backup & Restore)
```
(Don't use "SMS Organizer" or "Microsoft" in the app name or icon.)

## Step 5 — Testing tracks
1. **Internal testing** (instant, up to 100 people): Testing → Internal testing → Create release → upload `app-release.aab` → release name `1.0.0` → notes *"First release"* → Save → Review → Start rollout. Add yourself as a tester, open the opt-in link, install from Play, check everything.
   - Uninstall the GitHub test build first (different signing key), then set Sift as default again.
2. **Closed testing** (required 14 days): Testing → Closed testing → create track → add the **12+ testers** (email list) → same AAB → rollout. Testers must opt in via the link and keep it installed for 14 days.
3. After 14 days: Dashboard → **Apply for production access** → answer the questions (how you tested, feedback received).
4. **Production**: create release → same/newer AAB → rollout (start with 20% if you like).

## Every update after that
- Bump `versionCode` and `versionName` in `app/build.gradle.kts` (CI already does this with each change).
- Download **sift-play-release** from the GitHub Actions run → upload the new `.aab` to the track.

## Review tips
- The SMS declaration is the usual rejection reason: the video must clearly show Sift becoming the default SMS app.
- Reviews take 1–7 days for a new app.
