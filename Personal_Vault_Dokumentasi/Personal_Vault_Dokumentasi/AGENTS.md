# AGENTS.md --- Personal Vault

Dokumen ini adalah instruksi kerja untuk coding agent (termasuk
Antigravity) saat mengembangkan **Personal Vault**. Ikuti instruksi ini
sebelum mengubah kode.

## 1. Tujuan proyek

Bangun aplikasi Android **offline-first** untuk menyimpan informasi
pribadi dalam satu tempat dengan perlindungan keamanan yang kuat.
Aplikasi tidak membutuhkan akun online, backend, atau koneksi internet
untuk fungsi utamanya.

Modul utama: 1. Password Vault 2. Tutorial & Link Manager 3. Finance
Tracker 4. Private Notes 5. Document Vault 6. Custom Categories 7.
Security & Settings 8. Encrypted Backup & Restore

## 2. Prinsip yang tidak boleh dilanggar

-   **Local-first:** data pengguna tetap berada di perangkat, kecuali
    pengguna secara eksplisit mengekspor backup.
-   **Privacy-first:** jangan mengirim telemetri, analytics, crash
    payload berisi data pribadi, atau konten pengguna ke layanan
    eksternal.
-   **Security-first:** data sensitif harus dienkripsi saat tersimpan;
    jangan mengandalkan penyamaran UI atau PIN sebagai pengganti
    enkripsi.
-   **No secrets in source:** jangan menaruh password, kunci, token,
    atau data pribadi di source code, resource, log, atau file
    konfigurasi.
-   **Least privilege:** minta izin Android hanya jika fitur benar-benar
    membutuhkannya.
-   **Explicit user action:** tidak ada sinkronisasi cloud, upload, atau
    pembagian data otomatis.
-   **Honest security claims:** jangan menyebut aplikasi "100% aman"
    atau mengklaim keamanan telah teruji tanpa bukti pengujian.

## 3. Keputusan awal / asumsi produk

Gunakan keputusan berikut sebagai baseline versi pertama. Jika pemilik
proyek mengubahnya, perbarui dokumentasi dan migrasi yang diperlukan
sebelum implementasi.

-   Satu vault utama per instalasi/perangkat untuk MVP.
-   Tidak ada registrasi atau login server.
-   Master password dibuat saat setup pertama.
-   Biometrik Android boleh digunakan sebagai cara membuka vault setelah
    konfigurasi aman; biometrik bukan pengganti mekanisme pemulihan.
-   Modul sensitif dapat dikunci kembali (re-lock) dan meminta
    autentikasi ulang. Untuk MVP, gunakan autentikasi ulang vault; PIN
    independen per modul belum menjadi kebutuhan wajib.
-   Sediakan recovery key yang dibuat sekali, ditampilkan dengan
    peringatan, dan harus disimpan pengguna secara offline. Recovery key
    tidak boleh dikirim atau disimpan di server.
-   Backup hanya melalui tindakan eksplisit pengguna dan selalu
    terenkripsi.
-   Dokumen/lampiran disimpan dalam direktori privat aplikasi dan
    dienkripsi sebelum ditulis ke disk.
-   Data finansial dimasukkan manual; tidak ada integrasi bank/e-wallet.
-   Link tutorial menyimpan URL dan metadata yang dimasukkan pengguna;
    tidak mengambil konten media sosial secara otomatis.
-   Aplikasi harus tetap berguna tanpa internet. Fitur membuka URL tentu
    memerlukan koneksi untuk mengakses situs tujuan.

## 4. Teknologi yang dituju

-   Platform: Android
-   Bahasa: Kotlin
-   UI: Jetpack Compose
-   Arsitektur: MVVM atau pendekatan berlapis yang konsisten (UI →
    ViewModel → Use Case/Repository → Data Source)
-   Database: Room (SQLite)
-   Enkripsi database: SQLCipher atau solusi database terenkripsi yang
    kompatibel dan terpelihara
-   Kunci: Android Keystore
-   Biometrik: AndroidX Biometric / BiometricPrompt
-   Preferensi non-sensitif: DataStore
-   Build: Gradle
-   Pengujian: unit test, instrumented test, dan pengujian keamanan yang
    relevan

Jangan mengasumsikan bahwa Room dengan sendirinya mengenkripsi database.
Integrasi SQLCipher harus diverifikasi terhadap versi Room/SQLite yang
dipakai. Jika kompatibilitas tidak dapat dipastikan, hentikan
implementasi enkripsi database dan ajukan alternatif teknis yang teruji;
jangan diam-diam menyimpan data sensitif tanpa enkripsi.

## 5. Struktur modul produk

### 5.1 Password Vault

Setiap entri dapat memiliki: - nama layanan/platform - kategori -
username/email - password - URL login - catatan - tanggal dibuat dan
diperbarui

Fitur: - tambah, lihat, edit, hapus - pencarian dan filter kategori -
tampil/sembunyikan password - salin username/password - generator
password lokal - konfirmasi sebelum menghapus - clipboard dibersihkan
setelah waktu singkat jika platform mengizinkan

Password tidak boleh muncul dalam log, notifikasi, crash report, preview
aplikasi di recent apps, atau analytics.

### 5.2 Tutorial & Link Manager

Setiap item dapat memiliki: - judul - URL - platform/sumber (YouTube,
TikTok, Facebook, situs lain) - kategori dan tag - deskripsi/catatan -
tanggal disimpan

Fitur: - tambah, edit, hapus, cari, filter - buka URL melalui
aplikasi/browser yang tersedia - validasi URL dan skema yang diizinkan
(utamakan https) - jangan melakukan scraping atau mengunduh video secara
otomatis

### 5.3 Finance Tracker

Data transaksi: - tipe: pemasukan atau pengeluaran - nominal dalam
satuan integer terkecil yang sesuai mata uang (hindari floating point) -
mata uang (default dapat dikonfigurasi; jangan hardcode asumsi untuk
semua pengguna) - kategori - tanggal - catatan opsional

Fitur: - tambah, edit, hapus transaksi - ringkasan saldo berdasarkan
transaksi - filter periode dan kategori - ringkasan bulanan/tahunan -
ekspor laporan hanya atas permintaan pengguna

Jelaskan dengan jelas bahwa angka saldo merupakan hasil pencatatan
manual, bukan saldo rekening aktual.

### 5.4 Private Notes

-   judul
-   isi
-   kategori/tag
-   waktu dibuat/diperbarui
-   tambah, edit, hapus, cari
-   konten terenkripsi saat tersimpan

### 5.5 Document Vault

-   impor dokumen melalui Android Storage Access Framework
-   salin ke penyimpanan privat aplikasi
-   enkripsi sebelum penyimpanan permanen
-   simpan metadata (nama tampilan, tipe, ukuran, tanggal)
-   preview hanya jika format didukung secara lokal
-   hapus file terenkripsi dan metadata dengan penanganan yang aman
-   jangan meminta akses luas ke seluruh penyimpanan jika SAF sudah
    cukup

### 5.6 Custom Categories

Kategori memiliki: - nama - ikon/warna opsional - jenis modul terkait -
urutan tampilan

Hindari kategori yang sama persis dalam modul yang sama jika itu
membingungkan pengguna.

## 6. Keamanan dan model ancaman

Anggap risiko berikut: - perangkat dipinjam atau dibuka orang lain -
perangkat hilang - backup dicuri - aplikasi ditutup paksa atau perangkat
mati saat operasi tulis - pengguna lupa master password - clipboard
dibaca aplikasi lain - data sensitif bocor melalui log, screenshot
preview, file sementara, atau notifikasi - aplikasi berjalan pada
perangkat yang telah di-root/terkompromi

Persyaratan: 1. Gunakan derivasi kunci berbasis password yang sesuai
standar dan parameter yang dapat dikonfigurasi secara aman (misalnya
Argon2id jika pustaka terpelihara dan sesuai platform; atau
PBKDF2-HMAC-SHA-256 dengan parameter kuat bila ada alasan
kompatibilitas). Jangan membuat algoritma kriptografi sendiri. 2.
Gunakan enkripsi terautentikasi seperti AES-256-GCM untuk file/field
yang dienkripsi terpisah. 3. Nonce/IV harus unik untuk setiap enkripsi
dengan kunci yang sama. 4. Pisahkan password pengguna, kunci enkripsi
data, dan kunci pembungkus (key-encryption key) secara konseptual. 5.
Gunakan Android Keystore untuk melindungi kunci perangkat; pahami bahwa
kunci yang hanya terikat perangkat tidak otomatis bisa dipulihkan pada
perangkat baru. 6. Jangan menyimpan master password atau recovery key
dalam plaintext. 7. Recovery key harus memiliki entropi yang memadai,
ditampilkan satu kali saat setup, dan diverifikasi bahwa pengguna telah
menyimpannya. 8. Jangan membuat "lupa password" yang melewati enkripsi.
Jika tidak ada recovery key, data terenkripsi memang tidak dapat
dipulihkan. 9. Kunci vault saat aplikasi masuk background sesuai batas
waktu yang ditentukan; lindungi tampilan recent-apps dengan FLAG_SECURE
bila sesuai kebutuhan produk. 10. Jangan mengandalkan biometrik saja
untuk melindungi data yang perlu bertahan saat perangkat berganti atau
biometrik direset. 11. Backup harus memakai format versi, salt/nonce
unik, KDF yang kuat, enkripsi terautentikasi, dan validasi integritas
sebelum restore. 12. Jangan menghapus atau menimpa data lama sebelum
backup baru berhasil diverifikasi dan proses restore dipastikan valid.
13. Hapus data sensitif dari memori sebisa mungkin setelah digunakan;
pahami keterbatasan penghapusan memori pada managed runtime Kotlin/JVM.
14. Tambahkan batas percobaan/rate limiting yang masuk akal untuk
autentikasi, tanpa membuat mekanisme pemulihan mustahil.

Sebelum merilis aplikasi, lakukan review desain keamanan. Implementasi
kriptografi harus menggunakan pustaka yang dikenal dan terpelihara;
seluruh detail parameter harus dicatat dalam `SECURITY.md`.

## 7. Aturan UI/UX

-   Desain modern, bersih, mudah dipahami, dan nyaman digunakan satu
    tangan.
-   Sediakan tema terang/gelap bila tidak menambah risiko atau
    kompleksitas berlebihan.
-   Navigasi utama konsisten.
-   Berikan status kosong, loading, error, dan konfirmasi tindakan
    destruktif.
-   Sediakan indikator status terkunci/tidak terkunci.
-   Jangan tampilkan password secara default.
-   Jangan menaruh data sensitif pada preview, notifikasi, atau label
    aksesibilitas yang tidak diperlukan.
-   Aksesibilitas: ukuran teks, kontras, label semantik, dan target
    sentuh yang layak.
-   Jangan mengorbankan keamanan demi animasi atau efek visual.

## 8. Aturan arsitektur dan kualitas kode

-   Pisahkan UI, domain, dan data layer.
-   Gunakan repository untuk akses data.
-   ViewModel tidak boleh mengakses database secara langsung.
-   Operasi I/O dan kriptografi tidak boleh dijalankan di main thread.
-   Gunakan coroutine/Flow secara konsisten.
-   Validasi input di domain/data layer, bukan hanya di UI.
-   Gunakan database migration yang eksplisit; jangan memakai
    destructive migration untuk data pengguna.
-   Semua operasi penyimpanan penting harus atomik atau memiliki
    strategi pemulihan.
-   Hindari dependency yang tidak terpelihara dan permission yang tidak
    dibutuhkan.
-   Jangan menambahkan fitur, library, atau layanan online tanpa alasan
    dan persetujuan pemilik proyek.

## 9. Pengujian wajib

Minimal uji: - setup pertama dan pembukaan vault - password salah dan
autentikasi dibatalkan - lock/unlock modul - CRUD seluruh modul -
pencarian dan filter - database kosong dan data dalam jumlah besar -
aplikasi ditutup paksa saat operasi tulis - auto-lock saat background -
clipboard timeout - backup, password backup salah, file rusak, dan
restore - recovery key benar/salah - migrasi database - file besar dan
format dokumen yang tidak didukung - tidak ada data sensitif pada log -
mode pesawat: seluruh fungsi inti tetap berjalan

Jangan menyatakan pengujian lulus jika belum benar-benar dijalankan.
Catat hasil, perangkat/emulator, versi Android, dan langkah reproduksi.

## 10. Alur kerja agent

Sebelum mengerjakan tugas: 1. Baca `README.md`, `ROADMAP.md`,
`ARCHITECTURE.md`, `DATABASE.md`, dan `SECURITY.md` jika tersedia. 2.
Periksa struktur repo dan status perubahan yang sudah ada. 3.
Identifikasi dampak perubahan terhadap keamanan, skema database, dan
dokumentasi. 4. Buat rencana singkat sebelum perubahan besar.

Saat mengerjakan: - Kerjakan satu milestone atau satu fitur terukur
dalam satu waktu. - Jangan mengubah keputusan arsitektur tanpa
menjelaskan alasan dan dampaknya. - Jangan menghapus data, file,
migration, atau konfigurasi yang sudah ada tanpa persetujuan. - Jangan
menambahkan kredensial atau data nyata untuk pengujian. - Buat test
untuk perilaku baru dan perbaiki test yang terdampak.

Setelah mengerjakan: 1. Jalankan build dan test yang relevan. 2.
Laporkan file yang diubah. 3. Laporkan perintah yang dijalankan dan
hasilnya. 4. Jelaskan risiko, keterbatasan, dan pekerjaan yang belum
selesai. 5. Perbarui dokumentasi yang relevan.

## 11. Batas MVP

MVP berfokus pada: 1. fondasi proyek dan desain keamanan 2. setup vault,
master password, dan recovery key 3. database lokal terenkripsi 4.
Password Vault 5. lock/unlock dan auto-lock 6. backup/restore
terenkripsi

Jangan mulai semua modul sekaligus. Setelah fondasi keamanan ditinjau
dan diuji, lanjutkan ke Tutorial & Link Manager, Finance Tracker,
Private Notes, lalu Document Vault.

## 12. Kriteria selesai

Sebuah fitur dianggap selesai hanya jika: - perilakunya sesuai
requirement - data sensitif dilindungi - validasi dan error handling
tersedia - test relevan lulus - build berhasil - dokumentasi
diperbarui - tidak ada klaim keamanan atau keberhasilan test yang tidak
terbukti
