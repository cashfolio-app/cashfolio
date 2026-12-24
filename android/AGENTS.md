# CashFolio (`android/`) — Engineering Guidelines & Learnings

## 1. Clean Data Models — Edit `core/girocrab-core` Directly
- **Do not hack around missing core schema with JSON blobs in `settings` or string conventions in `note`/`counterparty`** (e.g., `"⇄ AccountName"`).
- We own `core/girocrab-core` in this repository. When a feature needs relational integrity, foreign keys (`ON DELETE CASCADE` / `ON DELETE SET NULL`), or atomic transactions with `accounts`, `transactions`, or `transaction_splits`, add a proper SQLite migration step in `core/girocrab-core/src/schema.rs` and expose clean UniFFI APIs.
- Rebuild the Android `.so` and regenerate Kotlin UniFFI bindings via:
  ```bash
  scripts/build-rust-android.sh --abi arm64-v8a
  ```
- When migrating legacy data from `settings` into new SQLite tables, always include an idempotent migration in the schema step so existing vaults upgrade seamlessly without data loss.

## 2. Always Add Tests for New Features & Bug Fixes
- Every new Rust function/API or bug fix in `girocrab-core` **must** include unit tests (covering happy paths, migrations, foreign-key cascades, and regression cases).
- Run targeted `cargo test -p girocrab-core <module>` before cross-compiling for Android.

## 3. Shared UI Components & UX Consistency
- **One shared widget everywhere**: reuse `CategoryPickerDialog`, `AccountPickerDialog`, and `AccountSelectorCard` across every screen (Create, Edit, Filters, Budgets, Category Manager, Splits) — never build divergent one-off pickers.
- **Native keyboard over custom numpads**: use Android's native decimal keyboard (`KeyboardType.Decimal`) instead of custom on-screen numpads.
- **Delete confirmations everywhere**: every destructive delete action (records, accounts, categories, tags, ETF trades, positions, bank connections) must require an explicit confirmation dialog.
- **Charts & Statistics**:
  - Exclude neutral transfers (`CategoryRole.NEUTRAL` and transfer split parts) from Income, Expenses, Spending, Nature of Spending, Period Comparison, and Reports.
  - Expand split transactions into their individual parts and walk arbitrary-depth (3+ level) category hierarchies to their root.
  - Use Fritsch–Carlson monotone cubic interpolation for line plots, real aligned Y-axis ticks (`niceAxisBounds`), interactive tap/drag scrubbing, and always show the year on period/axis labels when outside the current year or spanning years.

## 4. Shared Code (`android/shared`)
- App logic and screens live in `shared/src/commonMain` and also run on iOS: no `java.*`, `android.*` or `uniffi.*` there. Use the helpers in `de.girocrab.wallet.platform`.
- The app is in English and German. Every text the user sees is `tr("English", "Deutsch")`, in natural German with "du", at the place where it is shown. Texts that are saved or compared stay English; show them with `categoryLabel`, `Category.label` or `recordLabel`.
- The core is called through `WalletCore`. Add calls in `tools/generate-wallet-core.py` and run it; never edit the generated files.
- After core changes run `scripts/build-bridge-host.sh` and `./gradlew :shared:jvmTest`.

## 5. Build, Install & Privacy Constraints
- Always build with Java 21:
  ```bash
  cd android && JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew assembleDebug --no-daemon
  ```
- Select the connected ADB device dynamically (`DEV=$(adb devices | awk '$2=="device" {print $1; exit}')`). Debug APKs are large (~168 MB due to unstripped Rust `.so`); allow up to 3–6 minutes for wireless ADB installs and do not kill early.
- **Never read `do-not-read/`**. Keep all financial data inside the encrypted SQLCipher vault (`girocrab-core`), never in plain SharedPreferences, and never send personal/portfolio data to external APIs.
