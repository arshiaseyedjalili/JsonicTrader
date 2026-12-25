# Security Policy — Jsonic Trader

## Local-First Security Architecture
Jsonic Trader is engineered with zero cloud credential custody:
- **No Exchange API Keys:** Market data is consumed strictly from public read-only OHLCV endpoints (`data-api.binance.vision`, `okx.com`, `api.bybit.com`).
- **Salted SHA-256 Passcode Hashing:** Local profile passcodes use 128-bit `SecureRandom` salts and domain-separated SHA-256 digests (`AuthSessionStore.kt`).
- **Biometric Hardware Unlock:** Uses AndroidX `BiometricPrompt` (`BIOMETRIC_STRONG` / `BIOMETRIC_WEAK`) without storing biometric templates inside the app.
- **Per-Email Room Isolation:** Open trades, closed journal history, Active Lab pins, and 4H configurations are scoped strictly by `userEmail` in `jsonic_trader_local.db`.

## Reporting a Vulnerability
If you discover a security vulnerability, please do **not** open a public issue. Contact the maintainer via GitHub Security Advisories (`Security → Advisories → Report a vulnerability`) with reproduction steps and affected version.
