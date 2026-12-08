# FLOWCHART.md --- Personal Vault

Dokumen ini mendefinisikan alur proses Personal Vault berdasarkan use
case pada `USE_CASE.md`. Flowchart ditulis menggunakan Mermaid agar
dapat dirender oleh GitHub, editor Markdown, dan alat dokumentasi yang
mendukung Mermaid.

> Status: rancangan awal. Diagram menjelaskan perilaku yang diharapkan,
> bukan bukti bahwa fitur sudah diimplementasikan.

## 1. Tujuan dan Konvensi

Flowchart digunakan untuk: - menyamakan pemahaman pemilik proyek dan
coding agent - menunjukkan urutan proses normal dan keputusan -
mengidentifikasi alur alternatif dan kegagalan - menjadi acuan
implementasi serta pengujian

Konvensi: - Terminator: mulai/selesai - Process: aktivitas sistem atau
pengguna - Decision: percabangan kondisi - Input/Output: data yang
dimasukkan atau ditampilkan - Panah: arah proses

## 2. Peta Alur Utama Aplikasi

Diagram berikut menunjukkan perjalanan umum pengguna dari membuka
aplikasi sampai menggunakan modul.

``` mermaid
flowchart TD
    A([Mulai: Buka Personal Vault]) --> B{Vault sudah disiapkan?}
    B -- Belum --> C[Setup Vault]
    C --> D[Buat Master Password]
    D --> E[Buat dan simpan Recovery Key]
    E --> F[Inisialisasi penyimpanan terenkripsi]
    F --> G{Inisialisasi berhasil?}
    G -- Tidak --> H[Tampilkan kegagalan dengan aman]
    H --> C
    G -- Ya --> I[Dashboard]
    B -- Sudah --> J{Vault sedang terbuka dan sesi masih valid?}
    J -- Ya --> I
    J -- Tidak --> K[Layar autentikasi]
    K --> L{Autentikasi berhasil?}
    L -- Tidak --> M[Tampilkan pesan umum / rate limit]
    M --> K
    L -- Ya --> I
    I --> N{Pilih modul}
    N --> O[Password Vault]
    N --> P[Tutorial & Links]
    N --> Q[Finance Tracker]
    N --> R[Private Notes]
    N --> S[Document Vault]
    N --> T[Settings / Backup]
    O --> U[Gunakan fitur modul]
    P --> U
    Q --> U
    R --> U
    S --> U
    T --> U
    U --> V{Kunci vault / auto-lock?}
    V -- Tidak --> N
    V -- Ya --> W[Kunci sesi dan bersihkan tampilan sensitif]
    W --> X([Selesai / Menunggu autentikasi berikutnya])
```

## 3. Flowchart Setup Vault

**Tujuan:** membuat vault lokal pertama kali, master password, recovery
key, dan penyimpanan terenkripsi.

``` mermaid
flowchart TD
    A([Mulai setup]) --> B[Tampilkan penjelasan local storage dan risiko kehilangan akses]
    B --> C[Pengguna memasukkan Master Password]
    C --> D{Memenuhi kebijakan password?}
    D -- Tidak --> E[Tampilkan alasan dan panduan]
    E --> C
    D -- Ya --> F[Konfirmasi Master Password]
    F --> G{Cocok?}
    G -- Tidak --> H[Tampilkan pesan tidak cocok]
    H --> C
    G -- Ya --> I[Derive key menggunakan KDF dan salt unik]
    I --> J[Buat Recovery Key acak]
    J --> K[Tampilkan Recovery Key satu kali]
    K --> L[Pengguna menyimpan Recovery Key secara offline]
    L --> M[Verifikasi Recovery Key]
    M --> N{Verifikasi benar?}
    N -- Tidak --> O[Minta pengguna memeriksa salinan]
    O --> K
    N -- Ya --> P[Siapkan key hierarchy dan proteksi kunci]
    P --> Q[Inisialisasi database terenkripsi]
    Q --> R{Database berhasil dibuat dan diverifikasi?}
    R -- Tidak --> S[Batalkan setup dan bersihkan state sementara]
    S --> C
    R -- Ya --> T[Simpan metadata vault non-rahasia yang diperlukan]
    T --> U[Masuk ke Dashboard]
    U --> V([Setup selesai])
```

Catatan implementasi: - KDF, parameter, key hierarchy, dan mekanisme
pembungkus kunci wajib ditentukan di `SECURITY.md`. - Jangan menyimpan
master password atau recovery key dalam plaintext. - Setup harus
transaksional: vault tidak boleh dianggap siap jika pembuatan database
atau kunci gagal. - Recovery key sebaiknya diverifikasi sebelum setup
selesai.

## 4. Flowchart Membuka Vault

**Tujuan:** membuka sesi vault menggunakan master password atau opsi
biometrik yang telah dikonfigurasi.

``` mermaid
flowchart TD
    A([Pengguna membuka aplikasi]) --> B[Periksa status vault]
    B --> C{Vault sudah disiapkan?}
    C -- Tidak --> D[Mulai Setup Vault]
    C -- Ya --> E[Tampilkan layar Unlock]
    E --> F{Pilih metode autentikasi}
    F -- Master Password --> G[Masukkan Master Password]
    F -- Biometrik --> H[Android BiometricPrompt]
    G --> I[Verifikasi kredensial dan buka kunci data]
    H --> J{Biometrik berhasil?}
    J -- Tidak --> K[Tawarkan coba lagi atau Master Password]
    K --> E
    J -- Ya --> L[Gunakan akses kunci yang dilindungi biometrik]
    L --> M{Kunci dapat digunakan?}
    M -- Tidak --> N[Fallback ke Master Password]
    N --> E
    M -- Ya --> O[Buka sesi vault]
    I --> P{Kredensial benar dan database valid?}
    P -- Tidak --> Q[Catat kegagalan tanpa menyimpan password]
    Q --> R{Batas percobaan tercapai?}
    R -- Ya --> S[Terapkan penundaan]
    S --> E
    R -- Tidak --> E
    P -- Ya --> O
    O --> T[Tampilkan Dashboard]
    T --> U([Vault terbuka])
```

Catatan: - Jangan membedakan pesan kegagalan secara berlebihan sehingga
dapat membantu penyerang menebak informasi rahasia. - Biometrik adalah
mekanisme kenyamanan yang terikat pada kebijakan Android Keystore, bukan
pengganti master password atau recovery. - Perilaku saat biometrik
berubah/direset harus mengikuti desain kunci.

## 5. Flowchart Mengunci Vault dan Auto-Lock

``` mermaid
flowchart TD
    A([Vault sedang terbuka]) --> B{Pemicu penguncian?}
    B -- Tombol Lock --> C[Mulai proses lock]
    B -- Aplikasi masuk background --> D[Mulai hitung batas waktu]
    B -- Timeout tercapai --> C
    D --> E{Kembali ke foreground sebelum timeout?}
    E -- Ya --> F[Batalkan auto-lock sesuai kebijakan]
    F --> A
    E -- Tidak --> C
    C --> G[Hentikan akses data sensitif pada sesi]
    G --> H[Bersihkan state tampilan sensitif]
    H --> I[Hapus data sensitif dari clipboard jika masih sesuai dan diizinkan]
    I --> J[Invalidasi/tutup akses kunci sesi]
    J --> K[Tampilkan layar terkunci]
    K --> L([Menunggu autentikasi])
```

Catatan: - Aplikasi tidak dapat menjamin penghapusan sempurna semua
salinan data dari memori managed runtime. - Kebijakan lock harus diuji
ketika layar mati, aplikasi berpindah, proses dihentikan sistem, dan
perangkat direstart. - Lindungi preview recent-apps dari informasi
sensitif.

## 6. Flowchart Membuka Modul Terkunci

Baseline MVP: modul sensitif menggunakan autentikasi ulang vault, bukan
PIN independen per modul.

``` mermaid
flowchart TD
    A([Pengguna memilih modul]) --> B{Vault terbuka?}
    B -- Tidak --> C[Masuk ke layar Unlock]
    C --> D{Autentikasi berhasil?}
    D -- Tidak --> E[Tetap terkunci]
    E --> C
    D -- Ya --> F[Periksa kebijakan modul]
    B -- Ya --> F
    F --> G{Autentikasi ulang diwajibkan?}
    G -- Ya --> H[Minta autentikasi ulang]
    H --> I{Berhasil?}
    I -- Tidak --> J[Kembali ke halaman sebelumnya]
    I -- Ya --> K[Buka modul]
    G -- Tidak --> K
    K --> L([Tampilkan isi modul])
```

## 7. Flowchart Password Vault

### 7.1 Menambah Password

``` mermaid
flowchart TD
    A([Buka Password Vault]) --> B[Tampilkan daftar akun]
    B --> C[Pengguna memilih Tambah]
    C --> D[Tampilkan formulir akun]
    D --> E[Isi nama layanan, kategori, username, password, URL, catatan]
    E --> F[Validasi input]
    F --> G{Input valid?}
    G -- Tidak --> H[Tandai field yang perlu diperbaiki]
    H --> E
    G -- Ya --> I[Enkripsi dan simpan melalui Repository]
    I --> J{Penyimpanan berhasil?}
    J -- Tidak --> K[Tampilkan kegagalan; pertahankan data lama]
    K --> D
    J -- Ya --> L[Perbarui daftar akun]
    L --> M([Selesai])
```

### 7.2 Melihat dan Menyalin Password

``` mermaid
flowchart TD
    A([Pilih entri password]) --> B[Tampilkan detail; password tersembunyi]
    B --> C{Aksi pengguna}
    C -- Tampilkan --> D{Autentikasi ulang diperlukan?}
    D -- Ya --> E[Minta autentikasi]
    E --> F{Berhasil?}
    F -- Tidak --> B
    F -- Ya --> G[Tampilkan password sementara]
    D -- Tidak --> G
    C -- Salin --> H{Autentikasi ulang diperlukan?}
    H -- Ya --> I[Minta autentikasi]
    I --> J{Berhasil?}
    J -- Tidak --> B
    J -- Ya --> K[Salin ke clipboard]
    H -- Tidak --> K
    K --> L[Jadwalkan pembersihan clipboard]
    L --> M[Kembali ke detail]
    G --> N[Pengguna menyembunyikan atau timeout]
    N --> B
    C -- Edit --> O[Alur Edit]
    C -- Hapus --> P[Konfirmasi penghapusan]
    P --> Q{Dikonfirmasi?}
    Q -- Ya --> R[Hapus entri]
    Q -- Tidak --> B
    R --> S([Kembali ke daftar])
```

### 7.3 Edit dan Hapus Entri

``` mermaid
flowchart TD
    A([Pilih entri]) --> B{Pilih tindakan}
    B -- Edit --> C[Muat data ke formulir]
    C --> D[Pengguna mengubah field]
    D --> E[Validasi]
    E --> F{Valid?}
    F -- Tidak --> D
    F -- Ya --> G[Simpan perubahan terenkripsi]
    G --> H{Berhasil?}
    H -- Tidak --> I[Tampilkan error; data lama dipertahankan]
    H -- Ya --> J[Perbarui daftar]
    B -- Hapus --> K[Tampilkan konfirmasi]
    K --> L{Pengguna mengonfirmasi?}
    L -- Tidak --> M[Batal]
    L -- Ya --> N[Hapus record dan referensi terkait sesuai aturan]
    N --> O[Perbarui daftar]
    J --> P([Selesai])
    I --> P
    M --> P
    O --> P
```

## 8. Flowchart Tutorial & Link Manager

``` mermaid
flowchart TD
    A([Buka Tutorial & Links]) --> B[Tampilkan daftar link]
    B --> C{Pilih aksi}
    C -- Tambah --> D[Isi judul, URL, sumber, kategori, tag, catatan]
    D --> E[Validasi URL dan skema]
    E --> F{Valid?}
    F -- Tidak --> G[Tampilkan kesalahan URL]
    G --> D
    F -- Ya --> H[Simpan lokal]
    H --> B
    C -- Edit --> I[Ubah metadata]
    I --> J[Validasi dan simpan]
    J --> B
    C -- Hapus --> K[Konfirmasi hapus]
    K --> L{Konfirmasi?}
    L -- Ya --> M[Hapus item]
    L -- Tidak --> B
    M --> B
    C -- Cari/Filter --> N[Masukkan kata kunci atau filter]
    N --> O[Tampilkan hasil lokal]
    O --> B
    C -- Buka Link --> P[Validasi URL]
    P --> Q{Skema diizinkan?}
    Q -- Tidak --> R[Tolak pembukaan]
    Q -- Ya --> S[Kirim Android Intent]
    S --> T[Browser/aplikasi tujuan menangani URL]
    R --> B
    T --> B
```

Catatan: menyimpan link dapat dilakukan offline. Memuat halaman atau
konten YouTube/TikTok/Facebook umumnya membutuhkan internet dan aplikasi
tujuan.

## 9. Flowchart Finance Tracker

### 9.1 Menambah Transaksi

``` mermaid
flowchart TD
    A([Buka Finance Tracker]) --> B[Tampilkan ringkasan dan daftar transaksi]
    B --> C[Pilih Tambah Transaksi]
    C --> D[Pilih Pemasukan atau Pengeluaran]
    D --> E[Isi nominal, mata uang, kategori, tanggal, catatan]
    E --> F[Validasi input]
    F --> G{Valid?}
    G -- Tidak --> H[Tampilkan field yang salah]
    H --> E
    G -- Ya --> I[Simpan transaksi secara lokal]
    I --> J{Berhasil?}
    J -- Tidak --> K[Tampilkan kegagalan]
    K --> E
    J -- Ya --> L[Hitung ulang ringkasan]
    L --> M[Perbarui daftar dan grafik]
    M --> N([Selesai])
```

### 9.2 Laporan dan Filter

``` mermaid
flowchart TD
    A([Buka laporan]) --> B[Pilih rentang tanggal]
    B --> C[Opsional: pilih kategori dan tipe transaksi]
    C --> D[Ambil data lokal sesuai filter]
    D --> E[Hitung pemasukan dan pengeluaran]
    E --> F[Hitung saldo bersih sesuai periode/aturan]
    F --> G[Tampilkan tabel dan grafik]
    G --> H{Ekspor laporan?}
    H -- Tidak --> I([Selesai])
    H -- Ya --> J[Pilih format ekspor]
    J --> K[Generate file]
    K --> L[Pengguna memilih lokasi simpan]
    L --> I
```

Catatan: - Gunakan integer untuk nilai uang dalam satuan terkecil yang
sesuai mata uang. - Jangan menjumlahkan nilai dari mata uang berbeda
tanpa konversi yang jelas. - Definisikan apakah "saldo" berarti saldo
kumulatif seluruh catatan atau ringkasan periode.

## 10. Flowchart Private Notes

``` mermaid
flowchart TD
    A([Buka Private Notes]) --> B[Tampilkan daftar catatan]
    B --> C{Pilih aksi}
    C -- Tambah --> D[Isi judul, isi, kategori/tag]
    D --> E[Validasi]
    E --> F{Valid?}
    F -- Tidak --> D
    F -- Ya --> G[Enkripsi dan simpan]
    G --> B
    C -- Buka --> H[Autentikasi ulang jika diwajibkan]
    H --> I{Berhasil?}
    I -- Tidak --> B
    I -- Ya --> J[Tampilkan catatan]
    J --> K{Aksi lanjutan}
    K -- Edit --> L[Ubah dan simpan]
    K -- Hapus --> M[Konfirmasi dan hapus]
    K -- Kembali --> B
    L --> B
    M --> B
    C -- Cari --> N[Cari secara lokal]
    N --> B
```

## 11. Flowchart Document Vault

### 11.1 Impor Dokumen

``` mermaid
flowchart TD
    A([Buka Document Vault]) --> B[Pilih Impor Dokumen]
    B --> C[Android Storage Access Framework]
    C --> D{Pengguna memilih file?}
    D -- Tidak --> E([Batal tanpa perubahan])
    D -- Ya --> F[Baca URI dan metadata file]
    F --> G[Validasi ukuran dan tipe]
    G --> H{Memenuhi kebijakan?}
    H -- Tidak --> I[Tampilkan alasan penolakan]
    I --> A
    H -- Ya --> J[Salin ke area sementara privat]
    J --> K[Enkripsi file dengan nonce unik]
    K --> L{Enkripsi dan penulisan berhasil?}
    L -- Tidak --> M[Hapus file sementara dan batalkan metadata]
    M --> A
    L -- Ya --> N[Verifikasi file terenkripsi]
    N --> O[Simpan metadata dokumen]
    O --> P[Hapus file sementara]
    P --> Q[Tampilkan dokumen pada daftar]
    Q --> R([Selesai])
```

### 11.2 Membuka Dokumen

``` mermaid
flowchart TD
    A([Pilih dokumen]) --> B[Periksa status vault dan akses]
    B --> C{Autentikasi diperlukan?}
    C -- Ya --> D[Minta autentikasi]
    D --> E{Berhasil?}
    E -- Tidak --> A
    E -- Ya --> F[Siapkan file sementara terlindungi]
    C -- Tidak --> F
    F --> G[Verifikasi integritas dan dekripsi]
    G --> H{File valid?}
    H -- Tidak --> I[Tampilkan kesalahan; jangan buka file]
    H -- Ya --> J{Format preview didukung?}
    J -- Ya --> K[Tampilkan preview lokal]
    J -- Tidak --> L[Tampilkan opsi yang aman atau informasi format tidak didukung]
    K --> M[Tutup preview]
    L --> M
    M --> N[Hapus file sementara sesuai kemampuan platform]
    N --> O([Kembali ke daftar])
    I --> O
```

## 12. Flowchart Custom Categories

``` mermaid
flowchart TD
    A([Buka pengelolaan kategori]) --> B[Tampilkan kategori per modul]
    B --> C{Pilih aksi}
    C -- Tambah --> D[Masukkan nama dan opsi tampilan]
    D --> E[Validasi nama dan modul]
    E --> F{Valid?}
    F -- Tidak --> D
    F -- Ya --> G[Simpan kategori]
    C -- Edit --> H[Ubah nama atau tampilan]
    H --> E
    C -- Hapus --> I[Periksa item yang memakai kategori]
    I --> J{Masih digunakan?}
    J -- Ya --> K[Pilih kategori pengganti atau batalkan]
    K --> L{Pilihan valid?}
    L -- Tidak --> B
    L -- Ya --> M[Pindahkan relasi item]
    J -- Tidak --> N[Konfirmasi hapus]
    M --> N
    N --> O{Dikonfirmasi?}
    O -- Ya --> P[Hapus kategori]
    O -- Tidak --> B
    G --> B
    P --> B
```

## 13. Flowchart Backup Terenkripsi

``` mermaid
flowchart TD
    A([Pengguna memilih Backup]) --> B[Jelaskan isi dan risiko file backup]
    B --> C[Autentikasi ulang jika diperlukan]
    C --> D{Berhasil?}
    D -- Tidak --> E([Batalkan])
    D -- Ya --> F[Masukkan/konfirmasi password backup]
    F --> G[Validasi kebijakan password backup]
    G --> H{Valid?}
    H -- Tidak --> F
    H -- Ya --> I[Buat snapshot konsisten]
    I --> J[Bangun format backup berversi]
    J --> K[Enkripsi dengan KDF dan AEAD]
    K --> L{Enkripsi berhasil?}
    L -- Tidak --> M[Hapus artefak sementara]
    M --> E
    L -- Ya --> N[Verifikasi integritas hasil]
    N --> O[Android SAF: pilih lokasi simpan]
    O --> P{Lokasi dipilih?}
    P -- Tidak --> Q[Hapus file sementara]
    Q --> E
    P -- Ya --> R[Tulis file backup]
    R --> S{Penulisan dan verifikasi berhasil?}
    S -- Tidak --> T[Hapus/abaikan file parsial bila memungkinkan]
    T --> E
    S -- Ya --> U[Tampilkan lokasi dan status backup berhasil]
    U --> V([Selesai])
```

## 14. Flowchart Restore Backup

``` mermaid
flowchart TD
    A([Pengguna memilih Restore]) --> B[Autentikasi ulang jika diperlukan]
    B --> C{Berhasil?}
    C -- Tidak --> D([Batalkan])
    C -- Ya --> E[Android SAF: pilih file backup]
    E --> F{File dipilih?}
    F -- Tidak --> D
    F -- Ya --> G[Periksa header, format, dan versi]
    G --> H{Format didukung?}
    H -- Tidak --> I[Tolak restore]
    I --> D
    H -- Ya --> J[Masukkan password backup]
    J --> K[Derive key dan verifikasi autentikasi]
    K --> L{Password dan integritas benar?}
    L -- Tidak --> M[Tampilkan kegagalan umum]
    M --> J
    L -- Ya --> N[Decrypt ke area staging privat]
    N --> O[Validasi struktur dan isi data]
    O --> P{Data valid?}
    P -- Tidak --> Q[Hapus staging dan batalkan]
    Q --> D
    P -- Ya --> R[Tampilkan ringkasan dan dampak restore]
    R --> S{Pengguna mengonfirmasi?}
    S -- Tidak --> Q
    S -- Ya --> T[Restore secara atomik / strategi rollback]
    T --> U{Restore dan verifikasi berhasil?}
    U -- Tidak --> V[Rollback; pertahankan vault lama]
    V --> D
    U -- Ya --> W[Hapus staging dan invalidasi sesi lama]
    W --> X[Minta autentikasi ulang]
    X --> Y[Tampilkan vault hasil restore]
    Y --> Z([Selesai])
```

Catatan penting: - Backup dari perangkat lain mungkin tidak dapat
menggunakan kunci Android Keystore perangkat asal. - Desain backup harus
menggunakan mekanisme kunci yang memungkinkan pemulihan lintas perangkat
dengan password/recovery yang tepat. - Jangan mengganti vault aktif
sebelum file backup lolos validasi dan data staging siap. - Restore yang
gagal harus mempertahankan vault aktif.

## 15. Flowchart Ubah Master Password

``` mermaid
flowchart TD
    A([Pengguna memilih Ubah Master Password]) --> B[Autentikasi dengan kredensial saat ini]
    B --> C{Berhasil?}
    C -- Tidak --> D[Tolak perubahan]
    D --> Z([Selesai])
    C -- Ya --> E[Masukkan master password baru]
    E --> F[Validasi dan konfirmasi password baru]
    F --> G{Valid dan cocok?}
    G -- Tidak --> E
    G -- Ya --> H[Derive material kunci baru]
    H --> I[Re-wrap kunci data sesuai key hierarchy]
    I --> J{Proses berhasil?}
    J -- Tidak --> K[Batalkan transaksi dan pertahankan kredensial lama]
    K --> Z
    J -- Ya --> L[Commit perubahan secara atomik]
    L --> M[Verifikasi pembukaan dengan kredensial baru]
    M --> N{Verifikasi berhasil?}
    N -- Tidak --> O[Rollback atau jalankan prosedur pemulihan aman]
    N -- Ya --> P[Perbarui metadata keamanan]
    P --> Q[Invalidasi sesi dan minta login ulang]
    Q --> Z
```

Catatan: mengganti master password bukan sekadar mengganti teks password
di database. Implementasi harus mengikuti key hierarchy yang
didefinisikan di `SECURITY.md`.

## 16. Flowchart Pemulihan dengan Recovery Key

``` mermaid
flowchart TD
    A([Pengguna memilih Pemulihan Akses]) --> B[Jelaskan konsekuensi dan kebutuhan recovery key]
    B --> C[Masukkan Recovery Key]
    C --> D[Verifikasi recovery key]
    D --> E{Recovery key valid?}
    E -- Tidak --> F[Tolak pemulihan dan terapkan rate limit]
    F --> C
    E -- Ya --> G[Pulihkan akses ke kunci data sesuai desain]
    G --> H{Kunci data dapat dipulihkan?}
    H -- Tidak --> I[Tampilkan kegagalan pemulihan]
    I --> Z([Selesai])
    H -- Ya --> J[Wajib buat master password baru]
    J --> K[Derive key baru dan re-wrap kunci data]
    K --> L[Verifikasi vault dapat dibuka]
    L --> M{Berhasil?}
    M -- Tidak --> N[Batalkan perubahan dan pertahankan keadaan sebelumnya]
    N --> Z
    M -- Ya --> O[Perbarui metadata pemulihan dan minta simpan recovery baru bila rotasi dilakukan]
    O --> P[Invalidasi sesi dan buka ulang dengan kredensial baru]
    P --> Z
```

Catatan: mekanisme recovery harus ditentukan secara kriptografis sebelum
implementasi. Jangan mengklaim recovery key dapat memulihkan data lintas
perangkat sampai desain dan pengujiannya membuktikan hal tersebut.

## 17. Flowchart Pencarian dan Filter

``` mermaid
flowchart TD
    A([Pengguna membuka pencarian modul]) --> B[Masukkan kata kunci]
    B --> C[Pilih filter opsional]
    C --> D[Pastikan akses modul telah diotorisasi]
    D --> E{Akses diizinkan?}
    E -- Tidak --> F[Minta autentikasi]
    F --> G{Berhasil?}
    G -- Tidak --> H([Kembali])
    G -- Ya --> I[Jalankan query lokal]
    E -- Ya --> I
    I --> J{Ada hasil?}
    J -- Tidak --> K[Tampilkan tidak ada hasil]
    J -- Ya --> L[Tampilkan hasil yang diizinkan]
    K --> M{Ubah kata kunci/filter?}
    L --> M
    M -- Ya --> B
    M -- Tidak --> N([Selesai])
```

## 18. Matriks Alur dan Pengujian

  -----------------------------------------------------------------------
  ID                Alur              Kondisi normal    Kondisi gagal
                                                        yang wajib diuji
  ----------------- ----------------- ----------------- -----------------
  FL-01             Peta utama        Setup/unlock ke   Setup gagal,
                                      dashboard         autentikasi salah

  FL-02             Setup vault       Vault berhasil    Password tidak
                                      dibuat            valid, recovery
                                                        gagal, DB gagal

  FL-03             Unlock            Kredensial benar  Salah password,
                                                        rate limit, DB
                                                        rusak

  FL-04             Lock/auto-lock    Sesi dikunci      Background,
                                                        process death,
                                                        kembali sebelum
                                                        timeout

  FL-05             Modul terkunci    Autentikasi ulang Batal, gagal
                                      sukses            autentikasi

  FL-06             Password Vault    CRUD sukses       Validasi gagal,
                                                        simpan gagal,
                                                        clipboard

  FL-07             Tutorial & Links  Simpan dan buka   URL tidak valid,
                                      URL               offline, app
                                                        tujuan tidak
                                                        tersedia

  FL-08             Finance           Transaksi         Nominal invalid,
                                      tersimpan         mata uang berbeda

  FL-09             Notes             Catatan tersimpan Gagal simpan,
                                                        lock saat edit

  FL-10             Documents         Impor dan preview File rusak,
                                                        besar, format
                                                        tidak didukung,
                                                        ruang habis

  FL-11             Categories        CRUD kategori     Kategori masih
                                                        dipakai

  FL-12             Backup            File terenkripsi  Batal, ruang
                                      berhasil          habis, file
                                                        parsial

  FL-13             Restore           Data pulih        Password salah,
                                                        file rusak, versi
                                                        tidak didukung,
                                                        rollback

  FL-14             Ubah master       Kredensial baru   Proses terputus,
                                      aktif             re-wrap gagal

  FL-15             Recovery          Akses pulih       Recovery salah,
                                                        key tidak dapat
                                                        dipulihkan

  FL-16             Search/filter     Hasil lokal       Tidak ada hasil,
                                      muncul            modul terkunci
  -----------------------------------------------------------------------

## 19. Ketentuan Implementasi untuk Coding Agent

-   Gunakan diagram ini sebagai acuan alur, tetapi baca juga spesifikasi
    detail pada `USE_CASE.md`.
-   Jangan mengimplementasikan flowchart keamanan dengan placeholder
    yang berpura-pura aman.
-   Jangan menyimpan data sensitif dalam plaintext saat menunggu
    implementasi enkripsi.
-   Semua operasi enkripsi, database, dan file berjalan di luar main
    thread.
-   Setiap decision node harus memiliki penanganan untuk semua cabang.
-   Operasi backup/restore harus tahan terhadap pembatalan, kegagalan
    I/O, dan process death.
-   Perbarui flowchart jika perilaku produk berubah.
-   Buat pengujian berdasarkan matriks pada bagian 18.

## 20. Hal yang Harus Diputuskan Sebelum Implementasi

1.  Durasi auto-lock default dan pilihan durasi yang disediakan.
2.  Apakah autentikasi ulang berlaku untuk seluruh Password Vault atau
    hanya tindakan tampil/salin password.
3.  Apakah modul lain juga memerlukan autentikasi ulang.
4.  Format dan batas ukuran file Document Vault.
5.  Definisi saldo dan periode pada Finance Tracker.
6.  Detail pemulihan lintas perangkat.
7.  Detail format backup dan strategi migrasi.
8.  Apakah biometrik masuk MVP atau milestone sesudahnya.

Keputusan kriptografi dan pemulihan wajib ditetapkan di `SECURITY.md`;
aturan navigasi dan timeout dapat ditetapkan di
`UI_UX.md`/`REQUIREMENTS.md`.
