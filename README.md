# Gastos — Household finance app for Android

An Android app that **records expenses automatically** by reading bank notifications, and helps a household manage cash, shared savings envelopes and budgets — all stored locally on the phone.

> 🇲🇽 **Resumen:** app Android que registra gastos sola leyendo las notificaciones del banco (Nu México). Maneja efectivo (cartera y casa) con cuadre por notificación, apartados compartidos en pareja, presupuestos con alertas, pagos a meses, etiquetas y respaldos. Hecha con Kotlin, Jetpack Compose y Room.

## Why

Most expense trackers fail because you have to type every purchase. This app removes that step:
card purchases are captured from the bank's push notification, and cash — which leaves no digital trace — is handled by **reconciling the wallet** ("how much cash do you have now?") instead of logging every coin.

## Features

- **Automatic capture** — a `NotificationListenerService` parses bank purchase notifications (merchant, amount, card) and stores them, ignoring duplicates and promotional notifications.
- **Learns from you** — once you categorize or rename a merchant, every past and future purchase from it follows. Merchant names are normalized so changing reference numbers (`STEAMGAMES.COM 4259522`) still match.
- **Installments** — purchases flagged by the bank as *"a meses"* can be split into monthly payments; every chart and total counts only the monthly charge.
- **Cash accounts** — *Wallet* and *Home* balances, transfers between them, and **reconciliation from the notification itself**: the app asks at configurable times how much cash you have and logs the difference as unrecorded spending.
- **Shared envelopes** — goals like "Groceries: $15,000/month, I pay 70%", with your weekly share calculated automatically.
- **Budgets & alerts** — per-category and monthly budgets with notifications at 80% / 100%, plus a "every $1,000 spent" milestone alert.
- **Insights** — month carousel, weekly bar chart, category breakdown, subscription detection, search and tag filters.
- **Cards** — auto-registered from notifications; several card numbers can be merged into one card with its own available balance.
- **Backups** — CSV export (Excel-friendly), full JSON backup/restore and a daily automatic backup to a folder of your choice.

## Tech stack

| Area | Tools |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 (custom dark & light themes, hand-drawn line icons) |
| Data | Room (SQLite) with versioned migrations (v1 → v7) and no data loss |
| Background work | `NotificationListenerService`, WorkManager, AlarmManager, `BroadcastReceiver` with inline notification replies (`RemoteInput`) |
| Android APIs | Storage Access Framework, notification channels, runtime permissions |
| Testing | JUnit unit tests for parsing, merchant normalization, installments and cash balances |
| Next | Firebase (Auth + Firestore) to sync a household between two phones |

## Architecture

```
service/   NotificationListener → parser → repository   (capture)
           BudgetAlerts, CashReminders                   (notifications)
parser/    NuParser                                      (bank text → purchase)
data/      Room entities, DAOs, migrations, repository,
           backup service, pure domain functions         (installments, balances)
ui/        Compose screens, bottom sheets, charts, theme
```

Business rules that matter (balances, installment splitting, merchant keys) live in **pure Kotlin functions** in `data/`, so they are unit-tested without an emulator.

## Build

Requirements: Android Studio (or the Android SDK) and JDK 21.

```bash
./gradlew testDebugUnitTest   # run the tests
./gradlew assembleDebug       # build the APK
```

The notification parser currently supports **Nu México** purchase notifications. The app needs the *notification access* permission to capture purchases.

## Privacy

All data stays on the device. Nothing is sent to any server; backups are written only where you choose.
