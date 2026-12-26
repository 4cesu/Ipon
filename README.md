# Ipon

A private, offline finance tracker for Android phones and tablets. *Ipon* is Filipino for savings.

**[Download the latest version](https://github.com/4cesu/Ipon/releases/latest)**

## What it does

**Track your money**
- Separate wallets such as Cash, Bank and Savings
- Log an expense and it is subtracted from the wallet automatically
- Income, transfers and repeating entries
- Monthly budgets by category, savings goals and spending reports

**Never miss a bill**
- Reminders before and on the due date
- **Mark as paid** logs the expense for you

**Keep utang clear**
- See who owes you and who you owe, with part payments and due date reminders
- Split a bill equally or by exact amounts. Only your share counts as spending
- Send a polite reminder message through any app you choose

**Easy to use**
- Fast add with undo, search and filters, home screen widget
- Light and dark mode
- Layouts for both phones and tablets

**Yours only**
- No accounts, ads or tracking. Your financial data stays on your device
- App lock with fingerprint, face or device PIN
- Backup file for switching devices, with optional password protection
- Automatic backups to a folder you choose, and CSV export for spreadsheets

The app uses the internet only to check GitHub for new versions and download them.

## Install and update

1. On your Android phone or tablet, open the [latest release](https://github.com/4cesu/Ipon/releases/latest)
   and download the `.apk` file.
2. Open it. Android asks you to allow installing from your browser, because Ipon is not on the Play Store.
3. Later versions install from inside the app: tap **Update** when Ipon says one is ready.

Requires Android 8.0 or newer.

## Switch to a new device

On the old device: **More**, **Back up now**. Move the file to the new device, install Ipon there and
choose **Restore a backup**. A forgotten backup password cannot be recovered.

## Built with

Kotlin, Jetpack Compose, Material 3 and Room. See [plan.md](plan.md) for the full design.

## Build it yourself

Needs JDK 21 and the Android SDK.

```
./gradlew testDebugUnitTest assembleDebug
```
