# Expense Ledger (Android Graduation Project)

A minimal, modular Android application built in **Kotlin** with **Material 3** and local **SQLite** storage for tracking expenses, tracking revenue, and comparing both visually via a pie chart.

## Core Features

1. **Expenses Ledger (Portion 1)**
   - Add, edit, and delete expense entries with title, category, optional note, and date.
   - Supports amounts up to **11 integer digits** (up to `99,999,999,999.99`) using exact `BigDecimal` arithmetic and `TEXT` decimal storage in SQLite—no floating-point drift or scientific notation.
2. **Revenue Ledger (Portion 2)**
   - Track incoming revenue sources with categories, notes, and the same 11-digit precision.
3. **Pie Chart Summary (Portion 3)**
   - Minimal custom Canvas `PieChartView` (zero third-party chart dependencies).
   - Displays **Total Expenses** and **Total Revenue** on the basis of **both percentage (`%`) and exact total amount**, alongside **Net Balance** and **Combined Total**.
4. **Profile & Appearance (v1.1)**
   - **5 Minimal Colour Themes**: Slate Minimal (Default), Ocean Blue, Emerald Green, Warm Amber, and Dark Minimal.
   - **Local Profile Picture Picker**: Select any image from local device storage/gallery via Android's system picker (no runtime storage permissions needed), automatically center-cropped into a circle and shown in both the Profile dialog and the top toolbar.
   - **Currency Selector**: Choose from 18 built-in world currencies (`INR ₹`, `USD $`, `EUR €`, `GBP £`, `AED`, `SAR`, `AUD`, `CAD`, `SGD`, `JPY`, `CNY`, `CHF`, `MYR`, `BDT`, `PKR`, `NPR`, `LKR`, `ZAR`)—instantly updating all ledgers and pie chart totals.

---

## Pre-Built APK

- `dist/ExpenseLedger-v1.1.apk` (also copied to `dist/ExpenseLedger-latest.apk` and `app/build/outputs/apk/debug/app-debug.apk`)

To install on an Android device (Android 7.0 / API 24+):
1. Copy `ExpenseLedger-v1.1.apk` to your Android device.
2. Tap the `.apk` file and allow **Install unknown apps** if prompted.

---

## Quick Customization Guide

- **Add/Edit Colour Themes**: Edit `app/src/main/res/values/colors.xml`, `app/src/main/res/values/themes.xml`, `ThemeOption` in `AppConfig.kt`, and `ThemeManager.kt`.
- **Add/Edit Currencies & Categories**: Edit `SUPPORTED_CURRENCIES`, `EXPENSE_CATEGORIES`, and `REVENUE_CATEGORIES` in `app/src/main/java/com/graduation/expenseledger/config/AppConfig.kt`.
- **Digit Limit**: Change `MAX_INTEGER_DIGITS` and `MAX_ENTRY_AMOUNT` in `AppConfig.kt`.
- **Extend to Multi-User Profile Generation**: `LedgerDatabaseHelper` (schema v2) already stores `user_profiles` (`display_name`, `email`, `currency_code`, `currency_symbol`, `theme_key`, `avatar_path`) and links every `ledger_entries` row via `user_id`.

---

## Building from Source

Open the `ExpenseLedger` folder in **Android Studio**, or build from the terminal:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
