<div align="center">

<img src="docs/icon.svg" width="112" height="112" alt="Phone icon">

# Phone for Android

**Phone. Now on Android.**<br>
Calls, Contacts, Keypad and Search in the iOS 27 layout, a full-screen call screen over the lock screen, and blocked numbers — with the calm, familiar feel of the iPhone Phone app. Set it as your default phone app and every call runs through it.

[![Latest release](https://img.shields.io/github/v/release/shatheitguy/phone-android?style=for-the-badge&label=Download&color=ff5e7e)](https://github.com/shatheitguy/phone-android/releases/latest)
[![Website](https://img.shields.io/badge/Website-visit-8a5cff?style=for-the-badge)](https://shatheitguy.github.io/phone-android/)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-34A853?style=for-the-badge&logo=android&logoColor=white)](#-install)

![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-UI-4285F4?logo=jetpackcompose&logoColor=white)
![Default dialer](https://img.shields.io/badge/default-phone%20app-34c759)
![No ads](https://img.shields.io/badge/ads-none-lightgrey)

[Features](#-features) · [Install](#-install) · [Build](#%EF%B8%8F-build-from-source) · [Author](#-author)

</div>

---

## ✨ Features

**Every call, beautifully simple.** Designed to feel instantly familiar, built natively for Android.

### 📞 Calls that just work
_Phone is your real phone app, not a shortcut to another one._

- Becomes Android's default phone app in one tap
- Incoming calls fill the screen, even on the lock screen — or show as a banner while you use your phone
- Answer, decline or reply with a message from the screen or the notification
- Slide to answer on the lock screen, like iPhone (or use the Accept button: your choice in Settings)
- The volume buttons silence the ringer
- Emergency numbers always go straight through

### 🎙️ Call recording
_Automatic or one tap, like iPhone._

- **Record** button at the top of the call screen, with a red dot and timer while it records
- Record calls automatically: all calls, only unknown callers, or only contacts
- Recordings are saved in the phone's **Recordings/Call** folder (also in Files), and show on the call in Recents, on the contact card and in Settings ▸ Recordings, with play, share and delete
- **Clear, both sides** on a rooted phone: install `PhoneRecorder-Magisk.zip` from the release in Magisk and reboot. Phone becomes a system app that records the call itself. Keep updating Phone as usual.
- Without root, Phone records through the microphone and puts the call on speaker while recording, so the other person is heard too (Settings ▸ Call Recording ▸ Speaker While Recording). Turning recording on walks you through Recording Helper, which stops Android muting the microphone during calls (on Android 13+, first allow restricted settings in Phone's App info).

> Recording a call without the other person's consent is illegal in many places. Always tell them.

### 🔔 Contact ringtones
- Give anyone their own ringtone in **Edit ▸ Ringtone**, in Phone and Contacts

### 🎛️ The in-call screen
_Big, round, glass buttons where you expect them._

- Audio, hold and mute on top; more, end and keypad below, like iOS 27
- Touch tones from the keypad
- Bluetooth headsets, car kits and wired headphones in the audio menu
- Hold, add a call, swap and merge calls into a conference
- End or talk privately with one person in a conference
- Call timer, and the screen turns off when the phone is at your ear
- A green pill takes you back to the call from anywhere in the app

### ⭐ Calls: favorites, recents and voicemail
_The iOS 27 unified layout — or Classic tabs, if you prefer._

- Favorites as big round tiles at the top; pick the number when there are several
- Recent calls and voicemails in one list, with Missed and Voicemail filters
- Missed calls in red, and back-to-back calls grouped
- A Search tab for contacts, calls and numbers
- Switch to the Classic layout (Favorites, Recents, Contacts, Keypad, Voicemail) in Settings
- Call details: times, durations, which SIM, call back, message, block, delete
- Missed-call badge on the tab bar

### 👤 Contacts
_All your accounts, including Google, in one list._

- A–Z index you can slide along, and search by name or number
- Contact card with phones, emails, addresses, birthday and photo
- Create, edit and delete contacts, and choose which account to save to
- Share a contact as a vCard, add to Favorites, block a caller
- Show just one account's contacts
- Nextcloud contacts through DAVx5: Settings shows which address books are syncing and opens DAVx5 for you

### 🔢 Keypad and 📼 Voicemail
_Type a number or a name._

- Contact suggestions as you type, by number or by the letters on the keys
- Hold 0 for +, hold 1 for voicemail, paste a number, tap Call to bring back the last one
- Dual SIM: pick a line, or let Phone ask each time
- Visual voicemail where your carrier offers it, and Call Voicemail everywhere

### 🔒 Blocked numbers and App Lock
_Quiet when you want it._

- Blocked Contacts managed with Android's own block list, used by every app
- Lock Phone with your fingerprint, face or PIN — calls are never locked
- Updates from GitHub with a live progress ring
- Glass menus and buttons, light or dark, in your phone's accent colour

## 🤝 Part of the family

Phone sits next to [Photos](https://github.com/shatheitguy/photos-android) and [Files](https://github.com/shatheitguy/files-android): the same look, the same glass tab bar, the same App Lock and in-app updates.

## 🔒 Privacy

No accounts, no ads, no analytics. Your contacts and call history never leave your phone. Phone only uses the internet to check GitHub for new versions.

> Third-party apps can't use RCS chat features or carrier services that only the system phone app gets (such as some Wi-Fi calling settings). Those settings open in Android's own call settings.

## 📥 Install

**Up and running in a minute.**

1. **Download**: Get `Phone.apk` from the [latest release](https://github.com/shatheitguy/phone-android/releases/latest).
2. **Install**: Open the file on your phone. If Android asks, allow installing from this source.
3. **Make it your default**: Open Phone, tap **Set as Default Phone App**, then **Continue** to allow contacts, recents and calls.

> Requires **Android 10 or newer**. To switch back, choose another app under Settings › Apps › Default apps › Phone app.

## 🛠️ Build from source
You need JDK 17 and the Android SDK (platform 35).

```bash
git clone https://github.com/shatheitguy/phone-android.git
cd phone-android
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew assembleRelease
./gradlew testReleaseUnitTest
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

<details>
<summary><b>Project layout</b></summary>

```
app/src/main/java/com/phone/shatheitguy/
├── MainActivity.kt          Tabs; opens the keypad for tel: links and dial requests
├── CallActivity.kt          Incoming and ongoing call screen, over the lock screen
├── CallIntentActivity.kt    "Call this number" requests from other apps
├── AppLock.kt               App Lock with the phone's fingerprint, face or PIN
├── telecom/
│   ├── CallService.kt       InCallService: calls, audio routes, proximity screen-off
│   ├── Calls.kt             Calls Telecom gave us, caller names, hold / merge / swap
│   ├── CallNotifier.kt      Full-screen incoming call and ongoing call notifications
│   └── Dialer.kt            Placing calls, SIMs, emergency numbers, default-app role
├── data/
│   ├── PhoneLogic.kt        T9 matching, number normalising, Recents grouping (unit tested)
│   ├── Contacts.kt          Reading, editing, sharing and starring contacts
│   ├── CallLogRepo.kt       Call history and blocked numbers
│   └── PhoneStore.kt        Live contacts and recents for the screens
└── ui/
    ├── Root.kt              Navigation, first-run setup, return-to-call pill
    ├── InCall.kt            Call screen: buttons, audio menu, conference, keypad
    ├── Keypad.kt            Keypad tab and the dial pad
    ├── CallsTab.kt          Calls (favorites, recents, voicemail) and Search
    ├── Tabs.kt              Classic Favorites, Recents, Voicemail; call details
    ├── ContactsUi.kt        Contacts list, contact card, editor, picker
    ├── PhoneSettings.kt     Settings, App Lock, Blocked Contacts
    ├── Updates.kt           In-app updates
    └── Theme.kt, Components.kt, IosIcons.kt, IosPopup.kt, SlidingTabs.kt
```
</details>

## 👤 Author

**Hi, I'm Sharqan.** I build Android apps that feel as calm and polished as the ones on iPhone, with no ads, no tracking, and everything staying on your phone.

<table>
  <tr>
    <td><img src="https://github.com/shatheitguy.png" width="72" height="72" alt="Sharqan Ahamed"></td>
    <td>
      <b>Sharqan Ahamed</b><br>
      Designer and developer of Phone, Files and Photos for Android<br>
      <a href="https://github.com/shatheitguy">github.com/shatheitguy</a>
    </td>
  </tr>
</table>

If you enjoy the app, ⭐ the repo. It really helps!

---

<sub>Phone for Android is an independent project and isn't affiliated with Apple or Google. The app icon is an original design. Pictures on the website are free stock photos.</sub>
