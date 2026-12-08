# ROADMAP.md — Personal Vault

Dokumen ini mendefinisikan urutan pembuatan **Personal Vault** secara bertahap (*step-by-step*), lengkap dengan *micro-loop* pengembangan, gerbang verifikasi (*gate*), dan status kemajuan.

> Status: **Fase 0 selesai (2026-12-08)**. Implementasi kode **Fase 1–5** selesai seluruhnya; **Gate 1–4** & **Fase 6 (Hardening, Audit & Release)** menunggu verifikasi build/test dengan Android SDK.
> Roadmap adalah rencana kerja, bukan bukti bahwa fitur sudah terimplementasi.

---

## 1. Pola Kerja Setiap Fitur (Micro-Loop)

Setiap modul atau fitur dikerjakan mengikuti urutan berikut agar batas arsitektur dan keamanan tetap terjaga:

1. **Contract & Domain:** definisikan model domain, aturan validasi, *sealed error types*, interface repository, dan use case.
2. **Data & Security:** buat Room entity, migration eksplisit, DAO, implementasi repository, serta enkripsi/dekripsi di luar main thread.
3. **Presentation:** buat `ViewModel` (`StateFlow`) + layar Compose (state kosong, loading, error, serta konfirmasi tindakan destruktif).
4. **Verifikasi:** jalankan unit test, data/migration test, serta skenario gagal (batal, input tidak valid, vault terkunci di tengah proses, mode pesawat).
5. **Dokumentasi:** perbarui status checklist dan catatan keputusan jika ada penyesuaian sebelum lanjut ke fitur berikutnya.

---

## 2. Tahapan Pembuatan

### Fase 0 — Finalisasi Keputusan Teknis (Pra-Kode)
- [x] Tetapkan platform, SDK (`minSdk = 26` / Android 8.0+, `targetSdk` stabil terbaru), dan arsitektur DI (Manual DI / constructor injection).
- [x] Tetapkan strategi enkripsi database: Whole-DB SQLCipher (`net.zetetic:sqlcipher-android` + Room) ditambah field-level AES-256-GCM untuk `password_entries.password_ciphertext` dan `private_notes` (`title_ciphertext`, `body_ciphertext`) sebagai *defense-in-depth*.
- [x] Tetapkan KDF & hierarki kunci: PBKDF2-HMAC-SHA-256 (salt CSPRNG >= 16 byte, iterasi tinggi yang terversi untuk migrasi masa depan ke Argon2id) + Vault DEK 256-bit acak dengan subkey terpisah per domain via HKDF-SHA-256 (`db-key`, `field-key`, `document-key`).
- [x] Tetapkan kebijakan UX keamanan default (seimbang): auto-lock 2 menit tidak aktif / 30 detik background / langsung saat layar mati atau *process death*; pembersihan clipboard 30 detik; re-autentikasi saat tampil/salin password, lihat/ekspor dokumen sensitif, pengaturan keamanan, dan backup/restore; biometrik opsional di Fase 4.
- [x] Tetapkan baseline model data: ID UUID string, hapus langsung dengan konfirmasi (tanpa Trash di MVP), pencarian in-memory setelah unlock untuk field terenkripsi, `amount_minor` integer pada Finance Tracker, batas dokumen 25 MB, serta format backup terenkripsi `v1` yang independen dari Keystore perangkat asal.
- [x] Catat keputusan di `ROADMAP.md`, `ARCHITECTURE.md`, `SECURITY.md`, dan `DATABASE.md`.

---

### Fase 1 — Fondasi Proyek Android
- [x] Inisialisasi proyek Android (Gradle Kotlin DSL + Version Catalog) di root workspace.
- [x] Susun struktur package berlapis (`app/`, `core/`, `domain/`, `feature/`) dan container Manual DI.
- [x] Konfigurasi Jetpack Compose + Material 3 (tema terang/gelap), Navigation Compose, DataStore (preferensi non-sensitif), dan kerangka unit/instrumented test.
- [x] Audit `AndroidManifest.xml`: pastikan tidak ada izin `INTERNET` maupun izin penyimpanan luas yang tidak dibutuhkan.
- [ ] **Gate 1:** Proyek berhasil build, berjalan di perangkat/emulator Android 8.0+ (API 26+), dan test skeleton lulus.

---

### Fase 2 — Fondasi Keamanan & Database Terenkripsi *(Wajib Lulus Sebelum Fitur)*
- [x] Implementasikan `KeyDerivation` (PBKDF2-HMAC-SHA-256 + benchmark iterasi pada perangkat target + metadata terversi), `KeyWrapping` (HKDF-SHA-256 + wrap/unwrap DEK), dan `CryptoService` (AES-256-GCM + nonce unik per operasi + CSPRNG).
- [x] Verifikasi dan integrasikan Room + `net.zetetic:sqlcipher-android`, foreign key enforcement, dan tabel `vault_metadata`.
- [x] Bangun `VaultSessionManager` (`NOT_INITIALIZED` -> `LOCKED` -> `UNLOCKED`), timer auto-lock (2 menit idle / 30 detik background / langsung saat screen-off atau *process death*), serta `SecureWindowController` (`FLAG_SECURE` / proteksi recent-apps).
- [x] Implementasikan **Setup Vault & Recovery Key** (UC-01, FL-02): alur transaksional pembuatan master password, pembuatan DEK, tampilan recovery key sekali + konfirmasi penyimpanan, dan inisialisasi database terenkripsi.
- [x] Implementasikan **Unlock, Lock & Rate Limiting** (UC-02, UC-03, FL-03, FL-04).
- [x] Implementasikan **Ubah Master Password & Pemulihan Recovery Key** (FL-14, FL-15) melalui re-wrap DEK secara atomik.
- [ ] **Gate 2 (Security Gate):** File DB tidak terbaca plaintext saat vault terkunci; password/recovery salah ditolak aman; tidak ada secret di logcat/DataStore/navigasi; auto-lock dan *process death* mengunci sesi.

---

### Fase 3 — MVP Fitur Pertama: Password Vault & Kategori
- [x] Implementasikan **Custom Categories Dasar** (UC-09, FL-11): tabel `categories` per `module_type`, unique constraint, kategori bawaan + kustom, dan penghapusan aman dengan opsi pindah kategori / set null.
- [x] Implementasikan **Password Vault** (UC-04, UC-13, FL-06):
  - CRUD entri password dengan validasi domain layer dan enkripsi field-level untuk `password_ciphertext` (+ enkripsi catatan jika dipisah).
  - Generator password lokal.
  - Tampilan detail dengan password tersembunyi default + re-autentikasi saat tampil/salin.
  - `ClipboardController` dengan pembersihan otomatis 30 detik.
  - Pencarian lokal dan filter kategori tanpa membocorkan nilai password di daftar atau log.
- [ ] **Gate 3:** Seluruh CRUD, validasi, clipboard timeout, dan migration DB teruji.

---

### Fase 4 — Encrypted Backup, Staged Restore, Biometrik & Security Settings *(Selesai MVP)*
- [x] Implementasikan **Security Settings** (UC-10): konfigurasi auto-lock, clipboard timeout, proteksi recent-apps, dan ubah master password (dilindungi re-autentikasi).
- [x] Implementasikan **Biometric Unlock Opsional** (UC-15): opt-in via `BiometricPrompt` + Android Keystore yang membungkus salinan DEK lokal perangkat, dengan fallback aman ke master password jika biometrik berubah/invalid.
- [x] Implementasikan **Encrypted Backup** (UC-11, FL-12): snapshot konsisten DB (+ file dokumen), manifest & format `v1`, enkripsi AEAD dengan password backup (PBKDF2-HMAC-SHA-256 + AES-256-GCM, independen dari Keystore perangkat), simpan via Android SAF, dan verifikasi hasil.
- [x] Implementasikan **Staged Restore** (UC-12, FL-13): pilih file via SAF, cek header/versi, dekripsi ke area staging privat, validasi integritas & struktur, konfirmasi pengguna, dan commit atomik/rollback (vault lama tetap utuh jika gagal).
- [ ] **Gate 4 (MVP Release Gate):** Uji backup & restore lintas perangkat/clean install, file korup/termodifikasi, password backup salah, dan operasi dalam mode pesawat.

---

### Fase 5 — Modul Personal Lanjutan *(Kerjakan Satu per Satu)*
Setiap penambahan tabel wajib disertai migration Room eksplisit dan pengujian fixture versi sebelumnya:
- [x] **5A. Tutorial & Link Manager** (UC-05, UC-14, FL-07): tabel `tutorial_links` + `tags`, validasi URL (`https`), pencarian/filter offline, buka tautan melalui Android Intent.
- [x] **5B. Finance Tracker** (UC-06, FL-08): tabel `finance_transactions` (`amount_minor` integer, kode mata uang ISO 4217), kalkulasi saldo di domain layer tanpa mencampur mata uang berbeda, filter periode/kategori, ringkasan/grafik, ekspor laporan eksplisit via SAF.
- [x] **5C. Private Notes** (UC-07, FL-09): tabel `private_notes` + `note_tags`, field-level encryption pada judul & isi, pencarian lokal in-memory saat terbuka, serta pembersihan state saat lock di tengah edit.
- [x] **5D. Document Vault** (UC-08, UC-16, FL-10): impor via SAF (batas 25 MB/file), streaming enkripsi AEAD ke `app-private/vault/documents/<opaque-id>.bin`, preview lokal untuk PDF/gambar/teks biasa, pembersihan file sementara, serta deteksi file/metadata yatim.

---

### Fase 6 — Hardening, Audit & Release
- [ ] Jalankan seluruh checklist pengujian di `SECURITY.md` (§14), matriks `FLOWCHART.md` (§18), dan `AGENTS.md` (§9).
- [ ] Uji **release build** (ProGuard/R8 aktif): verifikasi logcat bebas secret, proteksi recent-apps, *process death*, ruang penyimpanan penuh, dan migrasi lintas versi DB.
- [ ] Tinjau ulang seluruh teks UI dan dokumentasi pengguna agar tidak ada klaim keamanan berlebihan.
