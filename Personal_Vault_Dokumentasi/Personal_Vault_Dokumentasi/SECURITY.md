# SECURITY.md — Personal Vault

> **Status:** Proposed security design for the MVP. This document is an engineering baseline, not a security certification. Cryptographic choices and implementation details must be reviewed and tested before storing real secrets.

## 1. Security goals

Personal Vault is an offline-first Android application intended to keep private information on the user's device.

The security design should aim to:

1. Protect stored passwords, notes, financial records, document contents, and sensitive metadata if app files are copied from a locked device.
2. Prevent accidental disclosure through logs, crash reports, screenshots, clipboard contents, notifications, and app-switcher previews.
3. Make unauthorized access harder when the device is temporarily unattended.
4. Support an intentional encrypted backup and restore process without requiring the original device's Android Keystore.
5. Explain recovery limitations honestly. There must be no hidden master-password bypass.

### Out of scope / limitations

- A compromised or rooted operating system may be able to inspect data while the vault is unlocked.
- Malware with accessibility privileges, keyloggers, screen recording, or physical access while the app is unlocked may defeat app-level protections.
- Encryption cannot prevent a user from intentionally sharing or exporting plaintext.
- The app cannot guarantee recovery if the user loses every valid unlock/recovery/backup credential.
- “Offline” means the core data features do not require a server. Opening an external tutorial URL may use the internet.

## 2. Threat model

| Threat | Intended mitigation | Remaining limitation |
|---|---|---|
| Someone copies app files from a locked device | Encrypted database and encrypted document files; keys not stored in plaintext | Device compromise may expose keys |
| Someone opens the app without permission | Master password, optional biometric convenience, auto-lock | Weak device security or coercion |
| Secret appears in logs or diagnostics | Redaction rules; never log secret values or cryptographic keys | Third-party SDKs must be reviewed |
| Secret remains in clipboard | Copy only on explicit action; clear clipboard after a short delay where supported | Other apps may read clipboard before it is cleared |
| App preview exposes private content | Hide sensitive window content and obscure recent-app preview | Platform/OEM behavior can vary |
| Backup file is stolen | Backup package encrypted with a separate backup password or recovery credential | Weak backup password can be guessed offline |
| Backup is corrupted or modified | Authenticated encryption, format/version checks, staged restore | Cannot recover from every form of corruption |
| Device is lost | Encrypted local storage plus user-managed encrypted backup | No remote wipe or cloud recovery in MVP |

## 3. Security architecture overview

Use established Android and cryptographic libraries. Do not implement cryptographic primitives, password hashing, key derivation, or secure random generation manually.

Recommended separation:

- **Master password:** user knowledge used to unlock the vault.
- **Vault data key (DEK):** random key used to protect vault data.
- **Password wrapping key:** derived from the master password using a password KDF; it encrypts/wraps the DEK.
- **Recovery wrapping key:** derived from a high-entropy recovery secret; it provides a second way to unwrap the DEK.
- **Android Keystore key:** device-bound key used to wrap a cached copy of the DEK for optional biometric/device-credential unlock.
- **Backup key:** generated or derived specifically for each backup; it must not depend on the original device's Keystore.

The master password and recovery secret must never be stored in plaintext. The DEK must never be stored in plaintext on persistent storage.

### 3.1 Key hierarchy (conceptual)

```text
Master password
    └── Password KDF (unique salt + stored parameters)
          └── Password wrapping key
                └── unwraps Vault DEK

Random recovery secret
    └── Recovery KDF / key derivation
          └── Recovery wrapping key
                └── unwraps Vault DEK

Android Keystore key (device-bound; authentication-gated)
    └── unwraps a device-local wrapped copy of Vault DEK
          └── optional biometric/device-credential convenience

Vault DEK
    ├── protects encrypted database (or database key)
    └── protects encrypted document files
```

This is a conceptual hierarchy. The final implementation must choose one consistent design for database encryption and file encryption, document it, and test key rotation and recovery. Avoid reusing one raw key directly for unrelated cryptographic purposes; use a vetted key-derivation method or library-supported subkeys with explicit domain separation.

## 4. Master password and key derivation

- Require a passphrase of reasonable minimum length; encourage long, unique passphrases rather than arbitrary complexity rules.
- Do not silently trim or transform passwords. Define and consistently apply Unicode normalization behavior before release.
- Use a vetted password-based KDF. Argon2id is a suitable candidate if a maintained Android-compatible implementation is available and reviewed. Otherwise use PBKDF2-HMAC-SHA-256 with a sufficiently strong, benchmarked iteration count.
- Generate a unique cryptographically secure random salt for each vault.
- Store the salt, KDF identifier, and KDF parameters alongside the wrapped DEK. These values are not secrets.
- Benchmark KDF parameters on supported low-end devices so unlock remains usable while resisting offline guessing. Document the selected parameters and version them.
- Never use a fast hash such as plain SHA-256 as a password KDF.
- Rate-limit repeated unlock attempts in the app, while recognizing that local rate limits can be bypassed by an attacker who can modify app data.

The implementation must not invent its own KDF or silently downgrade KDF parameters.

## 5. Encryption and authenticated data

- Use authenticated encryption such as AES-256-GCM through a maintained cryptographic provider/library.
- Generate a fresh, unique nonce/IV for every encryption operation under a given key. Never reuse a nonce with the same key.
- Store the nonce, ciphertext, and crypto-format version wherever needed for decryption.
- Treat authentication-tag failures as tampering, corruption, or a wrong key. Do not return partial plaintext.
- Use secure random generation provided by the platform or vetted library.
- Do not hardcode keys, salts, nonces, passwords, or recovery secrets.
- Do not create a custom encryption format without versioning, tests, and review.

### 5.1 Database encryption

Choose and document one production strategy before implementation:

**Preferred baseline:** use a maintained SQLCipher-compatible SQLite implementation for whole-database encryption, integrated with Room only through a supported and tested integration path. Room by itself does not encrypt the database.

- Generate a random database key and protect it using the vault key hierarchy.
- Do not store the raw database key in DataStore, preferences, source code, or an unprotected file.
- Ensure database journals, write-ahead logs, temporary files, and backups are covered by the selected encryption implementation and cleanup strategy.
- Do not use destructive Room migrations on user data.
- Test that copied database, journal, and backup files cannot be opened without the correct key.
- If the chosen library or Room integration cannot be maintained reliably, pause and reassess rather than quietly falling back to plaintext SQLite.

Field-level encryption may still be needed for particularly sensitive metadata or for a database design that cannot guarantee all related files are protected. Do not assume encrypted payload columns make the entire database private: table names, row counts, timestamps, IDs, and other metadata may remain visible.

### 5.2 Document and attachment encryption

- Import files using Android Storage Access Framework.
- Copy imported content into app-private storage; do not rely on the original external URI remaining available.
- Encrypt file contents before persistent storage using authenticated encryption.
- Use unique nonces and store crypto version and nonce metadata.
- Use opaque generated filenames rather than the original filename where practical.
- Decide whether original filenames, MIME types, sizes, and timestamps are sensitive; encrypt sensitive metadata or minimize what is stored in plaintext.
- Decrypt only when the user opens or exports a file. Use temporary files carefully and delete them when finished.
- Do not claim secure deletion on flash storage; storage wear-leveling and backups can retain old blocks.

## 6. Recovery key

During first-time setup:

1. Generate a high-entropy random recovery secret using a secure random generator.
2. Show it once in a clear, copyable/printable format with a warning that it must be stored somewhere safe and offline.
3. Require the user to confirm they have saved it before completing setup.
4. Use it to create a recovery wrapping key that can unwrap the vault DEK.
5. Store only the recovery-wrapped DEK and non-secret derivation metadata, never the raw recovery secret.

Recovery must not reset or replace encryption in a way that discards the existing DEK. A recovery flow should unwrap the existing DEK, then let the user set a new master password and create a new password-wrapped DEK.

If the user loses both the master password and recovery secret, the app must explain that the vault may be permanently inaccessible. Support must not have a secret backdoor.

## 7. Biometric and device credential unlock

Biometrics are an optional convenience, not a replacement for the master password and recovery process.

- Use AndroidX Biometric / BiometricPrompt and Android Keystore.
- After a successful master-password unlock, allow the user to opt in to biometric unlock.
- Create a device-bound Keystore key with authentication requirements appropriate to the selected policy.
- Use that key to wrap a device-local copy of the vault DEK. Do not store the DEK itself unencrypted.
- If biometric enrollment changes, the Keystore key becomes invalid, or authentication fails persistently, require the master password or recovery flow.
- Do not enable biometric unlock automatically.
- Explain that biometric availability and behavior depend on device hardware, Android version, and lock-screen configuration.
- A backup restored to a different device must not depend on the original device's Keystore key.

## 8. Locking and session lifecycle

- Lock the vault when the user taps Lock.
- Support configurable inactivity auto-lock; provide a conservative default.
- Lock when the app moves to the background after the configured policy threshold.
- On lock, clear in-memory references to decrypted keys and sensitive view state as far as practical.
- Cancel pending sensitive operations when the vault locks.
- Require re-authentication for sensitive actions such as revealing a password, exporting a document, changing security settings, or restoring a backup.
- Avoid keeping plaintext secrets in long-lived ViewModels, saved instance state, navigation arguments, or persistent UI state.
- Ensure process death returns the app to a locked state unless a deliberate, secure device-authentication flow is used.
- Do not rely only on hiding screens; enforce authorization in the domain/data layer too.

## 9. Clipboard, screenshots, and app previews

### Clipboard
- Copy passwords only after an explicit user action.
- Warn the user before copying highly sensitive data if appropriate.
- Clear the clipboard after a short configurable interval where the Android API permits it, while acknowledging that another app may have read it already.
- Never copy secrets automatically during navigation or search.

### Screenshots and recent-app previews
- Use Android secure-window protections on sensitive screens where appropriate.
- Obscure or replace the app preview when entering the background.
- Do not show passwords, note bodies, document previews, or other private content in notifications.
- Test behavior across supported Android versions and manufacturers.

## 10. Backup and restore

Backups are explicit user-initiated exports. There is no automatic cloud upload in the MVP.

### Backup requirements

- Use a versioned backup package format.
- Generate a fresh random backup encryption key for each backup.
- Encrypt the complete backup payload with authenticated encryption.
- Protect the backup key using a backup password-derived key or another clearly documented high-entropy credential. Do not depend only on the original device's Android Keystore.
- Include the database and encrypted document files, plus required schema/crypto version metadata.
- Avoid including transient caches, logs, or plaintext temporary files.
- Show the user where the backup is being saved and remind them to keep the backup credential separately.
- Never create an unencrypted backup as a fallback.

### Restore requirements

1. Read and validate the package header and supported version.
2. Derive/obtain the backup wrapping key and authenticate/decrypt the package.
3. Validate required files, sizes, checksums/authentication, and schema compatibility.
4. Restore into a staging area, not directly over the active vault.
5. Verify the restored database and document references.
6. Commit atomically only after validation succeeds; otherwise keep the current vault untouched.
7. Re-wrap the restored vault key for the new device's local key hierarchy and optionally configure biometric unlock again.
8. Clearly explain that the backup password/recovery credential is required; the app cannot bypass it.

Test restore on a different Android device and on a clean installation.

## 11. Sensitive data handling rules

Never write any of the following to logs, analytics, crash reports, or debug output:

- Master password or recovery secret
- Vault, database, backup, or file encryption keys
- Password entry values
- Private note contents
- Document contents
- Sensitive URLs or financial details unless explicitly redacted

Additional rules:

- No advertising or analytics SDK in the MVP.
- No network permission unless a documented feature needs it. External links may be opened through Android's normal intent handling.
- Do not include secrets in exception messages.
- Do not pass plaintext secrets through navigation routes, deep links, intents, or saved state.
- Use app-private storage and the narrowest required Android permissions.
- Request access to a document only when the user selects it.
- Keep dependencies minimal and review updates for security issues.

## 12. Key rotation and password changes

Changing the master password should not require decrypting and re-encrypting every user record if the design uses a stable random vault DEK.

Recommended flow:

1. Authenticate using the current master password.
2. Unwrap the existing vault DEK.
3. Derive a new password wrapping key using a new random salt and current KDF parameters.
4. Wrap the same DEK with the new wrapping key.
5. Update the password-wrapped key metadata atomically.
6. Verify the new password can unlock the vault before reporting success.
7. Invalidate or refresh device-local biometric wrapping according to policy.

If the DEK itself is suspected compromised, implement a separate, reviewed key-rotation procedure that re-encrypts all protected data and files. Do not pretend a password change alone rotates a compromised DEK.

## 13. Search and metadata privacy

Encrypted content is not automatically searchable with ordinary SQL `LIKE` or FTS.

For the MVP, choose one of these approaches explicitly:

- Search only non-sensitive metadata that the user accepts being stored in plaintext; or
- Decrypt selected records in memory after unlock and perform local search; or
- Introduce a carefully reviewed encrypted-search design in a later phase.

Do not create a plaintext search index containing passwords, note bodies, or other secrets. Document any metadata intentionally left unencrypted, including IDs, categories, dates, row counts, file sizes, and timestamps.

## 14. Security testing checklist

### Unlock and key management
- [ ] Correct master password unlocks the vault.
- [ ] Incorrect password does not reveal data.
- [ ] KDF salt is unique per vault and parameters are versioned.
- [ ] Master password and recovery secret never appear in persistent plaintext.
- [ ] Recovery key unlocks the existing vault and permits setting a new master password.
- [ ] Losing credentials produces a clear, honest recovery message.
- [ ] Biometric unlock works only after explicit enrollment.
- [ ] Biometric enrollment/key invalidation falls back safely to master password.

### Encryption and storage
- [ ] Database files cannot be read as plaintext after app lock.
- [ ] Database journals/WAL/temp files follow the encryption strategy.
- [ ] Document files are encrypted in app-private storage.
- [ ] Nonces are unique for each encryption under the same key.
- [ ] Authentication failure is handled without exposing partial plaintext.
- [ ] No hardcoded secrets or keys exist in source or build artifacts.

### App lifecycle and leakage
- [ ] Auto-lock triggers according to settings.
- [ ] Process death returns to a locked state.
- [ ] Recent-app preview does not expose sensitive content.
- [ ] Sensitive screens follow screenshot policy.
- [ ] Clipboard clearing behavior is tested and limitations are explained.
- [ ] Logs and crash messages contain no secrets.

### Backup and restore
- [ ] Backup is encrypted and versioned.
- [ ] Wrong backup password fails safely.
- [ ] Modified/corrupted backup fails authentication.
- [ ] Failed restore leaves the existing vault untouched.
- [ ] Restore works on a different device.
- [ ] Restored vault can be unlocked and documents can be opened.
- [ ] No plaintext temporary backup remains after success or failure.

### General quality
- [ ] No destructive database migration is used for production data.
- [ ] Dependencies and cryptographic libraries are maintained.
- [ ] Security-sensitive flows have unit and integration tests.
- [ ] A release build is tested; debug-only behavior is not mistaken for production security.
- [ ] Security claims in the UI match the actual implementation.

## 15. Implementation order

1. Decide and document the database encryption integration.
2. Implement secure random generation, KDF, key wrapping, and vault setup.
3. Implement master-password unlock and lock lifecycle.
4. Implement recovery-key generation and recovery flow.
5. Add encrypted document storage.
6. Add encrypted backup and staged restore.
7. Add optional biometric unlock.
8. Add clipboard and app-preview protections.
9. Run the security test checklist before adding large amounts of personal data.

## 16. Baseline decisions (2026-12-08) and remaining pre-production checks

### Decided MVP baseline (Fase 0)

- **Database encryption strategy:** Whole-database encryption using `net.zetetic:sqlcipher-android` integrated with Room, **plus** AES-256-GCM field-level encryption for `password_entries.password_ciphertext` and `private_notes` (`title_ciphertext`, `body_ciphertext`) as defense-in-depth.
- **KDF and supported Android versions:** `minSdk = 26` (Android 8.0+). Built-in Android JCA `PBKDF2-HMAC-SHA-256` with a unique CSPRNG salt (>= 16 bytes), target 310,000–600,000 iterations, and versioned KDF metadata (`kdf_id`, `iterations`, `salt`) to support future migration to Argon2id.
- **Key hierarchy and subkeys:** A random 256-bit Vault DEK is never reused raw across domains; domain-separated subkeys (`db-key`, `field-key`, `document-key`) are derived via `HKDF-SHA-256`.
- **Backup credential format and recovery:** Versioned encrypted backup container (`v1`) containing the database snapshot, encrypted document files, and manifest. A fresh random backup encryption key is wrapped using a backup-password-derived key (`PBKDF2-HMAC-SHA-256`) + `AES-256-GCM`, independent of the source device's Android Keystore.
- **Plaintext metadata inside encrypted DB:** Non-secret relational/filtering metadata (UUID IDs, category references, timestamps, `mime_type`, `size_bytes`, `transaction_date`, `currency_code`, `amount_minor`, `service_name`, `login_url`, `tutorial_links` metadata) resides inside the SQLCipher-encrypted database without extra field-level wrapping unless promoted later. Encrypted fields (`password_ciphertext`, `private_notes` title/body) are searched locally in memory after unlock (no plaintext FTS index).
- **Document limits and preview types:** Maximum 25 MB per imported file in MVP; local preview supported only for PDF, images (`image/jpeg`, `image/png`, `image/webp`), and plain text; other formats may be stored encrypted without preview.
- **Auto-lock, clipboard, and re-authentication defaults (balanced):** 2 minutes inactivity timeout; 30 seconds in background; immediate lock on screen-off or process death; 30-second clipboard auto-clear where supported; re-authentication required to reveal/copy passwords, view/export sensitive documents, change security settings, and run backup/restore.
- **Biometric unlock policy:** Optional opt-in implemented in Fase 4 via `BiometricPrompt` + Android Keystore wrapping a device-local DEK copy (`BIOMETRIC_STRONG`), without silent device-credential bypass; invalidation or failure falls back to master password.

### Remaining items to verify before production release

- Exact compatible artifact versions of `net.zetetic:sqlcipher-android` and Room during Fase 1/2 integration.
- On-device PBKDF2-HMAC-SHA-256 iteration benchmark on a low-end Android 8.0+ target device during Fase 2.
- External security review scope before public release.

**Release rule:** Do not describe Personal Vault as “unhackable,” “100% secure,” or “impossible to access.” Describe the concrete protections implemented and the limitations that remain.
