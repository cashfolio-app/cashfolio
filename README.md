# CashFolio

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/featureGraphic.png" alt="CashFolio" width="760" />
</p>

An open-source Android app for tracking bank accounts, budgets, and ETF/stock portfolios locally on your phone.

Everything is stored in an encrypted SQLCipher database (`AES-256`) on the device. There is no cloud account, no backend server, no analytics, and no ads. The UI is written in Kotlin/Jetpack Compose (`android/`) on top of a Rust core (`core/girocrab-core/`, based on [girocrab-core](https://github.com/GiroCrab/GiroCrab)).

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1-Dashboard.png" alt="Dashboard" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2-Statistics.png" alt="Statistics" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3-BudgetAnalysis.png" alt="Budget Analysis" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-Planning.png" alt="Planning" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5-Portfolio.png" alt="ETF Portfolio" width="18%" />
</p>

## Features

- **Local encrypted vault**: All accounts, transactions, splits, budgets, and holdings stay in a local SQLCipher database protected by passphrase or biometrics.
- **Direct bank sync**: Fetches new bookings by itself, morning, noon and evening. Connects directly from your device to German and European banks via FinTS 3.0 / HBCI or Enable Banking (PSD2), or works completely offline for manual accounts.
- **Budgets and statistics**: Recurring budgets with pacing and forecasts, plus three clear views: what you spend, what comes in and goes out, and what you own and owe.
- **Portfolio tracking**: Track stocks and ETFs with daily historical EUR valuation using public ISIN/ticker lookups (Yahoo Finance / OpenFIGI).
- **Daily workflow**: Split transactions, transfers, custom categories, labels, local auto-categorization, encrypted backups (on Android also daily to a folder of your choice, such as Nextcloud), and import from Wallet by BudgetBakers (CSV or one-time API token). CashFolio is independent and not affiliated with BudgetBakers.

## Building from Source

Requirements: JDK 21, Android SDK (API 35) + NDK, Rust toolchain, and `cargo-ndk`.

1. Build the Rust core and UniFFI bindings:

```bash
scripts/build-rust-android.sh --abi arm64-v8a --abi armeabi-v7a
```

FinTS 3.0 requires a registered DK Product ID (`FINTS_PRODUCT_ID=...`) at build time. Without it, the app still builds and runs with offline accounts, CSV/API imports, PSD2 sync, budgets, stats, and portfolio tracking.

2. Build the Android app:

```bash
cd android
./gradlew assembleRelease   # or bundleRelease for an .aab
```

To regenerate the store screenshots locally (runs on JVM via Robolectric, no emulator needed):

```bash
./scripts/generate-screenshots.sh
```

See [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) for signing and release steps.

## Privacy

CashFolio collects no user data. Details on local storage and user-triggered network requests are in [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## License

Licensed under [GPL-3.0-or-later](LICENSE). Built on [girocrab-core](https://github.com/GiroCrab/GiroCrab); third-party notices are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
