# Expense Ledger (Android Graduation Project)

A minimal, modular Android application built in **Kotlin** with **Material 3** and local **SQLite** storage for tracking expenses, tracking revenue, comparing both visually via a pie chart, and greeting the user with motivational quotes.

## Core Features

1. **Expenses Ledger (Portion 1)**
   - Add, edit, and delete expense entries with title, category, optional note, and date.
   - Supports amounts up to **11 integer digits** (up to `99,999,999,999.99`) using exact `BigDecimal` arithmetic and `TEXT` decimal storage in SQLite—no floating-point drift or scientific notation.
2. **Revenue Ledger (Portion 2)**
   - Track incoming revenue sources with categories, notes, and the same 11-digit precision.
3. **Pie Chart Summary (Portion 3)**
   - Minimal custom Canvas `PieChartView` (zero third-party chart dependencies).
   - Displays **Total Expenses** and **Total Revenue** on the basis of **both percentage (`%`) and exact total amount**, alongside **Net Balance** and **Combined Total**.
4. **Distinct Top-Right Profile & 100,000 Motivational Quotes Panel (v1.2)**
   - **100,000 Motivational Quotes Packaged in App Metadata & Assets**: Downloaded from public internet quote datasets (`asuender/motivational-quotes` and `jstet/quotes-500k`) via `scripts/fetch_quotes_dataset.py`, compressed into 100 fast-access GZIP shards (`assets/quotes/chunk_00.tsv.gz`..`chunk_99.tsv.gz` + `metadata.json`), registered in `AndroidManifest.xml` `<meta-data>`, and paired with live internet quote syncing into SQLite.
   - **Automatic & Silent Backend Refresh**: Whenever the user opens or returns to the app, the backend silently downloads fresh quotes from the internet (and seamlessly falls back to the 100,000 packaged archive when offline). The top-right quote is strictly read-only—no refresh buttons, dialogs, or sync controls are exposed to the end user.
   - **Always-Visible User Name & Profile Picture**: Shows the user's display name alongside their circular profile picture in the same distinct top-right panel.
   - **Independent Panel Colours**: Style the top-right profile/quote portion independently from the rest of the app with 8 curated palettes (`Indigo Soft`, `Midnight Navy`, `Teal Fresh`, `Rose Blush`, `Warm Gold`, `Royal Plum`, `Forest Deep`, `Crimson Dark`).
5. **Profile, Currency & App Theme Customization (v1.1)**
   - **5 Minimal App Colour Themes**: Slate Minimal (Default), Ocean Blue, Emerald Green, Warm Amber, and Dark Minimal.
   - **Local Profile Picture Picker**: Pick any image from local storage/gallery without runtime permissions.
   - **18 Built-in World Currencies**: Instantly switch currency across all ledgers and pie chart totals.

---

## Pre-Built APK

- `dist/ExpenseLedger-v1.2.1.apk` (Android 7.0 / API 24+)

To install on an Android device:
1. Download `dist/ExpenseLedger-v1.2.1.apk` to your Android phone.
2. Tap the `.apk` file and allow **Install unknown apps** if prompted.

---

## Building & Refreshing the 100,000 Quotes Bundle

```bash
# Optional: re-download and re-package 100,000 quotes from the internet
python3 scripts/fetch_quotes_dataset.py

# Run unit tests and build debug APK
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
