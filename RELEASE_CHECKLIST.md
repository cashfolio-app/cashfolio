# CashFolio Release Checklist

Step-by-step checklist for signing, building, and publishing **CashFolio** (`de.cashfolio.app`) to **Google Play** and **GitHub Releases / IzzyOnDroid**.

---

## 1. Release Upload Keystore & Signing Config

- [ ] **Generate the release upload keystore** (one-time setup — back up the `.jks` file and passwords in a secure password manager; never commit them to git):
  ```bash
  keytool -genkeypair -v \
    -keystore cashfolio-upload.jks \
    -alias cashfolio \
    -keyalg RSA \
    -keysize 4096 \
    -validity 10000 \
    -dname "CN=CashFolio, OU=Mobile, O=CashFolio, C=DE"
  ```
- [ ] **Create `android/keystore.properties`** (ensure `keystore.properties` and `*.jks` are gitignored before committing anything):
  ```properties
  storeFile=/absolute/path/to/cashfolio-upload.jks
  storePassword=YOUR_STORE_PASSWORD
  keyAlias=cashfolio
  keyPassword=YOUR_KEY_PASSWORD
  ```
- [ ] Verify `git status` does **not** show `keystore.properties`, `*.jks`, or any secret files.

---

## 2. Build Multi-ABI Release Rust Core (`libgirocrab_core.so`)

- [ ] Ensure `ANDROID_NDK_HOME` is set and `cargo-ndk` is installed.
- [ ] Export your registered DK FinTS 3.0 Product ID (never commit it to git) and compile `libgirocrab_core.so` in release mode for both **`arm64-v8a`** and **`armeabi-v7a`**, plus regenerate UniFFI Kotlin bindings:
  ```bash
  FINTS_PRODUCT_ID="YOUR_FINTS_PRODUCT_ID" \
    scripts/build-rust-android.sh \
    --abi arm64-v8a \
    --abi armeabi-v7a
  ```
- [ ] Verify both native libraries and UniFFI bindings are present and stripped:
  ```bash
  scripts/build-rust-android.sh --check --abi arm64-v8a --abi armeabi-v7a
  ```
- [ ] Choose the next version, the same for Android and iOS. The tag sets it: `v1.1.0` releases both, `ios-v1.1.0-2` uploads another iOS build of 1.1.0. Build numbers are set automatically.

---

## 3. Build Release Artifacts (`.aab` & `.apk`)

Run from `android/` (using JDK 21 if your system default is JDK 25+):

- [ ] **Google Play App Bundle (`.aab`)**:
  ```bash
  cd android
  JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew bundleRelease --no-daemon
  ```
  Output: `android/app/build/outputs/bundle/release/app-release.aab`

- [ ] **Release APK (`.apk` for GitHub Releases / IzzyOnDroid)**:
  ```bash
  cd android
  JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew assembleRelease --no-daemon
  ```
  Output: `android/app/build/outputs/apk/release/app-release.apk`

- [ ] **Verify signatures** on the release artifacts:
  ```bash
  apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
  jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab
  ```
- [ ] **Smoke-test** the signed release build on a physical Android device:
  - Create & unlock a new vault (passphrase + biometrics)
  - Verify FinTS 3.0 / Enable Banking bank connection flow
  - Verify ETF/Stock quote refresh
  - Verify BudgetBakers CSV / API migration
  - Verify Backup & Restore

---

## 4. Google Play Console Setup & Submission

- [ ] **App Details & Store Listing**:
  - Application ID: `de.cashfolio.app`
  - **App Icon**: `512 × 512` PNG (32-bit, with alpha, max 1 MB)
  - **Feature Graphic**: `1024 × 500` PNG or JPEG (no transparency)
  - **Phone Screenshots**: At least 2 (recommended 6–8) showcasing Dashboard, Accounts, Statistics, Budgets, ETF/Stock Portfolio, Bank Sync, and Vault Lock
  - Short description (≤ 80 chars) & Full description highlighting local-first AES-256 privacy, FinTS 3.0 / PSD2 sync, Portfolio tracking, and BudgetBakers migration
- [ ] **Privacy Policy URL**:
  - Host [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) via GitHub Pages (or raw/rendered public URL) and enter the URL under **App content → Privacy policy**.
- [ ] **Data Safety Form**:
  - Complete **App content → Data safety** using the summary in [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md): **"No data collected, no data shared"**.
- [ ] **Content Rating, Target Audience & Financial Features Declarations**:
  - Complete the IARC content rating questionnaire
  - Complete the Financial Features declaration (personal finance / budgeting / read-only bank aggregation; no lending, crypto exchange, or payment brokerage)
- [ ] **Upload & Rollout**:
  - Upload `app-release.aab` to **Internal testing** → verify the core flows → promote to **Production**.

---

## 5. GitHub Release & IzzyOnDroid Distribution

- [ ] Tag the release in git (e.g., `git tag -s v0.1.0 -m "CashFolio v0.1.0"`).
- [ ] Create a **GitHub Release** attaching:
  - `CashFolio-v<version>.apk` (renamed from `app.apk`)
  - SHA-256 checksum file (`SHA256SUMS.txt`)
  - Release notes and link to [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)
- [ ] For **IzzyOnDroid**: ensure the GitHub Release asset name matches the configured APK pattern, contains no proprietary blobs, and includes reproducible/clean release metadata.
