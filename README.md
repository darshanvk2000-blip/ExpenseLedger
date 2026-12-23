# Expense Ledger (Android Graduation Project)

A minimal, modular Android application built in **Kotlin** with **Material 3** and local **SQLite** storage for tracking expenses, revenue, peer-to-peer balances (with registered contacts and settlement), cashflow diagnostics, and automatic motivational quotes.

## Core Features

1. **Expenses & Revenue Ledgers + System Camera Bill Scanner**
   - Supports up to **11 integer digits** (`99,999,999,999.99`) using exact `BigDecimal` math.
   - Displays **Monthly** totals by default with a **Period** dropdown (**Monthly**, **Weekly**, **Yearly**, **All Time**) and date picker.
   - Bottom-right **Camera icon inside the Add Expense / Add Revenue dialog** launches the system camera, runs offline on-device ML Kit OCR on any captured bill, auto-fills merchant title, category, and total amount, and attaches the bill photo thumbnail.
2. **People (Get vs Give) — Registered Contacts & One-Tap Settle**
   - Register people once (`+ Register`), tap any registered person to view their scoped balance & pie chart, and add To Give / To Receive entries directly under them without re-typing their name.
   - Keeps the active **Get vs Give Pie Chart** live alongside a clear **Net Balance** summary (`You'll receive` / `You owe` / `All settled up`).
   - One-tap compact **Settle** button (with confirmation prompt) on every active People entry, plus **Hold & Drag-to-Delete** (long-press any registered person's name to reveal the bottom-left delete logo and drop to delete) and **Delete User** in Profile—both protected by **Two-Step Verification** (warning + 6-digit security code).
3. **Analytics & Monthly Cashflow Diagnostics**
   - **Expenses vs Revenue** overview pie chart + percentage, exact total amount, Net Balance, and Combined Total.
   - **Monthly Cashflow** grouped bar chart (last 6 months of Revenue vs Expenses) highlighting overspent/deficit months in red, paired with automated diagnostic insights (**Deficit / Burn Rate**, **Biggest Expense Drain Category**, and **Worst Overspent Month**) so users immediately spot what went wrong.
4. **Opening App Logo Splash, Custom Animations & 100,000 Silent Quotes**
   - Opens with the **Expense Ledger app logo** (`SplashActivity` + Android 12+ SplashScreen theme) and smooth spring-scale transition into the main app.
   - Custom animations throughout: animated Pie Chart sweeps, rising Monthly Cashflow bars, smooth tab slide-fade transitions, staggered card entrances, FAB spring-in, and smooth quote cross-fade.
   - Clean, short header with an empty top-left corner and a distinct, independently coloured top-right panel showing a compact read-only motivational quote and circular profile avatar (tap avatar to view your Display Name and customize profile photo, currency, app theme, and top-right panel colour).
   - 100,000 packaged motivational quotes (`assets/quotes/`) + silent automatic background internet downloads on every app access.

---

## Pre-Built APK

- `dist/ExpenseLedger-v1.7.0.apk` (Android 7.0 / API 24+)

---

## Building from Source

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
