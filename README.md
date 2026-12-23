# Expense Ledger (Android Graduation Project)

A minimal, modular Android application built in **Kotlin** with **Material 3** and local **SQLite** storage for tracking expenses, revenue, peer-to-peer balances (To Give / To Receive), visual analytics, and automatic motivational quotes.

## Core Features

1. **Expenses Ledger**
   - Supports amounts up to **11 integer digits** (`99,999,999,999.99`) with exact `BigDecimal` math and `TEXT` decimal storage.
   - Displays **Monthly** totals by default, with a dropdown filter (**Monthly**, **Weekly**, **Yearly**, **All Time**) to inspect spending across periods, plus a date picker defaulting to the current month.
2. **Revenue Ledger**
   - Dedicated tab for incoming revenue with the same 11-digit precision and **Monthly** (default) / **Weekly** / **Yearly** / **All Time** period filter dropdown.
3. **People (To Give / To Receive) — Separate Session**
   - Track people you owe money to (**To Give**) and people who owe you money (**To Receive**) with 11-digit precision and filterable list.
   - Includes its own dedicated **Pie Chart** comparing To Give vs To Receive by both percentage and exact total amount.
4. **Analytics (formerly Pie Chart)**
   - **Expenses vs Revenue Overview** chart + exact percentage, total amount, Net Balance, and Combined Total breakdown cards.
   - **Revenue vs Expenses Growth Graph** (last item in Analytics): custom XY graph where the **X-axis** represents cumulative **Total Expenses** and the **Y-axis** represents cumulative **Total Revenue**, growing dynamically with every entry added.
5. **Distinct Top-Right Profile & 100,000 Motivational Quotes Panel**
   - **100,000 Motivational Quotes** packaged in compressed app asset shards (`assets/quotes/`) + `AndroidManifest.xml` `<meta-data>`, paired with silent automatic background internet downloads on every app access (strictly read-only for the end user).
   - **Always-Visible User Name & Profile Picture** with **8 independent top-right panel colours**, **5 main app colour themes**, **local profile photo picker**, and **18 selectable world currencies**.

---

## Pre-Built APK

- `dist/ExpenseLedger-v1.3.0.apk` (Android 7.0 / API 24+)

---

## Building from Source

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
