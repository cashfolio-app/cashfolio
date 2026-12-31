# Privacy Policy — CashFolio

**Effective Date:** December 2026  
**App Name:** CashFolio (`de.cashfolio.app`)  
**License:** GNU GPL v3.0 or later

CashFolio is designed from the ground up as a **local-first, privacy-respecting** personal finance application. We do not operate cloud servers that store your financial data, we do not track you, and we do not sell or share your information.

---

## 1. Zero Analytics, Tracking, Ads, or Crash Reporting

CashFolio does **not** include:

- Analytics or telemetry SDKs (e.g., no Google Analytics, no Firebase Analytics, no Mixpanel)
- Advertising or attribution SDKs
- Automated crash-reporting or session-replay services
- User accounts, cloud profiles, or remote databases operated by the developer

We never receive your name, email address, IP address, device identifiers, account balances, or transaction history.

---

## 2. On-Device Encrypted Storage

All financial data you create, import, or sync in CashFolio — including accounts, transactions, splits, categories, tags, budgets, recurring rules, and investment positions — is stored **exclusively on your device** inside an **AES-256 encrypted SQLCipher database**.

- The key to this database is created on your device and kept in the Android Keystore or the iOS Keychain. You can also lock the app with your fingerprint, face or device code.
- If you create an encrypted backup, the file is saved only where you explicitly choose on your device or storage provider.

---

## 3. Network Connections

CashFolio operates offline by default. Network requests are made **only for features you have set up or trigger yourself**, directly from your device to the respective third-party endpoint without any intermediary CashFolio server:

1. **Direct Bank Sync (FinTS 3.0 & Enable Banking PSD2)**
   - Once you have connected a bank, CashFolio fetches new bookings by itself, up to three times a day, and whenever you start a sync. On Android this also happens in the background while the app is closed. It connects directly from your device to your bank's FinTS 3.0 server or to the Enable Banking PSD2 gateway that you authorize. Remove the bank connection to stop this.
   - Banking credentials, PINs/TANs, and PSD2 tokens are never sent to the CashFolio developer. Any locally retained session tokens or bank connection metadata are stored inside your encrypted on-device vault.
2. **Investment Market Quotes (Yahoo Finance & OpenFIGI)**
   - While you use the app with ETFs or stocks in it, prices are refreshed up to three times a day. For this, and when you refresh prices or look up a security yourself, CashFolio queries Yahoo Finance and/or OpenFIGI using **only the public ticker symbol, the ISIN or the name you type in**. Exchange rates for other currencies come from Yahoo Finance or frankfurter.app, using **only the currency code and the dates**.
   - No personal identifiers, account numbers, share quantities, purchase prices, or portfolio totals are ever transmitted.
3. **Daily Backup (Optional, Android)**
   - If you turn it on, CashFolio writes an encrypted copy of your vault once a day to the folder you choose. If that folder belongs to a cloud app such as Nextcloud, that app uploads the file. Only your backup password opens it; the password is stored inside your encrypted vault and is never sent anywhere.
4. **One-Time Migration from Wallet by BudgetBakers (Optional)**
   - CashFolio is an independent app and not affiliated with BudgetBakers.
   - If you choose the API import option, you paste a BudgetBakers API token to download your accounts and transactions directly from BudgetBakers to your device.
   - The API token is used **solely in memory for that one-time import and is never saved** to disk, preferences, logs, or the vault.
   - Alternatively, you can migrate completely offline using a CSV export file.

---

## 4. Device Permissions

CashFolio requests only the minimum permissions required for its features:

- **Internet (`INTERNET`)** — Used exclusively for the direct connections listed in Section 3.
- **Background sync (`ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`)** — Added by Android's WorkManager so the automatic bank sync can wait for a connection and survive a restart of the phone. CashFolio starts no foreground service.
- **Biometrics (`USE_BIOMETRIC`)** — Optional local biometric unlock for your encrypted vault; biometric data is handled entirely by Android and never accessed by CashFolio.
- **Face ID (iOS)** — Optional app lock; face data is handled entirely by iOS and never accessed by CashFolio.

---

## 5. Children's Privacy

CashFolio does not knowingly collect any personal information from anyone, including children under the age of 13 (or the applicable age of digital consent in your jurisdiction).

---

## 6. Changes to This Policy

If this Privacy Policy is updated, the revised version will be published in the CashFolio repository and on the hosted Privacy Policy page with an updated effective date.

---

## 7. Contact

If you have questions about this Privacy Policy or CashFolio's data practices, please open an issue on the project's GitHub repository:

- **Repository:** <https://github.com/cashfolio-app/cashfolio>

---

## Google Play Data Safety — Answers Summary

Use the following answers when completing the **App content → Data safety** form in Google Play Console:

| Google Play Data Safety Question | Answer |
| --- | --- |
| Does your app collect or share any of the required user data types? | **No** *(No data collected, no data shared)* |
| Is all of the user data collected by your app encrypted in transit? | **N/A** *(No data collected)* |
| Do you provide a way for users to request that their data is deleted? | **N/A** *(All data is local on-device; uninstalling or deleting the vault removes it immediately)* |
| Independent security review | **No** |
| **Store listing summary badge** | **No data shared with third parties · No data collected** |

> **Note for Play Console review:** Direct user-initiated connections to the user's own bank (FinTS 3.0 / Enable Banking PSD2) and anonymous public ticker lookups (Yahoo Finance / OpenFIGI) do not constitute developer data collection or third-party data sharing under Google Play's Data Safety definitions.
