# DATABASE.md --- Personal Vault

Dokumen ini mendefinisikan rancangan database lokal Personal Vault:
entitas, relasi, atribut, constraint, indeks, strategi penyimpanan file,
dan aturan migrasi.

> Status: rancangan awal untuk MVP dan pengembangan bertahap. Skema
> final harus disesuaikan setelah `SECURITY.md` dan `ARCHITECTURE.md`
> selesai. Jangan membuat database produksi hanya dari diagram
> konseptual ini tanpa review.

## 1. Tujuan Database

Database digunakan untuk: - menyimpan metadata vault dan konfigurasi
aplikasi - mengelola password akun digital - menyimpan tautan
tutorial/referensi - mencatat pemasukan dan pengeluaran - mengelola
catatan pribadi - mengelola metadata dokumen yang file-nya disimpan
terenkripsi - mengelola kategori dan tag - mendukung pencarian, filter,
dan laporan lokal

Seluruh fungsi inti berjalan tanpa server dan tanpa koneksi internet.

## 2. Teknologi dan Prinsip

Teknologi yang dituju: - Room sebagai lapisan akses database Android. -
SQLite sebagai mesin database lokal. - SQLCipher atau solusi setara yang
kompatibel untuk enkripsi database saat tersimpan. - Android Keystore
untuk melindungi material kunci sesuai rancangan `SECURITY.md`.

Prinsip: 1. Database berada di direktori privat aplikasi. 2. Room tidak
otomatis mengenkripsi database. Enkripsi harus benar-benar
diintegrasikan dan diuji. 3. Jangan menyimpan master password, recovery
key, atau encryption key dalam plaintext di tabel. 4. Gunakan foreign
key dan constraint untuk menjaga integritas relasi. 5. Gunakan transaksi
database untuk operasi yang mengubah beberapa tabel. 6. Nilai uang
disimpan sebagai integer dalam satuan terkecil mata uang, bukan floating
point. 7. Tanggal/waktu disimpan dalam format konsisten, disarankan UTC
epoch milliseconds atau ISO-8601 UTC; UI mengonversi ke zona waktu
lokal. 8. File besar tidak disimpan sebagai BLOB database untuk
penggunaan normal; simpan file terenkripsi di penyimpanan privat dan
metadata/lokasinya di database. 9. Gunakan migration eksplisit. Jangan
menggunakan destructive migration pada data pengguna.

## 3. Batasan Model Data MVP

-   Satu instalasi memiliki satu vault utama.
-   Tidak ada tabel akun pengguna online, session server, atau tabel
    sinkronisasi cloud.
-   Semua record data dimiliki oleh vault lokal tersebut.
-   Kategori dapat dipisahkan berdasarkan modul.
-   Tag dapat digunakan pada item yang mendukungnya.
-   Backup merupakan file eksternal terenkripsi; database hanya
    menyimpan metadata backup lokal jika fitur riwayat backup memang
    diperlukan. MVP tidak wajib menyimpan riwayat backup.

## 4. ERD Konseptual

``` mermaid
erDiagram
    VAULT_METADATA ||--o{ CATEGORIES : owns
    VAULT_METADATA ||--o{ PASSWORD_ENTRIES : owns
    VAULT_METADATA ||--o{ TUTORIAL_LINKS : owns
    VAULT_METADATA ||--o{ FINANCE_TRANSACTIONS : owns
    VAULT_METADATA ||--o{ PRIVATE_NOTES : owns
    VAULT_METADATA ||--o{ DOCUMENTS : owns
    VAULT_METADATA ||--o{ TAGS : owns
    VAULT_METADATA ||--o{ APP_SETTINGS : configures

    CATEGORIES ||--o{ PASSWORD_ENTRIES : classifies
    CATEGORIES ||--o{ TUTORIAL_LINKS : classifies
    CATEGORIES ||--o{ FINANCE_TRANSACTIONS : classifies
    CATEGORIES ||--o{ PRIVATE_NOTES : classifies
    CATEGORIES ||--o{ DOCUMENTS : classifies

    PASSWORD_ENTRIES ||--o{ PASSWORD_ENTRY_TAGS : has
    TAGS ||--o{ PASSWORD_ENTRY_TAGS : labels
    TUTORIAL_LINKS ||--o{ TUTORIAL_LINK_TAGS : has
    TAGS ||--o{ TUTORIAL_LINK_TAGS : labels
    PRIVATE_NOTES ||--o{ NOTE_TAGS : has
    TAGS ||--o{ NOTE_TAGS : labels
```

ERD ini menunjukkan relasi utama. `VAULT_METADATA` mewakili satu vault
lokal, bukan akun server.

## 5. Standar Kolom Umum

Kolom umum untuk tabel yang menyimpan item: - `id`: primary key lokal,
UUID string atau integer ID yang konsisten. - `created_at`: waktu
pembuatan. - `updated_at`: waktu pembaruan. - `deleted_at`: nullable;
hanya digunakan jika fitur Trash/soft delete disetujui.

Rekomendasi: - Gunakan UUID string untuk ID yang perlu stabil saat
ekspor/impor lintas perangkat. - Gunakan `INTEGER` untuk timestamp epoch
milliseconds. - Aktifkan foreign key enforcement. - Gunakan `NOT NULL`
untuk field wajib. - Hindari menyimpan data sensitif pada kolom yang
tidak diperlukan.

## 6. Rancangan Tabel

### 6.1 `vault_metadata`

Menyimpan metadata non-rahasia yang diperlukan untuk mengenali format
dan status vault. Tidak menyimpan master password atau recovery key
plaintext.

  --------------------------------------------------------------------------------
  Kolom                    Tipe SQLite                       Null Keterangan
  ------------------------ ---------------- --------------------- ----------------
  `id`                     TEXT                             Tidak Primary key;
                                                                  satu record
                                                                  untuk MVP

  `schema_version`         INTEGER                          Tidak Versi skema
                                                                  database

  `vault_format_version`   INTEGER                          Tidak Versi format
                                                                  vault

  `created_at`             INTEGER                          Tidak Waktu pembuatan

  `updated_at`             INTEGER                          Tidak Waktu pembaruan

  `key_config_version`     INTEGER                          Tidak Versi format
                                                                  konfigurasi
                                                                  kunci, bukan
                                                                  kunci itu
                                                                  sendiri
  --------------------------------------------------------------------------------

**Catatan:** detail salt, verifier, wrapped key, dan metadata KDF harus
ditetapkan di `SECURITY.md`. Jangan menambahkan kolom `master_password`
atau `recovery_key` plaintext.

### 6.2 `categories`

Kategori terikat pada satu modul agar kategori Password tidak tercampur
dengan kategori transaksi.

  ------------------------------------------------------------------------
  Kolom            Tipe SQLite                       Null Keterangan
  ---------------- ---------------- --------------------- ----------------
  `id`             TEXT                             Tidak Primary key

  `module_type`    TEXT                             Tidak `PASSWORD`,
                                                          `TUTORIAL`,
                                                          `FINANCE`,
                                                          `NOTE`,
                                                          `DOCUMENT`

  `name`           TEXT                             Tidak Nama kategori

  `icon`           TEXT                                Ya Nama ikon
                                                          opsional

  `color`          TEXT                                Ya Token/warna
                                                          tampilan
                                                          opsional

  `sort_order`     INTEGER                          Tidak Urutan tampilan

  `is_system`      INTEGER                          Tidak 1 untuk kategori
                                                          bawaan, 0 untuk
                                                          buatan pengguna

  `created_at`     INTEGER                          Tidak Waktu pembuatan

  `updated_at`     INTEGER                          Tidak Waktu pembaruan
  ------------------------------------------------------------------------

Constraint: - Unique `(module_type, name)` setelah normalisasi nama. -
`module_type` harus berasal dari daftar yang diizinkan. - Menghapus
kategori tidak boleh otomatis menghapus item. Item harus dipindahkan ke
kategori lain atau kategori menjadi `NULL`, sesuai keputusan UI.

### 6.3 `password_entries`

Menyimpan metadata akun dan password. Field rahasia harus dilindungi
sesuai desain enkripsi aplikasi.

  ------------------------------------------------------------------------------------
  Kolom                       Tipe SQLite                       Null Keterangan
  --------------------------- ---------------- --------------------- -----------------
  `id`                        TEXT                             Tidak Primary key

  `category_id`               TEXT                                Ya FK ke
                                                                     `categories.id`

  `service_name`              TEXT                             Tidak Nama layanan,
                                                                     misalnya
                                                                     Instagram

  `username`                  TEXT                                Ya Username/email;
                                                                     klasifikasikan
                                                                     sebagai data
                                                                     sensitif

  `password_ciphertext`       BLOB                             Tidak Password
                                                                     terenkripsi pada
                                                                     level aplikasi
                                                                     jika desain
                                                                     menggunakannya

  `password_nonce`            BLOB                             Tidak Nonce/IV untuk
                                                                     ciphertext

  `password_crypto_version`   INTEGER                          Tidak Versi format
                                                                     enkripsi field

  `login_url`                 TEXT                                Ya URL halaman login

  `notes_ciphertext`          BLOB                                Ya Catatan
                                                                     terenkripsi jika
                                                                     dipisahkan

  `notes_nonce`               BLOB                                Ya Nonce catatan

  `created_at`                INTEGER                          Tidak Waktu pembuatan

  `updated_at`                INTEGER                          Tidak Waktu pembaruan
  ------------------------------------------------------------------------------------

Catatan: - `username`, `login_url`, dan nama layanan tetap merupakan
informasi privat. Database terenkripsi melindunginya saat tersimpan. -
Bila enkripsi seluruh database sudah dipakai, enkripsi field tambahan
harus diputuskan berdasarkan threat model, bukan diterapkan tanpa
desain. - Jangan menyimpan password asli di kolom `TEXT`. - Jangan
mencatat password dalam log, analytics, exception, atau event debug.

### 6.4 `tutorial_links`

Menyimpan tautan dan metadata tutorial/referensi.

  -----------------------------------------------------------------------------
  Kolom                Tipe SQLite                       Null Keterangan
  -------------------- ---------------- --------------------- -----------------
  `id`                 TEXT                             Tidak Primary key

  `category_id`        TEXT                                Ya FK ke
                                                              `categories.id`

  `title`              TEXT                             Tidak Judul tutorial

  `url`                TEXT                             Tidak URL yang disimpan

  `source_type`        TEXT                                Ya `YOUTUBE`,
                                                              `TIKTOK`,
                                                              `FACEBOOK`,
                                                              `WEB`, `OTHER`

  `description`        TEXT                                Ya Ringkasan singkat

  `notes_ciphertext`   BLOB                                Ya Catatan pribadi
                                                              terenkripsi bila
                                                              diperlukan

  `notes_nonce`        BLOB                                Ya Nonce catatan

  `created_at`         INTEGER                          Tidak Waktu disimpan

  `updated_at`         INTEGER                          Tidak Waktu diperbarui
  -----------------------------------------------------------------------------

Aturan: - URL divalidasi pada domain layer. - Utamakan skema `https`. -
Jangan otomatis mengunduh video atau scraping konten platform. - Judul,
URL, dan catatan tetap merupakan data privat yang tersimpan lokal.

### 6.5 `finance_transactions`

Menyimpan transaksi keuangan manual.

  -----------------------------------------------------------------------------
  Kolom                Tipe SQLite                       Null Keterangan
  -------------------- ---------------- --------------------- -----------------
  `id`                 TEXT                             Tidak Primary key

  `category_id`        TEXT                                Ya FK ke
                                                              `categories.id`

  `transaction_type`   TEXT                             Tidak `INCOME` atau
                                                              `EXPENSE`

  `amount_minor`       INTEGER                          Tidak Nominal dalam
                                                              satuan terkecil
                                                              mata uang

  `currency_code`      TEXT                             Tidak Kode mata uang
                                                              ISO 4217,
                                                              misalnya `IDR`

  `transaction_date`   INTEGER                          Tidak Tanggal
                                                              transaksi,
                                                              disimpan
                                                              konsisten

  `description`        TEXT                                Ya Keterangan
                                                              singkat

  `notes_ciphertext`   BLOB                                Ya Catatan sensitif
                                                              terenkripsi bila
                                                              diperlukan

  `notes_nonce`        BLOB                                Ya Nonce catatan

  `created_at`         INTEGER                          Tidak Waktu pencatatan

  `updated_at`         INTEGER                          Tidak Waktu pembaruan
  -----------------------------------------------------------------------------

Aturan: - `amount_minor` harus lebih besar dari nol. - Jangan gunakan
`REAL` atau `FLOAT` untuk nominal. - Jangan menjumlahkan nominal dengan
kode mata uang berbeda secara langsung. - `IDR` tidak memiliki pecahan
subunit yang digunakan dalam transaksi umum; implementasi harus
menetapkan aturan satuan dengan jelas. - Ringkasan saldo harus
mendefinisikan apakah menghitung saldo kumulatif atau saldo periode.

### 6.6 `private_notes`

Menyimpan catatan pribadi. Isi catatan sebaiknya dienkripsi pada level
aplikasi jika desain keamanan menetapkannya.

  -----------------------------------------------------------------------------
  Kolom                Tipe SQLite                       Null Keterangan
  -------------------- ---------------- --------------------- -----------------
  `id`                 TEXT                             Tidak Primary key

  `category_id`        TEXT                                Ya FK ke
                                                              `categories.id`

  `title_ciphertext`   BLOB                             Tidak Judul terenkripsi
                                                              jika field-level
                                                              encryption
                                                              digunakan

  `title_nonce`        BLOB                             Tidak Nonce judul

  `body_ciphertext`    BLOB                             Tidak Isi catatan
                                                              terenkripsi

  `body_nonce`         BLOB                             Tidak Nonce isi

  `crypto_version`     INTEGER                          Tidak Versi format
                                                              enkripsi

  `created_at`         INTEGER                          Tidak Waktu pembuatan

  `updated_at`         INTEGER                          Tidak Waktu pembaruan
  -----------------------------------------------------------------------------

Catatan: - Jika judul perlu ditampilkan pada daftar saat vault terbuka,
aplikasi mendekripsinya di memori setelah otorisasi. - Pencarian
full-text atas ciphertext tidak dapat dilakukan secara langsung. Pilihan
pencarian harus ditentukan di `ARCHITECTURE.md`/`SECURITY.md`, misalnya
pencarian lokal setelah data didekripsi saat vault terbuka atau indeks
pencarian khusus dengan trade-off kebocoran metadata.

### 6.7 `documents`

Menyimpan metadata dokumen. Isi file disimpan sebagai file terenkripsi
di direktori privat aplikasi, bukan sebagai file plaintext publik.

  ------------------------------------------------------------------------------------
  Kolom                       Tipe SQLite                       Null Keterangan
  --------------------------- ---------------- --------------------- -----------------
  `id`                        TEXT                             Tidak Primary key

  `category_id`               TEXT                                Ya FK ke
                                                                     `categories.id`

  `display_name_ciphertext`   BLOB                             Tidak Nama tampilan
                                                                     terenkripsi jika
                                                                     diperlukan

  `display_name_nonce`        BLOB                             Tidak Nonce nama

  `mime_type`                 TEXT                                Ya MIME type

  `size_bytes`                INTEGER                          Tidak Ukuran asli

  `encrypted_relative_path`   TEXT                             Tidak Path relatif
                                                                     dalam direktori
                                                                     privat, bukan
                                                                     path publik

  `file_crypto_version`       INTEGER                          Tidak Versi format
                                                                     enkripsi file

  `file_nonce`                BLOB                             Tidak Nonce/metadata
                                                                     enkripsi sesuai
                                                                     format file

  `created_at`                INTEGER                          Tidak Waktu impor

  `updated_at`                INTEGER                          Tidak Waktu pembaruan
  ------------------------------------------------------------------------------------

Aturan: - Jangan menyimpan absolute path perangkat yang tidak stabil. -
Jangan menyimpan file plaintext permanen di shared storage. - Gunakan
nama file internal acak/opaque agar nama dokumen tidak bocor melalui
path. - Preview memerlukan proses dekripsi sementara yang dibatasi dan
dibersihkan sesuai kemampuan platform. - `mime_type` dan ukuran file
juga dapat mengungkap metadata; lindungi database secara keseluruhan.

### 6.8 `tags`

Tag umum yang dapat dipakai oleh beberapa jenis item.

  Kolom          Tipe SQLite      Null Keterangan
  -------------- ------------- ------- -----------------
  `id`           TEXT            Tidak Primary key
  `name`         TEXT            Tidak Nama tag
  `created_at`   INTEGER         Tidak Waktu pembuatan

Constraint: - Nama tag dinormalisasi dan unik. - Jika perlu membatasi
tag per modul, tambahkan `module_type` dan constraint unik
`(module_type, name)`.

### 6.9 Tabel relasi tag

Relasi many-to-many disimpan dalam tabel penghubung.

**`password_entry_tags`**

  Kolom                 Tipe   Keterangan
  --------------------- ------ -----------------------------
  `password_entry_id`   TEXT   FK ke `password_entries.id`
  `tag_id`              TEXT   FK ke `tags.id`

Primary key gabungan: `(password_entry_id, tag_id)`.

**`tutorial_link_tags`**

  Kolom                Tipe   Keterangan
  -------------------- ------ ---------------------------
  `tutorial_link_id`   TEXT   FK ke `tutorial_links.id`
  `tag_id`             TEXT   FK ke `tags.id`

Primary key gabungan: `(tutorial_link_id, tag_id)`.

**`note_tags`**

  Kolom       Tipe   Keterangan
  ----------- ------ --------------------------
  `note_id`   TEXT   FK ke `private_notes.id`
  `tag_id`    TEXT   FK ke `tags.id`

Primary key gabungan: `(note_id, tag_id)`.

Gunakan `ON DELETE CASCADE` untuk baris penghubung ketika item atau tag
dihapus, tetapi jangan menerapkan cascade dari kategori ke item utama.

### 6.10 `app_settings`

Menyimpan preferensi aplikasi non-rahasia. Pengaturan yang memengaruhi
kunci atau autentikasi harus dirancang bersama `SECURITY.md`.

  Kolom          Tipe SQLite      Null Keterangan
  -------------- ------------- ------- ------------------------------
  `key`          TEXT            Tidak Primary key
  `value`        TEXT               Ya Nilai preferensi non-rahasia
  `updated_at`   INTEGER         Tidak Waktu pembaruan

Contoh key: - `theme_mode` - `auto_lock_timeout_seconds` -
`clipboard_clear_timeout_seconds` - `biometric_enabled` -
`protect_recent_apps`

Jangan simpan master password, recovery key, atau raw encryption key
pada tabel ini. Preferensi sederhana juga dapat disimpan menggunakan
DataStore; pilih satu sumber kebenaran agar tidak terjadi duplikasi.

## 7. Ringkasan Relasi

  -----------------------------------------------------------------------
  Relasi                  Kardinalitas            Keterangan
  ----------------------- ----------------------- -----------------------
  Vault → Categories      1:N                     Satu vault memiliki
                                                  banyak kategori

  Vault → Password        1:N                     Satu vault memiliki
  Entries                                         banyak akun

  Vault → Tutorial Links  1:N                     Satu vault memiliki
                                                  banyak link

  Vault → Transactions    1:N                     Satu vault memiliki
                                                  banyak transaksi

  Vault → Private Notes   1:N                     Satu vault memiliki
                                                  banyak catatan

  Vault → Documents       1:N                     Satu vault memiliki
                                                  banyak dokumen

  Category → Item         1:N                     Satu kategori dapat
                                                  digunakan banyak item
                                                  dalam modulnya

  Password Entry ↔ Tags   M:N                     Melalui
                                                  `password_entry_tags`

  Tutorial Link ↔ Tags    M:N                     Melalui
                                                  `tutorial_link_tags`

  Private Note ↔ Tags     M:N                     Melalui `note_tags`
  -----------------------------------------------------------------------

## 8. Indeks yang Disarankan

Indeks awal: - `categories(module_type, name)` -
`password_entries(category_id, updated_at)` -
`tutorial_links(category_id, created_at)` -
`finance_transactions(transaction_date, transaction_type)` -
`finance_transactions(category_id, transaction_date)` -
`private_notes(category_id, updated_at)` -
`documents(category_id, created_at)` - setiap foreign key pada tabel
penghubung

Pencarian: - Indeks B-tree cocok untuk kolom metadata yang dapat dicari
langsung. - Pencarian teks pada data terenkripsi memerlukan strategi
khusus. - Jangan membuat indeks plaintext untuk password, isi catatan,
atau metadata sensitif tanpa analisis kebocoran. - FTS5 hanya dapat
digunakan untuk teks yang tersedia dalam bentuk plaintext pada indeks;
jangan menganggap FTS otomatis aman untuk konten rahasia.

## 9. Soft Delete, Trash, dan Penghapusan

MVP dapat memilih penghapusan langsung dengan konfirmasi. Jika fitur
Trash ditambahkan: - tambahkan `deleted_at` pada tabel item yang
relevan - item terhapus tidak tampil pada daftar normal - pemulihan
harus mempertahankan relasi kategori/tag jika masih tersedia -
penghapusan permanen menghapus file terenkripsi terkait dan metadata -
jelaskan bahwa penghapusan dari database/file system tidak menjamin
secure erase pada media flash

Jangan menambahkan soft delete setengah jadi yang membuat data lama
tetap muncul pada pencarian atau ekspor.

## 10. Penyimpanan File

File dokumen terenkripsi disimpan di direktori privat aplikasi, misalnya
struktur konseptual:

``` text
app-private/
  vault/
    database/
      personal_vault.db
    documents/
      <opaque-file-id>.bin
    staging/
      temporary-encrypted-or-decrypted-files/
```

Ketentuan: - nama file internal tidak memuat nama dokumen asli - file
dienkripsi sebelum disimpan permanen - file sementara memiliki masa
hidup sesingkat mungkin - operasi impor, rename, dan delete harus
menjaga konsistensi metadata database dan file - jika proses mati di
tengah operasi, aplikasi harus dapat mendeteksi dan membersihkan file
yatim atau metadata yatim - jangan membuat path absolut sebagai bagian
dari kontrak data

## 11. Strategi Backup dan Restore

Backup bukan sekadar menyalin file database yang sedang terbuka.

Backup harus: 1. membuat snapshot konsisten 2. mencakup database dan
seluruh file dokumen terenkripsi yang terkait 3. menyimpan manifest dan
versi format 4. mengenkripsi paket backup menggunakan mekanisme yang
ditetapkan di `SECURITY.md` 5. menyertakan checksum/integrity protection
yang sesuai 6. tidak menyertakan master password, recovery key, atau raw
key plaintext 7. diverifikasi sebelum dilaporkan berhasil

Restore harus: 1. memvalidasi header dan versi 2. meminta kredensial
backup 3. memverifikasi autentikasi dan integritas 4. mengekstrak ke
staging privat 5. memvalidasi relasi database dan file 6. meminta
konfirmasi pengguna jika data aktif akan diganti 7. melakukan commit
secara atomik atau memakai rollback 8. menjaga vault lama jika proses
gagal

## 12. Contoh DDL Konseptual

DDL berikut hanya ilustrasi struktur relasi dan constraint. Implementasi
final harus menggunakan Room entities/migrations dan menyesuaikan
dukungan SQLCipher.

``` sql
PRAGMA foreign_keys = ON;

CREATE TABLE categories (
    id TEXT PRIMARY KEY NOT NULL,
    module_type TEXT NOT NULL,
    name TEXT NOT NULL,
    icon TEXT,
    color TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_system INTEGER NOT NULL DEFAULT 0 CHECK (is_system IN (0, 1)),
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    UNIQUE (module_type, name)
);

CREATE TABLE password_entries (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT,
    service_name TEXT NOT NULL,
    username TEXT,
    password_ciphertext BLOB NOT NULL,
    password_nonce BLOB NOT NULL,
    password_crypto_version INTEGER NOT NULL,
    login_url TEXT,
    notes_ciphertext BLOB,
    notes_nonce BLOB,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL
);

CREATE TABLE tutorial_links (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT,
    title TEXT NOT NULL,
    url TEXT NOT NULL,
    source_type TEXT,
    description TEXT,
    notes_ciphertext BLOB,
    notes_nonce BLOB,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL
);

CREATE TABLE finance_transactions (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT,
    transaction_type TEXT NOT NULL CHECK (transaction_type IN ('INCOME', 'EXPENSE')),
    amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
    currency_code TEXT NOT NULL,
    transaction_date INTEGER NOT NULL,
    description TEXT,
    notes_ciphertext BLOB,
    notes_nonce BLOB,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL
);

CREATE TABLE private_notes (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT,
    title_ciphertext BLOB NOT NULL,
    title_nonce BLOB NOT NULL,
    body_ciphertext BLOB NOT NULL,
    body_nonce BLOB NOT NULL,
    crypto_version INTEGER NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL
);

CREATE TABLE documents (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT,
    display_name_ciphertext BLOB NOT NULL,
    display_name_nonce BLOB NOT NULL,
    mime_type TEXT,
    size_bytes INTEGER NOT NULL CHECK (size_bytes >= 0),
    encrypted_relative_path TEXT NOT NULL UNIQUE,
    file_crypto_version INTEGER NOT NULL,
    file_nonce BLOB NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL
);

CREATE INDEX idx_password_category_updated
    ON password_entries(category_id, updated_at);

CREATE INDEX idx_tutorial_category_created
    ON tutorial_links(category_id, created_at);

CREATE INDEX idx_finance_date_type
    ON finance_transactions(transaction_date, transaction_type);

CREATE INDEX idx_finance_category_date
    ON finance_transactions(category_id, transaction_date);
```

Penting: - DDL contoh belum mencakup seluruh tabel, seperti vault
metadata, tags, join tables, dan settings. - Jangan menyalin DDL ini
langsung ke produksi tanpa migration, review constraint, dan
pengujian. - Kolom `password_ciphertext`, nonce, dan crypto version
merupakan pola konseptual. Format enkripsi final harus ditentukan di
`SECURITY.md`. - Jika seluruh database dienkripsi oleh SQLCipher,
evaluasi apakah field-level encryption tambahan memang diperlukan untuk
threat model.

## 13. Strategi Room Entity dan DAO

Rekomendasi pemisahan: - `entity/`: Room entities - `dao/`: query dan
operasi database - `database/`: database class dan migration -
`repository/`: implementasi repository - `model/`: model domain yang
tidak bergantung pada Room

Aturan: - UI tidak mengakses DAO secara langsung. - ViewModel memanggil
use case/repository. - DAO tidak melakukan enkripsi sendiri; enkripsi
berada pada lapisan data/security yang teruji. - Query sensitif tidak
boleh menulis konten rahasia ke log. - Gunakan `Flow` untuk observasi
data dan coroutine untuk operasi I/O.

## 14. Migration dan Integritas

-   Setiap perubahan skema menaikkan database version.
-   Buat migration eksplisit dari setiap versi yang didukung.
-   Uji migration dengan database fixture versi sebelumnya.
-   Jangan menggunakan `fallbackToDestructiveMigration()` untuk data
    pengguna.
-   Uji foreign key, transaksi multi-tabel, dan pemulihan setelah proses
    terhenti.
-   Backup format memiliki versi terpisah dari versi skema Room.
-   Migrasi skema tidak boleh mengubah atau membuang ciphertext tanpa
    strategi migrasi kriptografi.

## 15. Kriteria Penerimaan Database

-   [ ] ERD konsisten dengan use case.
-   [ ] Semua tabel memiliki primary key.
-   [ ] Foreign key dan constraint didefinisikan.
-   [ ] Tidak ada master password atau recovery key plaintext.
-   [ ] Nominal keuangan menggunakan integer.
-   [ ] File dokumen disimpan terenkripsi di direktori privat.
-   [ ] Strategi pencarian data terenkripsi ditentukan.
-   [ ] Migration eksplisit tersedia.
-   [ ] Backup mencakup database dan file dokumen.
-   [ ] Restore menjaga vault lama ketika gagal.
-   [ ] Pengujian integritas dan migrasi disiapkan.

## 16. Keputusan Baseline Fase 0 (2026-12-08)

Keputusan berikut telah ditetapkan untuk baseline MVP dan harus
diverifikasi selama implementasi/pengujian:

1.  **Enkripsi database & field-level:** Database penuh dienkripsi
    menggunakan `net.zetetic:sqlcipher-android` + Room (versi artefak
    diverifikasi pada Fase 1/2), ditambah enkripsi field-level
    AES-256-GCM (*defense-in-depth*) untuk
    `password_entries.password_ciphertext` serta `private_notes`
    (`title_ciphertext`, `body_ciphertext`) menggunakan subkey terpisah
    (`HKDF-SHA-256`).
2.  **Format ID:** Menggunakan UUID string (`TEXT`) agar stabil saat
    ekspor/impor lintas perangkat.
3.  **Strategi pencarian data terenkripsi:** Pencarian dilakukan secara
    lokal di memori setelah vault dibuka dan field didekripsi; tidak ada
    indeks FTS plaintext untuk rahasia.
4.  **Trash vs hapus langsung:** MVP menggunakan penghapusan langsung
    dengan konfirmasi eksplisit pengguna (fitur Trash/soft delete tidak
    masuk MVP).
5.  **Batas dokumen & tipe yang didukung:** Maksimal 25 MB per file pada
    MVP; preview lokal hanya untuk PDF, gambar (`image/jpeg`,
    `image/png`, `image/webp`), dan teks biasa; format lain dapat
    disimpan terenkripsi tanpa preview.
6.  **Kebijakan mata uang dan definisi saldo:** Nominal menggunakan
    integer `amount_minor` + kode ISO 4217 (default dapat dikonfigurasi,
    mis. `IDR` dengan 0 angka desimal minor ditangani eksplisit), tidak
    pernah menjumlahkan mata uang berbeda, dan saldo dijelaskan sebagai
    hasil pencatatan manual.
7.  **Status field metadata lain:** `service_name`, `login_url`, dan
    metadata `tutorial_links` dilindungi oleh enkripsi database penuh
    SQLCipher tanpa enkripsi field tambahan pada MVP.
8.  **Format backup & kompatibilitas lintas perangkat:** Kontainer
    terenkripsi berversi (`v1`) berisi snapshot database, file dokumen
    terenkripsi, dan manifest; kunci backup acak dibungkus dengan
    PBKDF2-HMAC-SHA-256 dari password backup + AES-256-GCM sehingga
    independen dari Android Keystore perangkat asal.
9.  **Retensi file sementara & pembersihan file yatim:** File sementara
    berada di direktori privat `staging/` dan segera dihapus setelah
    preview/impor/backup/restore selesai atau dibatalkan; pemeriksaan
    rekonsiliasi membersihkan file atau metadata yatim jika proses
    terhenti mendadak.

Detail parameter kriptografi, KDF, hierarki kunci, dan pemulihan diatur
di `SECURITY.md`.
