# Lume Bank

An Android demo of a Malaysian digital bank with an AI assistant, **Solis AI**, that prepares payments and savings moves for you to confirm. Built in Kotlin for the BITP3453 Mobile Application Development course at UTeM.

*Lume* is short for lumen (light). *Solis* comes from sol (sun).

> This is a student project. There is no real bank behind it: all money, accounts, cards and payments are simulated and stored on the phone.

## Screenshots

| Launch | Welcome | Sign in | Home |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/splash.png" width="200"> | <img src="docs/screenshots/welcome.png" width="200"> | <img src="docs/screenshots/sign-in.png" width="200"> | <img src="docs/screenshots/home.png" width="200"> |

| Solis AI | Card | Insights | Profile |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/solis-ai.png" width="200"> | <img src="docs/screenshots/card.png" width="200"> | <img src="docs/screenshots/insights.png" width="200"> | <img src="docs/screenshots/profile.png" width="200"> |

## Features

**Accounts and sign-in**
- Create an account with email and password. Passwords are stored as salted hashes, never as plain text.
- "Keep me signed in", forgot password, and sign in with Google or Facebook (Firebase Authentication).
- Fingerprint or face sign-in. Turn it on in Profile, then use **Sign in with Biometrics** on the sign-in screen.

**Money**
- Home shows your balance (tap the eye to hide it), daily interest at 4.0% p.a., and recent transactions.
- Quick actions: DuitNow transfer, Scan / My QR, JomPAY bills and Instant Top-Up from another bank.
- Save Pockets with goals and progress rings.
- A receipt and a notification after every transaction.

**Solis AI**
- Ask in plain words, such as "Pay RM50 to @Amelia" or "How much did I spend this month?".
- Solis prepares the payment or pocket move, and nothing happens until you tap Confirm.

**Card**
- Virtual Visa card with Debit and PayLater (0%) modes.
- Show card details for 15 seconds, then they hide again on their own.
- Freeze the card and set a daily spending limit.

**Insights**
- A donut chart of this month's spending by category, with each category's transactions.

**Smart Services**
- Live exchange rates for MYR, plus network and battery status.
- A bill reminder that fires even when the app is closed.
- Statement sync that runs in the background only when online and the battery isn't low.

## Built with

| Area | What's used |
|---|---|
| Language and UI | Kotlin, Activities and Fragments with XML layouts, Material 3 |
| Architecture | ViewModel, LiveData, coroutines |
| Storage | SQLite (accounts and transactions), SharedPreferences (session and settings) |
| Sign-in | Firebase Authentication, Credential Manager (Google), Facebook Login, AndroidX Biometric |
| Background work | Foreground service (card-details timer), AlarmManager (bill reminder), JobScheduler (statement sync) |
| Network | Exchange rates from [open.er-api.com](https://open.er-api.com) |

Minimum Android version is 8.1 (API 27). The app targets API 37.

## Running the app

1. Open the project in Android Studio.
2. Add the two private files that are **not** in this repository:
   - `local.properties`, with your Facebook keys:
     ```properties
     facebook.appId=YOUR_FACEBOOK_APP_ID
     facebook.clientToken=YOUR_FACEBOOK_CLIENT_TOKEN
     ```
     Android Studio adds the `sdk.dir` line itself.
   - `app/google-services.json`, downloaded from your Firebase project's settings.
3. Run the `app` configuration on an emulator or phone.

To try biometric sign-in on an emulator, set a screen-lock PIN and add a fingerprint in the emulator's Settings. Then use **Extended controls (…) → Fingerprint → Touch sensor** whenever the fingerprint prompt appears.

## Tests

```powershell
./gradlew testDebugUnitTest
```

```powershell
./gradlew connectedDebugAndroidTest
```

- **Unit tests** cover the sign-in rules, password hashing, spending summaries and social sign-in messages.
- **Instrumented tests** (`StorageTest`, 24 tests) cover the SQLite and SharedPreferences storage: accounts, transactions, pockets, password reset, database upgrade and per-user card settings.

Running the instrumented tests uninstalls the app from the device afterwards, which deletes the app's data.

## Project layout

```
app/src/main/java/com/example/notekeeper/
├── data/          Models, mock data, AI intent parser
│   ├── db/        SQLite helper, user and transaction repositories, password hashing
│   └── prefs/     SharedPreferences settings
├── services/      Notifications, card timer service, bill reminder, statement sync job
├── ui/
│   ├── auth/      Welcome, sign in, create account, social and biometric sign-in
│   ├── home/      Home, pockets, payments, QR, receipts, profile
│   ├── ai/        Solis AI chat
│   ├── card/      Digital card
│   ├── insights/  Spending donut chart
│   └── services/  Smart Services screen
└── viewmodel/     BankViewModel
```

The package and some internal names (`notekeeper`, `blubank.db`) are from earlier versions of the project and are kept so existing data and tests still work.
