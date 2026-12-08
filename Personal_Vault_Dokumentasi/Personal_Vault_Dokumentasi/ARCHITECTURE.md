# ARCHITECTURE.md — Personal Vault

> **Status:** Proposed application architecture for the MVP. This document defines boundaries and responsibilities; exact library choices and integrations must be verified during implementation.

## 1. Architecture objectives

Personal Vault uses a layered, offline-first Android architecture.

The architecture should:

- Keep the core application usable without an account, server, or network connection.
- Separate UI, business rules, and data access.
- Keep cryptographic operations out of UI composables.
- Make sensitive operations explicit and testable.
- Support incremental delivery, so security foundations are completed before all feature modules.
- Avoid unnecessary abstraction and dependencies for a single-device MVP.

## 2. Technology baseline

| Area | Proposed technology | Notes |
|---|---|---|
| Platform | Android | Native application |
| Language | Kotlin | Main application language |
| UI | Jetpack Compose + Material 3 | Declarative UI |
| Navigation | Navigation Compose | Do not place secrets in route arguments |
| State | ViewModel + StateFlow | UI state should not contain long-lived plaintext secrets |
| Local database | Room | Structured local data |
| Database encryption | Maintained SQLCipher-compatible implementation | Room alone does not encrypt data; verify supported integration |
| Preferences | DataStore | Non-sensitive preferences only |
| Background work | WorkManager, only if needed | Avoid background jobs that expose decrypted data |
| Async operations | Kotlin Coroutines and Flow | Database and file I/O |
| Authentication | AndroidX Biometric / BiometricPrompt | Optional convenience unlock |
| Key protection | Android Keystore | Device-bound wrapping key |
| File access | Storage Access Framework | User-selected import/export |
| Testing | JUnit, coroutine test tools, Android instrumented tests | Add security-specific tests |

Do not add a dependency simply because it is popular. Verify maintenance status, Android compatibility, license, security history, and integration support before adoption.

## 3. High-level architecture

```mermaid
flowchart TB
    User[User]
    UI[Presentation Layer<br/>Compose Screens]
    VM[ViewModel Layer<br/>UI State and Events]
    UC[Domain Layer<br/>Use Cases and Rules]
    REPO[Repository Interfaces]
    DATA[Data Layer<br/>Repository Implementations]
    DB[(Encrypted Local Database)]
    FILES[(Encrypted App-private Files)]
    KEYS[Security Services<br/>KDF, Key Wrapping, Keystore]
    PLATFORM[Android Platform<br/>BiometricPrompt, SAF, Clipboard]

    User --> UI
    UI --> VM
    VM --> UC
    UC --> REPO
    REPO --> DATA
    DATA --> DB
    DATA --> FILES
    UC --> KEYS
    VM --> PLATFORM
    KEYS --> PLATFORM
```

### Layer responsibilities

**Presentation**
- Displays screens and collects user input.
- Sends user actions to ViewModels.
- Observes UI state.
- Does not query Room directly or perform encryption itself.
- Does not keep master passwords or recovery secrets in persistent UI state.

**ViewModel**
- Coordinates screen-level actions.
- Calls domain use cases.
- Converts results into observable UI state.
- Handles loading, validation, and user-safe error messages.
- Clears transient sensitive state when the vault locks or the screen is left.

**Domain**
- Contains business rules and use cases.
- Defines repository interfaces.
- Enforces authorization requirements for sensitive operations.
- Does not depend on Compose, Android UI classes, or Room entities.

**Data**
- Implements repository interfaces.
- Coordinates Room, encrypted file storage, and key metadata.
- Maps database entities to domain models.
- Handles database transactions, file references, and migrations.

**Security**
- Owns key derivation, key wrapping, encryption/decryption, authentication state, and lock lifecycle.
- Uses vetted cryptographic libraries and Android Keystore.
- Does not expose raw keys to UI code.
- Is independently tested and reviewed.

**Platform integration**
- Uses Android APIs for biometrics, file selection, clipboard, secure window flags, and app lifecycle events.
- Keeps platform-specific behavior behind small interfaces where practical.

## 4. Suggested package structure

Use a feature-oriented structure with clear shared layers. The following is a starting point, not a requirement to create every package immediately.

```text
app/
└── src/main/java/<package-name>/
    ├── app/
    │   ├── PersonalVaultApp.kt
    │   ├── MainActivity.kt
    │   ├── navigation/
    │   └── theme/
    │
    ├── core/
    │   ├── common/
    │   ├── designsystem/
    │   ├── database/
    │   │   ├── VaultDatabase.kt
    │   │   ├── dao/
    │   │   ├── entity/
    │   │   └── migration/
    │   ├── datastore/
    │   ├── security/
    │   │   ├── VaultKeyManager.kt
    │   │   ├── KeyDerivation.kt
    │   │   ├── KeyWrapping.kt
    │   │   ├── CryptoService.kt
    │   │   └── VaultSessionManager.kt
    │   ├── storage/
    │   │   ├── EncryptedFileStore.kt
    │   │   └── DocumentImporter.kt
    │   └── platform/
    │       ├── BiometricAuthenticator.kt
    │       ├── ClipboardController.kt
    │       └── SecureWindowController.kt
    │
    ├── domain/
    │   ├── model/
    │   ├── repository/
    │   └── usecase/
    │       ├── vault/
    │       ├── password/
    │       ├── links/
    │       ├── finance/
    │       ├── notes/
    │       ├── documents/
    │       ├── categories/
    │       └── backup/
    │
    └── feature/
        ├── onboarding/
        ├── unlock/
        ├── home/
        ├── passwords/
        ├── links/
        ├── finance/
        ├── notes/
        ├── documents/
        ├── categories/
        └── settings/
```

If the project grows, consider splitting `core`, `domain`, and features into Gradle modules. For the first MVP, a single Android module with disciplined package boundaries is acceptable and may be easier to maintain.

## 5. Main application components

### 5.1 Application and activity

- `PersonalVaultApp` initializes only application-wide dependencies that do not require unlocking the vault.
- `MainActivity` hosts the Compose UI and applies appropriate window security behavior.
- Startup must determine whether setup is required or the existing vault is locked.
- Do not automatically unlock the vault on app launch using a plaintext stored password or key.

### 5.2 Vault session manager

Responsibilities:
- Track whether the vault is locked or unlocked.
- Hold only the minimum key material in memory needed for the active session.
- Publish lock-state changes to the app.
- Trigger lock on user request, timeout, or applicable lifecycle events.
- Clear session state and notify feature ViewModels when locking occurs.

Suggested conceptual states:

```text
NOT_INITIALIZED
      |
      v
    LOCKED <----------------------+
      |                           |
      | successful authentication|
      v                           |
   UNLOCKED ----------------------+
      |
      | timeout / background policy / manual lock
      v
    LOCKED
```

The session manager must not persist an unlocked state across process death.

### 5.3 Repository interfaces

Repositories provide domain-friendly operations and hide storage details.

Examples:
- `PasswordRepository`
- `TutorialLinkRepository`
- `FinanceRepository`
- `PrivateNoteRepository`
- `DocumentRepository`
- `CategoryRepository`
- `VaultRepository`
- `BackupRepository`

Repositories must not return unprotected database entities directly to UI. They should return domain models with only the fields required by the calling use case.

## 6. Feature architecture

Each feature follows a predictable flow:

```text
Compose Screen
    ↓ user event
ViewModel
    ↓
Use Case
    ↓
Repository interface
    ↓
Repository implementation
    ↓
Room / Encrypted File Store / Security service
```

### Password Vault

- List, create, edit, delete, and reveal password entries.
- Store sensitive fields encrypted according to `SECURITY.md`.
- Require re-authentication or explicit reveal confirmation according to security policy.
- Copy passwords only through a dedicated clipboard controller.
- Avoid displaying password values in list previews.

### Tutorial & Link Manager

- Store title, URL, source/platform label, category, and optional notes.
- Validate URL format before saving.
- Open links through Android intent handling.
- Do not scrape or download content from social platforms in the MVP.
- Clearly indicate that opening a link may require internet access.

### Finance Tracker

- Store manually entered income and expense transactions.
- Use integer minor units for amounts, never floating-point values for money.
- Store currency code and transaction date.
- Calculate totals through tested domain logic.
- Do not connect to bank or e-wallet accounts in the MVP.

### Private Notes

- Create, edit, delete, search, and categorize notes.
- Protect note content and any sensitive title/metadata according to the chosen encryption policy.
- Avoid placing note bodies in navigation arguments, logs, notifications, or saved state.

### Document Vault

- Import using Storage Access Framework.
- Copy selected content into encrypted app-private storage.
- Keep a database record containing an opaque file reference and required metadata.
- Decrypt only when the user opens or exports a document.
- Handle missing, corrupted, or unsupported files with clear errors.

### Categories

- Allow categories to be scoped to the relevant module.
- Prevent deletion of a category that is still referenced unless the user chooses a safe reassignment or deletion flow.
- Keep category operations in the domain layer so all screens follow the same rules.

### Backup and restore

- Create a versioned encrypted package after explicit user action.
- Restore into staging storage and validate before replacing active data.
- Use an atomic commit/rollback strategy.
- Keep backup encryption independent from the original device's Keystore.

## 7. Data flow examples

### 7.1 Saving a password entry

```mermaid
sequenceDiagram
    actor User
    participant Screen as Compose Screen
    participant VM as Password ViewModel
    participant UC as Save Password Use Case
    participant Repo as Password Repository
    participant Crypto as Crypto Service
    participant DB as Encrypted Database

    User->>Screen: Enter details and tap Save
    Screen->>VM: SavePassword event
    VM->>UC: Execute validated input
    UC->>Repo: Save domain model
    Repo->>Crypto: Encrypt sensitive fields
    Crypto-->>Repo: Ciphertext and nonce metadata
    Repo->>DB: Insert/update in transaction
    DB-->>Repo: Success
    Repo-->>UC: Result
    UC-->>VM: Success
    VM-->>Screen: Show confirmation and updated state
```

The UI must not perform encryption. Validation should occur before persistence, and plaintext values should be released from transient state when no longer needed.

### 7.2 Unlocking the vault

```mermaid
sequenceDiagram
    actor User
    participant Screen as Unlock Screen
    participant VM as Unlock ViewModel
    participant Auth as Vault Authentication
    participant KDF as Key Derivation
    participant Keys as Key Manager
    participant DB as Encrypted Database

    User->>Screen: Enter master password
    Screen->>VM: Unlock event
    VM->>Auth: Authenticate
    Auth->>KDF: Derive wrapping key using stored salt/parameters
    KDF-->>Auth: Password wrapping key
    Auth->>Keys: Unwrap vault data key
    Keys-->>Auth: Authentication result
    Auth->>DB: Open database with protected key
    DB-->>Auth: Database opened
    Auth-->>VM: Unlock success
    VM-->>Screen: Navigate to home
```

Never include the entered password or derived key in navigation arguments, logs, or UI error messages.

### 7.3 Importing a document

```mermaid
sequenceDiagram
    actor User
    participant UI as Compose Screen
    participant SAF as Android Storage Access Framework
    participant VM as Document ViewModel
    participant UC as Import Document Use Case
    participant Store as Encrypted File Store
    participant Repo as Document Repository
    participant DB as Encrypted Database

    User->>UI: Tap Import
    UI->>SAF: Open system file picker
    User->>SAF: Select file
    SAF-->>VM: Selected content URI
    VM->>UC: Import selected file
    UC->>Store: Read and encrypt content
    Store-->>UC: Opaque encrypted file reference
    UC->>Repo: Save document metadata
    Repo->>DB: Insert metadata
    DB-->>Repo: Success
    Repo-->>VM: Import result
    VM-->>UI: Show imported document
```

Use streaming I/O for large files where possible. Enforce file-size limits and handle cancellation, insufficient storage, and permission loss.

## 8. Dependency injection

Use constructor injection. A dependency injection library may be added if it reduces complexity, but it is not mandatory for the MVP.

Rules:
- ViewModels receive use cases, not database DAOs.
- Use cases receive repository interfaces and required security abstractions.
- Repository implementations receive DAOs, file stores, and crypto abstractions.
- UI components must not instantiate database or cryptographic services directly.
- Keep platform APIs behind interfaces where this improves testing.

Avoid a global service locator that allows any screen to access the database or key manager.

## 9. Database and file boundaries

- Room entities and DAOs belong to the data layer.
- Domain models must not depend on Room annotations.
- Database migrations must be explicit and tested against realistic existing data.
- Database and document encryption follow `SECURITY.md`.
- Do not store document bytes as ordinary plaintext database blobs.
- Keep encrypted document files in app-private storage.
- Use opaque IDs and generated storage names.
- Treat database metadata as potentially sensitive even if content columns are encrypted.

See `DATABASE.md` for the conceptual schema and `SECURITY.md` for encryption and key-management requirements.

## 10. Error handling

Use typed results or sealed error types for expected failures.

Examples:
- `InvalidInput`
- `VaultLocked`
- `AuthenticationFailed`
- `StorageUnavailable`
- `DocumentTooLarge`
- `UnsupportedFile`
- `DatabaseFailure`
- `BackupInvalid`
- `BackupVersionUnsupported`
- `InsufficientStorage`
- `OperationCancelled`

Rules:
- User-facing messages should be clear and should not expose cryptographic internals.
- Logs may include a non-sensitive error category, never secret values or decrypted content.
- A failed save must not leave a half-written database/file state.
- A failed restore must leave the current vault unchanged.
- Do not silently ignore encryption, migration, or persistence failures.

## 11. Offline and network policy

The core app must work without network access:
- Vault setup and unlock
- Password management
- Link storage and categorization
- Finance records
- Notes
- Document import from local providers
- Local search
- Encrypted backup and restore to a user-selected location

Network may be used only when the user intentionally opens an external URL or a future feature explicitly requires it. Do not add telemetry, account registration, remote sync, or cloud backup to the MVP.

Review the Android manifest and dependencies to ensure no unnecessary network permission or background network behavior is introduced.

## 12. Testing strategy

### Unit tests
- Domain validation and business rules.
- Finance calculations and currency handling.
- Category constraints.
- URL validation.
- Lock-timeout policy.
- Use-case behavior and error mapping.

### Data tests
- Repository CRUD behavior.
- Database migrations.
- Transaction rollback.
- File metadata consistency.
- Handling missing/corrupt encrypted files.

### Security tests
- Wrong password and recovery behavior.
- Key wrapping/unwrapping.
- Encryption authentication failures.
- Nonce uniqueness strategy.
- No plaintext secrets in logs or persistent preferences.
- Session locking and process-death behavior.
- Backup tampering, wrong credentials, and cross-device restore.

### UI and integration tests
- Setup and unlock flows.
- Manual lock and auto-lock.
- Password reveal and clipboard behavior.
- Document import/open/export.
- Backup and restore failure paths.
- Accessibility, screen sizes, and dark/light themes.

Do not test only the happy path. Test cancellation, low storage, process recreation, malformed input, and interrupted operations.

## 13. Implementation milestones

### Milestone 1 — Project foundation
- Create Android project and package structure.
- Configure Compose, navigation, dependency versions, and test setup.
- Add theme and basic app shell.
- Confirm the app launches on the minimum supported Android version.

### Milestone 2 — Security foundation
- Select and verify database encryption integration.
- Implement KDF and key wrapping with maintained libraries.
- Implement vault setup, master-password unlock, recovery, and lock lifecycle.
- Add security tests before storing real personal information.

### Milestone 3 — First usable feature
- Implement Password Vault CRUD.
- Add encrypted persistence and reveal/copy safeguards.
- Test database migration and app lifecycle.

### Milestone 4 — Remaining personal modules
- Add links, finance, notes, categories, and documents one at a time.
- Reuse shared validation, repositories, and security services.
- Keep each feature independently testable.

### Milestone 5 — Backup, restore, and release hardening
- Implement encrypted backup and staged restore.
- Test on a second device.
- Review permissions, dependencies, logs, screenshots, and release build.
- Conduct a security review before public distribution.

## 14. Architecture decision record

Record decisions as they are made. Do not let unresolved alternatives silently become production behavior.

| Decision | Current direction | Status |
|---|---|---|
| Platform & SDK | Native Android, `minSdk = 26` (Android 8.0+), `targetSdk` latest stable | Decided (2026-12-08) |
| Language | Kotlin | Decided (2026-12-08) |
| UI | Jetpack Compose + Material 3 | Decided (2026-12-08) |
| Dependency Injection | Manual DI container (constructor injection) for single-module MVP | Decided (2026-12-08) |
| Local persistence | Room | Decided (2026-12-08) |
| Database encryption | Whole-DB `net.zetetic:sqlcipher-android` + Room, plus AES-256-GCM field-level encryption for `password_entries.password_ciphertext` and `private_notes` (`title_ciphertext`, `body_ciphertext`) | Decided — verify exact artifact versions in Fase 1/2 (2026-12-08) |
| Key hierarchy & subkeys | Random 256-bit Vault DEK; HKDF-SHA-256 domain-separated subkeys (`db-key`, `field-key`, `document-key`) | Decided (2026-12-08) |
| Key storage | Android Keystore for optional device-bound biometric wrapping (Fase 4); never sole copy of DEK | Decided (2026-12-08) |
| Password KDF | PBKDF2-HMAC-SHA-256 (Android JCA built-in, unique >=16-byte CSPRNG salt, target 310,000–600,000 iterations, versioned metadata for future Argon2id migration) | Decided — benchmark on device in Fase 2 (2026-12-08) |
| UX security defaults | Auto-lock: 2 min inactivity / 30 s background / immediate on screen-off or process death; clipboard clear: 30 s; re-auth for reveal/copy, sensitive docs, security settings, backup/restore | Decided (2026-12-08) |
| File storage | AES-256-GCM encrypted files in app-private storage (max 25 MB/file; local preview for PDF, JPEG/PNG/WEBP, plain text) | Decided (2026-12-08) |
| Backup | Explicit, versioned (`v1`), encrypted export (backup-password PBKDF2-HMAC-SHA-256 + AES-256-GCM, Keystore-independent), staged atomic restore | Decided (2026-12-08) |
| Sync | No cloud sync in MVP | Decided baseline |

Update this table whenever a decision is finalized, including the reason, date, and consequences.

## 15. Related documents

- `README.md` — product overview and scope.
- `AGENTS.md` — instructions and constraints for coding agents.
- `USE_CASE.md` — actors, use cases, and acceptance criteria.
- `FLOWCHART.md` — user and process flowcharts.
- `DATABASE.md` — conceptual schema and persistence design.
- `SECURITY.md` — threat model, encryption, key management, and security tests.
- `UI_UX.md` — planned interface and interaction specifications.
- `ROADMAP.md` — planned implementation sequence.
