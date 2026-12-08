# Personal Vault

**Personal Vault** adalah aplikasi Android offline-first untuk menyimpan
dan mengelola informasi pribadi dalam satu tempat. Aplikasi dirancang
agar data tetap berada di perangkat pengguna, dengan perlindungan
enkripsi dan kontrol akses.

> Status: **Perencanaan / belum siap produksi.** Dokumen ini menjelaskan
> tujuan dan rancangan awal. Fitur, teknologi, serta tingkat keamanan
> harus diverifikasi selama implementasi dan pengujian.

## Daftar Isi

-   [Tujuan](#tujuan)
-   [Prinsip Produk](#prinsip-produk)
-   [Fitur Utama](#fitur-utama)
-   [Konsep Penggunaan](#konsep-penggunaan)
-   [Keamanan dan Privasi](#keamanan-dan-privasi)
-   [Teknologi yang Direncanakan](#teknologi-yang-direncanakan)
-   [Arsitektur Konseptual](#arsitektur-konseptual)
-   [Struktur Dokumentasi](#struktur-dokumentasi)
-   [Roadmap](#roadmap)
-   [Batasan](#batasan)
-   [Status Pengembangan](#status-pengembangan)

## Tujuan

Menyediakan brankas digital pribadi yang dapat digunakan tanpa akun
online dan tanpa koneksi internet untuk fungsi inti. Pengguna dapat
menyimpan password akun, tutorial yang ditemukan di media sosial,
catatan, transaksi keuangan, serta dokumen penting.

Aplikasi ditujukan untuk penggunaan pribadi pada perangkat Android. MVP
menggunakan satu vault utama per instalasi/perangkat. Tidak ada
registrasi atau login server.

## Prinsip Produk

1.  **Offline-first:** fitur inti berjalan tanpa internet.
2.  **Local-first:** data disimpan di penyimpanan lokal aplikasi.
3.  **Privacy-first:** tidak ada pengiriman data pribadi otomatis ke
    server.
4.  **Security-first:** informasi sensitif dienkripsi, bukan hanya
    disembunyikan dari tampilan.
5.  **User-controlled backup:** backup hanya dilakukan atas tindakan
    pengguna dan selalu terenkripsi.
6.  **Simple to use:** navigasi sederhana, pencarian mudah, dan kategori
    dapat disesuaikan.

## Fitur Utama

### 1. Password Vault

Menyimpan informasi login seperti: - Instagram, Facebook, TikTok, dan
media sosial lain - Gmail, Outlook, dan layanan email - akun kampus atau
pekerjaan - layanan hosting dan developer tools - akun game dan layanan
digital lainnya

Data entri dapat berisi nama layanan, kategori, username/email,
password, URL login, catatan, dan waktu perubahan.

Fitur yang direncanakan: - tambah, lihat, edit, dan hapus entri -
kategori bawaan dan kategori buatan pengguna - pencarian dan filter -
tampil/sembunyikan password - salin username atau password - generator
password lokal - penguncian ulang sebelum mengakses modul sensitif

### 2. Tutorial & Link Manager

Menyimpan tautan tutorial atau referensi dari YouTube, TikTok, Facebook,
dan situs lain.

Setiap item dapat memiliki judul, URL, sumber, kategori, tag, deskripsi,
dan catatan pribadi.

Aplikasi menyimpan tautan dan metadata yang dimasukkan pengguna. Membuka
tautan ke situs tujuan mungkin memerlukan koneksi internet. Aplikasi
tidak menjanjikan penyimpanan video atau akses offline ke konten
platform.

### 3. Finance Tracker

Pencatatan keuangan manual: - pemasukan dan pengeluaran - kategori
transaksi - nominal dan tanggal - catatan transaksi - ringkasan
periode - grafik dan laporan - ekspor laporan atas permintaan pengguna

Aplikasi tidak terhubung ke rekening bank atau e-wallet. Angka saldo
merupakan hasil pencatatan manual, bukan saldo rekening aktual.

### 4. Private Notes

Tempat menyimpan catatan pribadi dengan judul, isi, kategori/tag,
pencarian, serta waktu pembuatan dan perubahan.

### 5. Document Vault

Menyimpan dokumen melalui pemilih file Android. Dokumen yang diimpor
direncanakan disalin ke penyimpanan privat aplikasi dan dienkripsi
sebelum disimpan. Preview bergantung pada format yang didukung.

### 6. Custom Categories

Pengguna dapat membuat dan mengelola kategori sesuai kebutuhan. Kategori
dapat dikaitkan dengan modul terkait dan memiliki nama serta ikon/warna
opsional.

## Konsep Penggunaan

Alur awal yang direncanakan:

1.  Pengguna memasang dan membuka aplikasi.
2.  Pada penggunaan pertama, pengguna membuat master password.
3.  Aplikasi membuat recovery key dan meminta pengguna menyimpannya
    secara aman.
4.  Pengguna masuk ke dashboard.
5.  Pengguna membuka modul yang dibutuhkan.
6.  Modul sensitif meminta autentikasi ulang sesuai pengaturan.
7.  Ketika aplikasi tidak aktif atau masuk background melewati batas
    waktu, vault dikunci kembali.

MVP menggunakan satu vault utama pada satu instalasi. Dukungan beberapa
profil/vault pada satu perangkat belum termasuk ruang lingkup awal.

## Keamanan dan Privasi

Keamanan merupakan persyaratan inti, bukan fitur tambahan.

Rancangan awal: - database lokal menggunakan Room dengan enkripsi
melalui SQLCipher atau integrasi setara yang kompatibel dan teruji -
kunci dilindungi menggunakan Android Keystore - enkripsi terautentikasi
untuk data/file yang dienkripsi terpisah - autentikasi biometrik melalui
Android BiometricPrompt sebagai mekanisme kenyamanan yang terikat pada
keamanan perangkat - master password dan recovery key tidak disimpan
dalam plaintext - auto-lock saat aplikasi tidak aktif - clipboard untuk
password dibersihkan setelah waktu singkat jika memungkinkan - backup
dan restore menggunakan file terenkripsi - tidak ada analytics atau
telemetri yang mengirim konten pribadi

### Pemulihan akses

Recovery key direncanakan sebagai mekanisme pemulihan jika master
password terlupa. Recovery key harus dibuat dengan entropi memadai,
ditampilkan saat setup, dan disimpan pengguna secara offline.

Jika master password dan recovery key sama-sama hilang, data terenkripsi
mungkin tidak dapat dipulihkan. Tidak boleh ada fitur reset yang
diam-diam melewati enkripsi.

### Catatan keamanan

-   Room sendiri bukan enkripsi database.
-   Android Keystore melindungi kunci, tetapi tidak otomatis membuat
    seluruh data aplikasi terenkripsi.
-   Biometrik bukan pengganti backup atau recovery key.
-   Perangkat yang telah di-root atau terkompromi tetap memiliki risiko.
-   Klaim keamanan hanya boleh dibuat setelah desain ditinjau dan
    pengujian dilakukan.

## Teknologi yang Direncanakan

  Area                Teknologi
  ------------------- --------------------------------------
  Platform            Android
  Bahasa              Kotlin
  UI                  Jetpack Compose
  Database            Room / SQLite
  Enkripsi database   SQLCipher atau alternatif teruji
  Pengelolaan kunci   Android Keystore
  Biometrik           AndroidX Biometric / BiometricPrompt
  Preferensi          DataStore
  Build               Gradle
  Arsitektur          UI, domain, dan data layer

Versi dependency dan kompatibilitas harus diverifikasi saat inisialisasi
proyek. Jangan menganggap semua versi Room dan SQLCipher otomatis
kompatibel.

## Arsitektur Konseptual

``` text
┌────────────────────────────────────┐
│          Android Application       │
│         Kotlin + Jetpack Compose   │
└─────────────────┬──────────────────┘
                  │
┌─────────────────▼──────────────────┐
│       Presentation / ViewModel     │
└─────────────────┬──────────────────┘
                  │
┌─────────────────▼──────────────────┐
│       Domain / Use Cases            │
└─────────────────┬──────────────────┘
                  │
┌─────────────────▼──────────────────┐
│       Repository / Data Layer       │
└──────────────┬───────────────┬─────┘
               │               │
┌──────────────▼─────┐  ┌──────▼─────────────┐
│ Encrypted Database │  │ Encrypted Files    │
│ Room + SQLCipher   │  │ App-private Storage│
└──────────────┬─────┘  └────────────────────┘
               │
┌──────────────▼──────────────────────┐
│ Android Keystore / Key Management  │
└────────────────────────────────────┘
```

Diagram ini bersifat konseptual. Detail alur derivasi, pembungkusan,
penyimpanan, dan pemulihan kunci harus ditetapkan di `SECURITY.md`
sebelum implementasi keamanan.

## Struktur Dokumentasi

Dokumentasi proyek direncanakan sebagai berikut:

  File                    Keterangan
  ----------------------- -----------------------------------------
  `README.md`             Ringkasan proyek dan panduan umum
  `AGENTS.md`             Aturan dan instruksi untuk coding agent
  `PROJECT_OVERVIEW.md`   Visi, tujuan, dan ruang lingkup
  `REQUIREMENTS.md`       Kebutuhan fungsional/nonfungsional
  `USE_CASE.md`           Aktor dan use case
  `FLOWCHART.md`          Alur proses aplikasi
  `DATABASE.md`           ERD, tabel, dan relasi
  `ARCHITECTURE.md`       Arsitektur teknis
  `SECURITY.md`           Model ancaman dan rancangan keamanan
  `UI_UX.md`              Navigasi, halaman, dan pedoman UI
  `ROADMAP.md`            Milestone pengembangan

## Roadmap

### Tahap 0 --- Analisis dan desain

-   [ ] Finalisasi kebutuhan
-   [ ] Use case diagram
-   [ ] Flowchart proses
-   [ ] ERD dan skema database
-   [ ] Arsitektur aplikasi
-   [ ] Model ancaman dan rancangan keamanan
-   [ ] Wireframe dan navigasi

### Tahap 1 --- Fondasi aplikasi

-   [ ] Inisialisasi proyek Android
-   [ ] Struktur arsitektur dan dependency
-   [ ] Setup vault dan master password
-   [ ] Recovery key
-   [ ] Database terenkripsi
-   [ ] Auto-lock dan autentikasi ulang
-   [ ] Pengujian keamanan fondasi

### Tahap 2 --- Password Vault

-   [ ] CRUD akun
-   [ ] Kategori
-   [ ] Pencarian
-   [ ] Password generator
-   [ ] Clipboard timeout
-   [ ] Pengujian

### Tahap 3 --- Tutorial & Link Manager

-   [ ] CRUD tautan
-   [ ] Kategori dan tag
-   [ ] Pencarian dan filter
-   [ ] Membuka tautan

### Tahap 4 --- Finance Tracker

-   [ ] CRUD transaksi
-   [ ] Kategori pemasukan/pengeluaran
-   [ ] Ringkasan dan grafik
-   [ ] Laporan dan ekspor

### Tahap 5 --- Private Notes dan Document Vault

-   [ ] CRUD catatan
-   [ ] Impor dokumen
-   [ ] Enkripsi file
-   [ ] Preview format yang didukung

### Tahap 6 --- Backup dan penyelesaian

-   [ ] Backup terenkripsi
-   [ ] Validasi dan restore
-   [ ] Pengujian lintas versi Android
-   [ ] Review keamanan
-   [ ] Build release dan dokumentasi pengguna

## Batasan

-   Aplikasi tidak menyinkronkan data otomatis ke cloud.
-   Aplikasi tidak menyediakan akun online atau berbagi vault.
-   Tautan ke media sosial memerlukan internet untuk membuka konten.
-   Finance Tracker tidak membaca transaksi bank/e-wallet.
-   Preview dokumen dibatasi format yang didukung.
-   Backup harus dikelola pengguna sendiri.
-   Kehilangan seluruh kredensial pemulihan dapat menyebabkan kehilangan
    akses permanen.

## Status Pengembangan

Saat ini proyek berada pada tahap perencanaan. Jangan menganggap roadmap
sebagai bukti bahwa fitur sudah tersedia.

Sebelum implementasi penuh, finalisasi: 1. use case dan alur aplikasi 2.
ERD dan skema data 3. rancangan keamanan serta pemulihan 4. wireframe
dan navigasi 5. kompatibilitas library database terenkripsi

Setiap milestone harus memiliki kriteria penerimaan dan pengujian
sebelum dinyatakan selesai.
