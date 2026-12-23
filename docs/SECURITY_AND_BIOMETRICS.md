# Jsonic Trader — Security, Biometrics & Multi-User Data Isolation

> **Source Modules:** [`AuthSessionStore.kt`](../app/src/main/java/com/example/data/local/AuthSessionStore.kt) · [`LoginScreen.kt`](../app/src/main/java/com/example/ui/screens/LoginScreen.kt) · [`MainActivity.kt`](../app/src/main/java/com/example/MainActivity.kt) · [`EfpDatabase.kt`](../app/src/main/java/com/example/data/local/EfpDatabase.kt) · [`EfpRepository.kt`](../app/src/main/java/com/example/data/repository/EfpRepository.kt)

![Biometric Fingerprint & Local Vault Architecture](assets/artwork-security-biometric.png)

---

## 1. Zero-Cloud, Local-First Privacy Model

Jsonic Trader is designed so traders never surrender custody of their trade journal, strategy settings, or exchange API keys:

- **No Exchange API Keys Required**: Live 4H / 1D / 15m OHLCV feeds and 24H tickers are fetched strictly from public read-only market endpoints (`data-api.binance.vision`, `okx.com`, `api.bybit.com`).
- **Zero External Telemetry or Tracking**: All account credentials, open positions, realized pip logs, Active Lab pins, and webhook URLs stay exclusively inside the device's private sandboxed Room SQLite database (`jsonic_trader_local.db`).

---

## 2. Email Authentication & Salted SHA-256 Passcode Verification

When a user enters their Email and Passcode/PIN on `LoginScreen`:

1. **Normalization & Validation**: `AuthSessionStore.isValidEmail(...)` normalizes email addresses (`trim().lowercase()`) and validates structure; passcodes must be at least 4 characters.
2. **Per-Account Cryptographic Salting**: New profiles generate a 128-bit random salt via `java.security.SecureRandom` (`AuthSessionStore.generateSalt()`).
3. **Domain-Separated SHA-256 Digest**:
   ```kotlin
   SHA-256("$salt:$passcode:jsonic_v3")
   ```
   Only the salt and 64-character hex digest are persisted in Room (`user_accounts`); plain-text passcodes are never written to disk or logs.
4. **Seamless Account Switching**: Multiple traders (or separate personal/strategy profiles) can coexist on the same device. Switching emails via `Config → Sign Out / Switch Account` reactively swaps `activeEmailFlow` in `EfpMainViewModel` via `flatMapLatest`, instantly loading that email's isolated positions, Active Lab pins, and 4H calibration parameters.

---

## 3. Native AndroidX Biometric Fingerprint Quick-Login

- `MainActivity` extends `androidx.fragment.app.FragmentActivity` and declares `<uses-permission android:name="android.permission.USE_BIOMETRIC" />` in [`AndroidManifest.xml`](../app/src/main/AndroidManifest.xml).
- On launch, `BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK)` verifies hardware sensor readiness.
- Once an email profile signs in with biometric enrollment enabled (default `ON`, toggleable anytime in `Config`), `LoginScreen` reveals a 1-tap **`FINGERPRINT UNLOCK • <email>`** pill and binds the primary **`AUTHENTICATE VIA BIOMETRIC / KEY`** CTA to Android's native `BiometricPrompt`.
- On hardware biometric verification (`onAuthenticationSucceeded`), `EfpMainViewModel.authenticateViaBiometricSuccess()` refreshes `lastLoginAtMs` in Room and unlocks the user's complete trading workspace immediately.

---

## 4. Optional Webhook Security

If a trader configures a Telegram Bot API or Discord Webhook URL inside `Config`, payloads are dispatched only over HTTPS on explicit user test action (`ExportAndWebhookHelper.sendWebhookAlert`). No credentials or account emails are ever included in webhook payloads — only technical 4H signal telemetry (`symbol`, `grade`, `Leg Power`, `Entry/SL1/TP1-3`).
