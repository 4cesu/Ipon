# Ipon: plan

The single source of truth for this app. If code and this file disagree, this file wins.
To change a decision, edit this file first, then the code.

Status: **`v1.0.2` released 2026-12-24 (visible update check). All phases done. Still open: a check on a real phone and tablet, and the signing key backups.**

## How to follow this plan

1. Do the phases in section 8 in order. Do not start a phase until the one before it is ticked.
2. A phase is finished only when every line of its *Done when* is true and has been checked.
3. Tick the box and update **Status** above when a phase is finished.
4. Do not add features that are not in this file. Put new ideas in section 6 and ask the user.
5. Push to GitHub when a phase is finished. Every release needs the user's OK.

## 1. What it is

An Android finance tracker for phones and tablets. "Ipon" is Filipino for savings.

**Main loop:** spend money → tap **+** → type the amount → pick a category → the wallet balance drops.

**Privacy:** no accounts, no ads, no tracking. All financial data stays on the device. The only
internet use is asking GitHub whether a newer version exists, and downloading it. No financial data
is ever sent.

## 2. Decisions

"Chosen" = the user picked it. "Proposed" = a default the user can still change.

| Topic | Decision | State |
|---|---|---|
| Name | Ipon | Chosen |
| Devices | Android phones and tablets | Chosen |
| Data | Local only, no accounts | Chosen |
| Savings | Multiple wallets, each expense subtracts from one | Chosen |
| Currency | One for the whole app, picked at first launch | Chosen |
| Money features | Income, repeating entries, category budgets, savings goals, charts | Chosen |
| Ease of use | Fast add with undo, home screen widget, search and filters | Chosen |
| Bills | Reminders before and on the due date, Mark as paid | Chosen |
| Safety | App lock, password-protected backup, auto-backup, CSV export | Chosen |
| Look | A, Banknotes (`design/mockups/home-looks.html`) | Chosen |
| App icon | Wallet with notes peeking out (`design/mockups/icons.html`, option 2) | Chosen |
| Themes | Light and dark | Chosen |
| Theme default | Follows the device, can be fixed in Settings | Proposed |
| Updates | From inside the app | Chosen |
| Release | APK on GitHub Releases. Not on the Play Store | Chosen |
| Repo | Public: `4cesu/Ipon` | Chosen |
| Licence | None. People can view the code but have no general permission to reuse it | Chosen |
| Audience | Personal project for the user and family | Chosen |
| Google developer account | Skipped for now. Ask again when the rules reach the family's country | Chosen |
| Working mode | Build all phases without stopping, push after each one. The user approved publishing `v1.0.0` once everything is finished | Chosen |
| Receipt photos | Not included | Chosen |
| Language | English | Proposed |
| Oldest Android | Android 8.0 (API 26) | Proposed |
| Utang and bill split | Version 1.1.0. Linked to wallets, not counted as spending or income | Chosen |
| App ID | `io.github.x4cesu.ipon`. Cannot change after the first release | Proposed |

## 3. Money rules

These rules are the heart of the app. Every one needs a test.

1. **Money is stored as whole numbers in the smallest unit** (centavos, cents). Never as decimals,
   which cause rounding errors. Currencies without a smaller unit, such as yen, use whole units.
2. **A balance is always calculated, never stored:**
   `starting balance + income − expenses + transfers in − transfers out`.
   Editing or deleting an entry therefore always corrects the balance.
3. **An expense or income belongs to exactly one wallet.** A transfer has two different wallets.
4. **Transfers are not spending or income.** They never appear in budgets or spending charts.
5. **Total balance** is the sum of all active wallets.
6. **Total savings** is the sum of active wallets marked as Savings.
7. A wallet may go below zero. The app warns first but does not block, because real life may differ.
8. Amounts must be above zero. Starting balances may be zero or negative.
9. Entries can be dated in the past or today, not in the future. Future items are bills or repeating entries.
10. The currency is fixed after the first entry. The app never converts between currencies.
11. Wallets and categories with history are archived, not deleted. A wallet must be empty before archiving.
12. **Monthly schedules on day 29, 30 or 31** use the last day of shorter months, then return to the
    original day. Example: 31 Jan → 28 Feb → 31 Mar.

### Utang rules (version 1.1.0)

13. **Lending and borrowing are not spending or income.** Lending lowers a wallet, borrowing raises it.
    Being repaid raises a wallet, repaying lowers it. Rule 2's balance adds these four movements.
14. What is left of an utang is always calculated: amount − payments. A payment cannot be more than what is left.
15. **I paid a shared bill:** only my share is an expense. The rest is lent. Together they equal the bill.
16. **Someone else paid for me:** no wallet changes yet. Paying them back is an expense in the chosen category.
17. An old utang from before using Ipon can be added without changing a wallet. Later payments do change one.
18. Splitting never loses a centavo. Leftover centavos go to the share of the person who paid.
19. A forgiven utang is closed and marked. The wallet does not change again.
20. Utang is shown apart from Total balance: "Owed to me" and "I owe". It is never added to it.

## 4. Features in version 1

### 4.1 First launch
1. Choose **Start fresh** or **Restore a backup**.
2. Pick a currency. The device's region is suggested.
3. Add wallets with starting balances. Cash and Savings are suggested, and both can be changed.

Notification permission is requested when the first bill is added, not at launch.

### 4.2 Home
- Total balance and total savings at the top, with an eye button to hide amounts.
- Wallet cards.
- This month: money in, money out.
- Bills that are overdue or due in the next 7 days, each with **Mark as paid**.
- Budgets that are close to or over the limit.
- The latest 5 entries.
- A large **+** button.

### 4.3 Wallets
- Name, icon, colour, starting balance, and type: Spending or Savings.
- Move money between wallets with **Transfer**.
- **Fix balance:** type the real amount, and the app changes the starting balance by the difference.
  This never creates a fake expense.

### 4.4 Fast add and undo
- **+** opens straight to a number pad. Expense is selected by default. Income and Transfer are one tap away.
- Remembers the last used wallet and shows recent categories first.
- Date defaults to today. The note is optional.
- Normal expense: amount, category, Save.
- After saving or deleting, **Undo** is offered for at least 5 seconds.

### 4.5 Categories
- Starter set: Food, Transport, Bills, Groceries, Shopping, Health, Fun, Education, Other.
- Income starter set: Salary, Allowance, Gift, Other income.
- Add, rename, recolour, change icon, archive.

### 4.6 Repeating entries
- For money that moves **by itself**, such as salary or an automatic subscription.
- Daily, weekly, monthly or yearly, with an optional end date.
- Added on the scheduled date. If the phone was off, missed entries are added at the next chance,
  dated correctly.
- The same occurrence can never be added twice.
- Can be paused. Changes affect future entries only.
- The form explains the difference from bills so nothing gets counted twice.

### 4.7 Bills and reminders
- For things the user **pays by hand**. Nothing is subtracted until it is marked as paid.
- Name, amount (fixed, or "changes each time"), wallet, category, due date, one-time or repeating.
- Reminders: any of 7, 3 and 1 days before, and on the due date. Default: 3 days, 1 day and due date, at 9:00.
- An unpaid bill also reminds once a day for 3 days after the due date, then shows as overdue in the app.
- Notification buttons: **Mark as paid** and **Remind me tomorrow**.
- **Mark as paid** logs the expense, subtracts it from the wallet, stops that bill's reminders and
  moves to the next due date, all in one step.
  - Fixed amount: works directly from the notification.
  - Changing amount: opens the app to type the amount.
- One due date can only be paid once, even if the button is tapped twice.
- Undoing or deleting the payment makes the bill unpaid again.
- Reminders are created on the device and work offline. They may arrive some minutes late because
  Android saves battery. The special exact-alarm permission is not needed.
- Reminders are set again after a restart, app update, clock change, time zone change or restore.
- If notifications are blocked, the Bills screen says so and links to the setting.
- Lock-screen notifications hide the bill name and amount.

### 4.8 Budgets
- One optional monthly limit per category. A month is a calendar month.
- Progress bar with the amount left. Warning at 80% and at 100%, as a notification, once each per month.
- Unused budget does not carry over.

### 4.9 Savings goals
- Target amount, optional target date.
- **Each goal is tied to one Savings wallet, and each wallet has at most one goal.** Progress is that
  wallet's balance, so it can never disagree with the real money.
- Creating a goal can create its wallet too.
- With a target date, shows how much to save per month.

### 4.10 History, search and filters
- Entries grouped by day, newest first, loaded in pages.
- Search by note or category name. Filter by date range, wallet, category, type and amount range.
- Shows totals for the filtered result. Tap to edit, swipe to delete with undo.

### 4.11 Charts and reports
- Spending by category for a chosen month.
- Money in and out for the last 6 months.
- This month compared with last month, up to the same day.
- Every chart also shows its numbers as text. Colour is never the only signal.

### 4.12 Home screen widget
- Total balance and a **+** button that opens the add screen.
- The balance is hidden by default. It can be shown in Settings.
- Updates after every change.

### 4.13 App lock
- Off by default. Uses fingerprint, face or the device PIN. Ipon has no PIN of its own.
- Locks on launch and after 1 minute in the background.
- When on: hides the app preview in Recents, blocks screenshots, hides the widget balance, and
  requires unlocking before **Mark as paid** works from a notification.
- If the device's screen lock is removed, the app lock is turned off and the user is told.
- This stops people who are holding the phone. It is not extra encryption of the database, which
  relies on Android's own storage protection.

### 4.14 Backup, restore and export
**Backup file** (`Ipon-2026-12-23.ipon`), for switching devices:
- Contains everything: wallets, entries, bills, budgets, goals, categories and settings.
- Password is optional but recommended. The screen clearly says a forgotten password cannot be recovered.
- Saved with Android's file picker, or shared to another app.

**Restore:**
- Checks the whole file first, then shows what is inside and its date.
- Replaces everything after confirmation. It does not merge.
- The current data is saved as a safety copy first. If anything fails, the current data is untouched.
- A backup from a newer app version is refused with a message to update.
- App lock and the auto-backup folder must be set up again on the new device.

**Auto-backup:**
- Off by default. The user picks a folder, daily or weekly, and an optional password.
- Keeps the newest 5 automatic backups. It never deletes other files.
- Shows the last successful backup. A failure is shown in the app and as a notification.
- Settings explains that a folder on the same phone does not help if the phone is lost.

**CSV export:** entries only, for Excel or Google Sheets. Not usable for restore, not password-protected.

### 4.15 In-app updates
1. On opening, at most once every 12 hours, the app asks GitHub for the latest release.
   Settings also has **Check for updates**. It shows a spinner for at least a second, then the result and time.
2. If there is a newer version, a card shows the version and what changed, with **Update** and **Later**.
3. **Update** downloads the APK inside the app with a progress bar. The user never visits GitHub.
4. Before installing, the app checks the file's SHA-256, app ID, higher version and same signing key.
   Any mismatch: delete the file and explain.
5. Android asks the user to confirm. The first time, it also asks to allow installs from Ipon.
   Android controls these prompts, so updates cannot be counted on to be silent.
6. Data is kept. The app never forces an update, and works normally if GitHub is unreachable.

**This must be in the very first release.** A version without it can never update itself.

### 4.16 Settings
Theme (device, light, dark), wallets, categories, reminder time, app lock, widget balance, backup and
restore, auto-backup, CSV export, updates, about, and **Delete all data** (asks for confirmation).

### 4.17 Phones and tablets
- **Phone:** bottom bar with Home, History, Bills, Reports and More.
- **Tablet:** side bar instead. History and Bills show the list and details side by side. Home uses columns.
- Works in portrait, landscape and split screen. Rotating never loses what is being typed.

### 4.18 Utang and bill split (version 1.1.0)
- **People:** name only, no contacts permission. Each person shows one net amount and full history.
- **Utang:** who, direction, amount, wallet, date, optional due date and note. Partial payments with undo.
- **Bill split:** total, who paid, who joined, equal shares or exact amounts. Shows the check before saving.
- **Reminders:** on the due date, through the same system as bills.
- **Polite message:** ready text such as "Hi Ana, paalala lang sa ₱250 for lunch. Salamat!" The user edits
  it and picks the app to send it. Ipon never sends anything itself.
- **Extras:** change a name, forgive what is left, "they paid for something for me", utang from before Ipon,
  and one tap to undo a split or a payment.
- Included in backup, app lock, search and CSV export. Backups from 1.0 still restore.

## 5. How it is built

| Part | Choice |
|---|---|
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Tablet layouts | Own layouts that switch at 700 dp wide, as designed in `design/design.md`. No extra library |
| Database | Room |
| Settings | DataStore |
| Bill reminders | AlarmManager `setAndAllowWhileIdle`, plus a restart receiver |
| Auto-backup, repeating entries | WorkManager daily job. Repeating entries are also checked on app start |
| App lock | AndroidX Biometric |
| Backup format | Versioned JSON with kotlinx.serialization |
| Backup password | Android's built-in crypto: PBKDF2-HMAC-SHA256 (600,000 rounds, random salt), AES-256-GCM |
| Saved auto-backup password | Encrypted with an Android Keystore key |
| Widget | Android RemoteViews. No extra library |
| Charts | Drawn with Compose Canvas. No extra library |
| Updates | GitHub Releases API and Android PackageInstaller. Adapt HydroPal's `update` package |

**Starting versions:** the set already used in HydroPal: Gradle 9.4.1, AGP 9.2.1, Kotlin 2.2.10,
Compose BOM 2025.10.01, Room 2.8.5, DataStore 1.3.0, compile and target SDK 36, Java 17 bytecode.
Libraries HydroPal does not have are chosen and locked in Phase 2. Record any change here.

**One app module**, with these packages: `data` (Room, repositories), `domain` (money, schedule and
budget rules in plain Kotlin), `backup`, `bills`, `update`, `widget`, `lock`, `ui` (one folder per screen).

### Tables

| Table | Main fields |
|---|---|
| `wallet` | name, type, icon, colour, starting balance, archived |
| `category` | name, expense or income, icon, colour, archived |
| `entry` | type, amount, wallet, destination wallet, category, date, note, created time, repeating rule, scheduled date |
| `repeating_rule` | entry details, schedule, start day, end date, next date, paused |
| `bill` | name, amount or "changes", wallet, category, schedule, start day, next due date, reminder days, snoozed until, active |
| `bill_payment` | bill, due date, entry |
| `budget` | category, monthly limit |
| `goal` | wallet, target amount, target date |

Duplicate protection is enforced by the database: unique (`repeating_rule`, scheduled date),
(`bill`, due date), one budget per category and one goal per wallet.
Database upgrades use tested migrations. Never wipe data on update.

**Permissions:** notifications, run after restart, internet, install updates and biometric, plus any
minor ones the libraries above add themselves. Nothing else.
Android's cloud backup is turned off, so financial data does not leave the device unnoticed.

**Outside input is never trusted:** backup files have a size limit and are fully checked before use.
CSV text starting with `=`, `+`, `-` or `@` is made safe so spreadsheets do not run it as a formula.

## 6. Not in version 1

Receipt photos, bank connections, cloud sync, accounts, multiple currencies, shared wallets,
merging backups, Play Store release, iOS, ads.

## 7. Releases and signing

- Version tags like `v1.0.0`. File name `Ipon-1.0.0.apk`. The release notes appear in the app.
- The version code goes up by at least 1 every release.
- **The signing key is the most important file.** If it is lost, existing users can never update and
  must uninstall. It stays outside the repo. The user keeps two backups, plus the password.
- Releases are built and uploaded from this PC. Each release needs the user's OK.
- `.gitignore` blocks keys, passwords, backups, `local.properties` and build output.
- Commits use GitHub's private no-reply email, because the repo is public.

### Google's new install rules

Google is starting to require that apps on certified Android devices come from a registered developer,
even outside the Play Store. Protections began on 30 September 2026 in Brazil, Indonesia, Singapore
and Thailand, and Google says they will expand globally in 2027.

| Option | Cost | Effect |
|---|---|---|
| Limited account | Free | Up to 50 devices, each one authorised by its user. No government ID, but needs a payments profile with legal name and address |
| Full account | Reported $25 once, plus ID | No 50-device limit |
| No account | Free | Where the rules apply, users must go through Android's longer "advanced flow" to install |

Google also has a registration route for open-source apps. It has not been evaluated for Ipon yet.

**Skipped for now**, because Ipon is a personal project for the user and family. The free limited
account would fit that audience. Re-check the rules before they reach the family's country, and test in-app updates under them.

## 8. Phases

- [x] **Phase 0: Plan.** Features, folder, plan, README and public repo.
- [x] **Phase 1: Mock-ups.** HTML screens for Home, Add, History, Bills, Reports and Settings in
      `design/mockups/`. Phone and tablet, light and dark. Offer 3 looks for Home first, then do the rest
      in the chosen one. Record colours, fonts, spacing and icon in `design/design.md`.
      The user approved the look and icon, and chose to have the other screens follow it without a
      separate approval.
      *Done when:* all six screens exist in the chosen look and `design/design.md` is written.
- [x] **Phase 2: Project setup.** Project, themes, adaptive navigation with empty screens, test setup.
      *Done when:* it opens on phone and tablet emulators in light and dark, and tests run.
- [x] **Phase 3: Money core.** Database, section 3 rules, first launch, wallets, categories, fast add,
      transfers, undo, basic Home and History.
      *Done when:* every section 3 rule that applies has a passing test, and adding, editing, deleting
      and undoing an expense gives the right balance on the emulator.
- [x] **Phase 4: Bills and repeating entries.** Schedules, reminders, Mark as paid, catch-up.
      *Done when:* reminders arrive with the app closed and after a restart, a double tap pays once,
      and month-end and missed-date tests pass.
- [x] **Phase 5: Budgets, goals, search and reports.**
      *Done when:* chart, budget and filter totals match hand-calculated test data, and History stays
      smooth with 10,000 entries.
- [x] **Phase 6: Backup and export.** Backup, restore, password, auto-backup, CSV.
      *Done when:* a phone backup restores identically on a tablet emulator, and wrong passwords,
      damaged files and interrupted restores leave current data untouched.
- [x] **Phase 7: App lock and widget.**
      *Done when:* no amount is visible in Recents, on the widget or on the lock screen while the lock is on.
- [x] **Phase 8: In-app updates.**
      *Done when:* an older version updates itself to a newer one with data kept, and a tampered file,
      a wrong key and an older version are all refused.
- [x] **Phase 9: Polish and release.** Accessibility, large text, rotation, code and security review,
      developer account decision, signing key and backups, test on a real phone and tablet.
      *Done when:* the user approves and `v1.0.0` is on GitHub Releases.

- [x] **Phase 10: Utang and bill split (1.1.0).** New tables `person`, `utang` and `utang_payment`, with a tested
      migration. Mock-up first, in the existing Banknotes look.
      *Done when:* rules 13 to 20 have passing tests, a 1.0 database and a 1.0 backup both open with the same
      balances, and `v1.1.0` is on GitHub Releases and installs through the in-app updater.

## 9. Quality bar

- Tests are written before the code for `domain`, `backup`, `bills` and `update`. At least 80% of
  that code is covered.
- Every phase is checked on both a phone and a tablet emulator, in light and dark.
- Tap targets are at least 48 dp. Text stays readable at 200% font size. Works with TalkBack.
- Errors are explained in plain words. Nothing fails silently.
- No secrets, real financial data or personal details in the repo.

## 10. Needs the user

| When | What |
|---|---|
| Before release | Object to any "Proposed" row in section 2 |
| Now | Store two backups of the signing key folder, and try the app on a real phone and tablet |
| Later | Choose the developer account |

## 11. Sources

Checked 2026-12-23.
- [Android developer verification](https://developer.android.com/developer-verification)
- [Limited distribution accounts](https://developer.android.com/developer-verification/guides/limited-distribution)
- [Alarms](https://developer.android.com/develop/background-work/services/alarms)
- [Adaptive layouts](https://developer.android.com/develop/adaptive-apps/guides/canonical-layouts)
- The full account's $25 fee comes from [news coverage](https://blog.ostorlab.co/android-requires-developer-verification-starting-from-2026.html), not from Google's page. Confirm before paying.
