# Google Play release checklist

## 1. SMS permissions declaration (mandatory)
Play restricts `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`.
In Play Console → **App content → Sensitive permissions → SMS and Call Log**:

- **Core functionality:** *Default SMS handler*.
- The app must prompt to become the default handler **before** using these permissions. Sift already does this: onboarding blocks all features until the role is granted.
- Upload a short **video** showing: first launch → "Set as default SMS app" → system dialog → inbox. Reviewers reject declarations that don't show this.
- Description to paste: *"Sift is a full SMS client (default SMS handler). It receives, sends, stores and deletes SMS/MMS, and sorts them into Personal, Transactions, OTPs and Promotions on-device."*

## 2. Privacy policy (mandatory)
Host `PRIVACY.md` at a public URL (GitHub Pages works) and add it in Console.

## 3. Data safety form
- Data collected: **None**
- Data shared: **None**
- This is truthful because the app has no INTERNET permission; nothing can leave the device.

## 4. Store listing
- Don't use "SMS Organizer" or "Microsoft" in the name or icon; trademark complaints get apps pulled. Use your own name (default: **Sift**).
- It's fine to write "Alternative to SMS Organizer" in the description.

## 5. Technical
- `targetSdk` must meet Play's current minimum. It is set to 36; bump it if Console warns.
- Upload an **.aab**, enrol in Play App Signing.
- Start with **Internal testing**, then Closed testing. Personal developer accounts created after Nov 2023 need 12 testers for 14 days before production.

## 6. Before submitting, test on
- A dual-SIM phone (Jio + Airtel/VI)
- Android 10, 13 and 15/16
- Samsung (One UI handles SMS threads slightly differently) and one Pixel/stock device
