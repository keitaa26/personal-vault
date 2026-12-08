# USE_CASE.md --- Personal Vault

Dokumen ini mendefinisikan aktor, batas sistem, use case, alur utama,
alur alternatif, dan kriteria penerimaan Personal Vault. Dokumen ini
menjadi acuan untuk flowchart, desain UI/UX, database, implementasi, dan
pengujian.

> Status: rancangan awal untuk MVP. Jika keputusan produk berubah,
> perbarui dokumen ini sebelum implementasi use case terkait.

## 1. Tujuan

Menjelaskan bagaimana pengguna berinteraksi dengan Personal Vault,
aplikasi Android offline-first untuk mengelola informasi pribadi secara
lokal dan terenkripsi.

## 2. Ruang Lingkup Sistem

Personal Vault mencakup: - Setup dan pembukaan vault. - Autentikasi
master password dan opsi biometrik. - Penguncian otomatis dan
autentikasi ulang. - Password Vault. - Tutorial & Link Manager. -
Finance Tracker. - Private Notes. - Document Vault. - Custom
Categories. - Backup dan restore terenkripsi. - Pengaturan keamanan dan
preferensi aplikasi.

Di luar ruang lingkup MVP: - Registrasi dan login server. - Sinkronisasi
cloud otomatis. - Berbagi vault antar pengguna. - Integrasi langsung
dengan bank atau e-wallet. - Pengunduhan video otomatis dari media
sosial. - Multi-profile vault pada satu instalasi.

## 3. Aktor

### 3.1 Pengguna (Primary Actor)

Pemilik perangkat yang menggunakan Personal Vault untuk menyimpan dan
mengelola informasi pribadi.

Hak dan kemampuan: - Membuat vault saat pertama kali menggunakan
aplikasi. - Membuka dan mengunci vault. - Mengatur autentikasi dan
keamanan. - Mengelola data pada modul yang tersedia. - Mengelola
kategori. - Membuat dan memulihkan backup. - Mengubah preferensi
aplikasi.

### 3.2 Android OS (Supporting Actor)

Sistem operasi Android yang menyediakan layanan perangkat: -
BiometricPrompt untuk autentikasi biometrik. - Android Keystore untuk
perlindungan kunci. - Storage Access Framework untuk memilih file backup
atau dokumen. - Intent untuk membuka URL menggunakan browser/aplikasi
yang tersedia. - Siklus hidup aplikasi untuk mendeteksi
background/foreground.

Android OS bukan pengguna aplikasi dan tidak memiliki akses langsung
untuk membaca isi vault.

## 4. Batas Sistem

Semua use case pada dokumen ini berada di dalam batas **Personal Vault
Android App**. Pengguna adalah aktor utama. Android OS menjadi aktor
pendukung untuk fungsi platform.

## 5. Diagram Use Case

Diagram konseptual berikut memperlihatkan cakupan interaksi utama.

``` mermaid
flowchart LR
    U[Pengguna]
    OS[Android OS]

    subgraph PV[Personal Vault]
      UC1((Setup Vault))
      UC2((Buka Vault))
      UC3((Kunci Vault))
      UC4((Kelola Password))
      UC5((Kelola Tutorial dan Link))
      UC6((Kelola Transaksi))
      UC7((Kelola Catatan))
      UC8((Kelola Dokumen))
      UC9((Kelola Kategori))
      UC10((Kelola Pengaturan Keamanan))
      UC11((Backup Terenkripsi))
      UC12((Restore Backup))
      UC13((Cari dan Filter Data))
      UC14((Buka Tautan))
      UC15((Autentikasi Biometrik))
      UC16((Pilih File))
    end

    U --- UC1
    U --- UC2
    U --- UC3
    U --- UC4
    U --- UC5
    U --- UC6
    U --- UC7
    U --- UC8
    U --- UC9
    U --- UC10
    U --- UC11
    U --- UC12
    U --- UC13
    U --- UC14

    OS --- UC15
    OS --- UC16

    UC2 -. opsi autentikasi .-> UC15
    UC8 -. impor dokumen .-> UC16
    UC11 -. simpan file backup .-> UC16
    UC12 -. pilih file backup .-> UC16
```

Diagram ini merupakan ringkasan hubungan aktor dan use case. Rincian
perilaku normatif berada pada spesifikasi di bawah.

## 6. Daftar Use Case

  ID      Use Case                        Prioritas   Rilis
  ------- ------------------------------- ----------- -------------------
  UC-01   Setup Vault                     Wajib       MVP
  UC-02   Membuka Vault                   Wajib       MVP
  UC-03   Mengunci Vault                  Wajib       MVP
  UC-04   Mengelola Password              Wajib       MVP
  UC-05   Mengelola Tutorial & Link       Tinggi      Setelah MVP
  UC-06   Mengelola Transaksi Keuangan    Tinggi      Setelah MVP
  UC-07   Mengelola Catatan Pribadi       Tinggi      Setelah MVP
  UC-08   Mengelola Dokumen               Menengah    Setelah MVP
  UC-09   Mengelola Kategori              Tinggi      MVP bertahap
  UC-10   Mengelola Pengaturan Keamanan   Wajib       MVP
  UC-11   Membuat Backup Terenkripsi      Wajib       MVP
  UC-12   Memulihkan Backup               Wajib       MVP
  UC-13   Mencari dan Memfilter Data      Tinggi      Per modul
  UC-14   Membuka Tautan Tutorial         Tinggi      Setelah MVP
  UC-15   Menggunakan Biometrik           Opsional    MVP jika didukung
  UC-16   Memilih File melalui Android    Pendukung   Saat diperlukan

## 7. Spesifikasi Use Case

### UC-01 --- Setup Vault

**Aktor:** Pengguna\
**Tujuan:** Membuat vault lokal untuk pertama kali.\
**Prasyarat:** Aplikasi terpasang dan belum memiliki vault.\
**Pemicu:** Pengguna membuka aplikasi untuk pertama kali.

**Alur utama:** 1. Sistem mendeteksi belum ada vault yang
diinisialisasi. 2. Sistem menampilkan penjelasan singkat tentang
penyimpanan lokal dan risiko kehilangan akses. 3. Pengguna membuat
master password. 4. Sistem memvalidasi kekuatan dan kecocokan master
password. 5. Sistem membuat salt dan material kunci menggunakan
mekanisme derivasi kunci yang ditentukan di `SECURITY.md`. 6. Sistem
membuat recovery key acak dengan entropi yang memadai. 7. Sistem
menampilkan recovery key dan instruksi penyimpanan offline. 8. Pengguna
mengonfirmasi bahwa recovery key telah disimpan; sistem dapat meminta
verifikasi dengan memasukkan sebagian/seluruh recovery key. 9. Sistem
menginisialisasi database terenkripsi dan konfigurasi vault. 10. Sistem
menampilkan dashboard.

**Alur alternatif dan pengecualian:** - A1: Master password tidak
memenuhi kebijakan → sistem menampilkan alasan dan meminta input
ulang. - A2: Konfirmasi master password tidak cocok → sistem meminta
pengulangan. - A3: Pengguna belum menyimpan recovery key → setup belum
dapat diselesaikan. - A4: Inisialisasi database gagal → sistem tidak
menandai vault sebagai siap dan menampilkan pesan aman tanpa membocorkan
detail sensitif. - A5: Pengguna keluar sebelum setup selesai → tidak
boleh ada vault setengah jadi yang dianggap valid; proses harus dapat
diulang dengan aman.

**Pasca kondisi:** Vault telah dibuat dan dapat dibuka menggunakan
kredensial yang benar.

**Kriteria penerimaan:** - Master password tidak disimpan dalam
plaintext. - Recovery key tidak disimpan atau dikirim dalam plaintext. -
Database tidak dapat dibaca sebagai data biasa ketika aplikasi
terkunci. - Setup tidak selesai jika proses pembuatan kunci atau
database gagal.

### UC-02 --- Membuka Vault

**Aktor:** Pengguna; Android OS (untuk biometrik).\
**Tujuan:** Membuka akses ke data vault.\
**Prasyarat:** Vault telah diinisialisasi dan sedang terkunci.\
**Pemicu:** Pengguna membuka aplikasi atau memilih membuka vault.

**Alur utama:** 1. Sistem menampilkan layar pembukaan vault. 2. Pengguna
memasukkan master password. 3. Sistem melakukan derivasi/verifikasi
kredensial dan membuka kunci data dengan aman. 4. Jika valid, sistem
menandai vault sebagai terbuka dalam sesi aplikasi. 5. Sistem
menampilkan dashboard.

**Alur alternatif:** - A1: Pengguna memilih biometrik dan fitur telah
diaktifkan → Android OS menampilkan prompt; jika berhasil, sistem
membuka akses sesuai kebijakan kunci. - A2: Master password salah →
sistem menolak akses dan menampilkan pesan umum. - A3: Autentikasi
biometrik dibatalkan/gagal → pengguna dapat mencoba lagi atau memakai
master password. - A4: Database rusak atau kunci tidak tersedia → sistem
tidak membuka data dan memberi petunjuk pemulihan yang aman. - A5:
Terlalu banyak percobaan gagal → sistem menerapkan penundaan/rate
limiting yang ditentukan kebijakan keamanan.

**Pasca kondisi:** Sesi vault terbuka; data dapat diakses sesuai aturan
penguncian.

**Kriteria penerimaan:** - Tidak ada data sensitif ditampilkan sebelum
autentikasi berhasil. - Pesan kegagalan tidak membocorkan apakah bagian
tertentu dari kunci benar. - Pembukaan vault tidak membutuhkan koneksi
internet.

### UC-03 --- Mengunci Vault

**Aktor:** Pengguna; Android OS (siklus hidup aplikasi).\
**Tujuan:** Menghentikan akses ke data vault.\
**Prasyarat:** Vault sedang terbuka.\
**Pemicu:** Pengguna menekan tombol kunci, aplikasi masuk background
melewati batas waktu, atau kebijakan keamanan meminta penguncian.

**Alur utama:** 1. Pengguna memilih Kunci Vault atau pemicu auto-lock
terjadi. 2. Sistem menghentikan akses ke data sensitif pada sesi aktif.
3. Sistem membersihkan state tampilan sensitif dan menutup akses kunci
sesi sesuai desain keamanan. 4. Sistem menampilkan layar terkunci.

**Alur alternatif:** - A1: Aplikasi kembali ke foreground sebelum batas
auto-lock → perilaku mengikuti kebijakan timeout yang ditetapkan; jangan
membuka data tanpa autentikasi jika batas telah terlampaui. - A2:
Aplikasi dihentikan sistem → saat dibuka kembali, sistem menerapkan
kebijakan lock yang sama.

**Pasca kondisi:** Data tidak dapat diakses sampai autentikasi berhasil
lagi.

**Kriteria penerimaan:** - Auto-lock dapat diuji pada beberapa durasi. -
Tampilan recent-apps tidak menampilkan informasi sensitif jika
perlindungan layar diaktifkan. - Kunci sesi tidak dibiarkan aktif tanpa
batas setelah aplikasi ditinggalkan.

### UC-04 --- Mengelola Password

**Aktor:** Pengguna.\
**Tujuan:** Menyimpan dan mengelola kredensial akun digital.\
**Prasyarat:** Vault terbuka; modul Password Vault dapat diakses.\
**Pemicu:** Pengguna membuka Password Vault.

**Alur utama --- menambah entri:** 1. Pengguna membuka Password Vault.
2. Pengguna memilih Tambah Password. 3. Sistem menampilkan formulir. 4.
Pengguna mengisi nama layanan, kategori, username/email, password, URL
login, dan catatan opsional. 5. Pengguna menyimpan. 6. Sistem
memvalidasi input dan menyimpan data secara terenkripsi. 7. Sistem
menampilkan entri pada daftar.

**Alur utama --- melihat entri:** 1. Pengguna memilih entri. 2. Sistem
menampilkan detail dengan password tersembunyi secara default. 3.
Pengguna memilih tampilkan password. 4. Sistem meminta autentikasi ulang
jika kebijakan mengharuskannya. 5. Sistem menampilkan password untuk
sesi singkat atau sampai pengguna menyembunyikannya kembali.

**Alur utama --- mengubah/menghapus:** 1. Pengguna memilih entri dan
tindakan edit atau hapus. 2. Untuk hapus, sistem meminta konfirmasi. 3.
Sistem menyimpan perubahan atau menghapus entri dan memperbarui
tampilan.

**Alur alternatif:** - A1: Input wajib kosong → sistem menandai field
yang perlu dilengkapi. - A2: Pengguna membatalkan → tidak ada
perubahan. - A3: Penyimpanan gagal → data lama tetap utuh dan sistem
menampilkan kegagalan. - A4: Pengguna menyalin password → sistem
menyalin ke clipboard dan menjadwalkan pembersihan bila memungkinkan.

**Pasca kondisi:** Entri tersimpan, diperbarui, atau dihapus sesuai
tindakan pengguna.

**Kriteria penerimaan:** - Password tersembunyi secara default. - Data
sensitif tidak masuk log. - Pencarian tidak membocorkan isi password ke
log atau sistem eksternal. - Perubahan database berhasil secara atomik.

### UC-05 --- Mengelola Tutorial & Link

**Aktor:** Pengguna.\
**Tujuan:** Menyimpan dan mengatur tautan tutorial/referensi.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna membuka menu Tutorial & Links.

**Alur utama:** 1. Pengguna memilih Tambah Link. 2. Pengguna memasukkan
judul dan URL. 3. Pengguna dapat memilih sumber/platform, kategori, tag,
dan menambahkan catatan. 4. Sistem memvalidasi URL. 5. Sistem menyimpan
item. 6. Pengguna dapat mencari, mengedit, menghapus, atau membuka item.

**Alur alternatif:** - A1: URL tidak valid atau skema tidak diizinkan →
sistem meminta koreksi. - A2: Tidak ada koneksi ketika membuka tautan →
aplikasi tetap menyimpan data dan memberi tahu bahwa akses situs
memerlukan internet. - A3: Aplikasi tujuan tidak tersedia → Android
menawarkan browser atau aplikasi lain yang tersedia.

**Pasca kondisi:** Referensi tersimpan secara lokal atau dibuka melalui
aplikasi eksternal.

**Kriteria penerimaan:** - Link tetap terlihat dan dapat dicari saat
offline. - Membuka URL tidak menghapus atau mengubah data tersimpan. -
Aplikasi tidak mengunduh video atau melakukan scraping otomatis.

### UC-06 --- Mengelola Transaksi Keuangan

**Aktor:** Pengguna.\
**Tujuan:** Mencatat pemasukan dan pengeluaran manual.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna membuka Finance Tracker.

**Alur utama:** 1. Pengguna memilih Tambah Transaksi. 2. Pengguna
memilih pemasukan atau pengeluaran. 3. Pengguna mengisi nominal, mata
uang, kategori, tanggal, dan catatan opsional. 4. Sistem memvalidasi
nominal dan data wajib. 5. Sistem menyimpan transaksi. 6. Sistem
memperbarui ringkasan berdasarkan transaksi yang tercatat.

**Alur alternatif:** - A1: Nominal tidak valid atau negatif → sistem
menolak input. - A2: Pengguna mengedit/menghapus transaksi → sistem
memperbarui ringkasan setelah perubahan berhasil. - A3: Tidak ada
transaksi → sistem menampilkan keadaan kosong dan saldo/ringkasan sesuai
aturan yang dijelaskan di UI.

**Pasca kondisi:** Transaksi tersimpan dan ringkasan diperbarui.

**Kriteria penerimaan:** - Perhitungan menggunakan tipe numerik yang
menghindari kesalahan floating point. - Filter periode dan kategori
konsisten. - UI menjelaskan bahwa data merupakan catatan manual, bukan
saldo rekening.

### UC-07 --- Mengelola Catatan Pribadi

**Aktor:** Pengguna.\
**Tujuan:** Menyimpan informasi dan catatan pribadi.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna membuka Private Notes.

**Alur utama:** 1. Pengguna memilih Tambah Catatan. 2. Pengguna mengisi
judul, isi, kategori/tag. 3. Pengguna menyimpan. 4. Sistem mengenkripsi
dan menyimpan catatan. 5. Pengguna dapat membuka, mengedit, mencari,
atau menghapus catatan.

**Alur alternatif:** - A1: Judul atau isi kosong → sistem mengikuti
aturan validasi yang ditetapkan produk. - A2: Penyimpanan gagal →
perubahan tidak dianggap berhasil. - A3: Pengguna membatalkan edit → isi
lama dipertahankan.

**Pasca kondisi:** Catatan tersimpan atau berubah sesuai tindakan.

**Kriteria penerimaan:** - Isi catatan dienkripsi saat tersimpan. - Isi
catatan tidak muncul di notifikasi atau log. - Pencarian bekerja secara
lokal.

### UC-08 --- Mengelola Dokumen

**Aktor:** Pengguna; Android OS (pemilih file).\
**Tujuan:** Mengimpor dan mengelola dokumen pribadi.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna membuka Document Vault.

**Alur utama --- impor:** 1. Pengguna memilih Impor Dokumen. 2. Android
OS menampilkan pemilih file. 3. Pengguna memilih dokumen. 4. Aplikasi
memeriksa ukuran dan tipe file. 5. Aplikasi menyalin file ke area privat
dan mengenkripsinya sebelum penyimpanan permanen. 6. Aplikasi menyimpan
metadata dokumen. 7. Aplikasi menampilkan dokumen pada daftar.

**Alur utama --- melihat/menghapus:** 1. Pengguna memilih dokumen. 2.
Sistem memverifikasi akses vault. 3. Sistem mendekripsi dokumen
sementara dengan perlindungan yang sesuai. 4. Jika format didukung,
sistem menampilkan preview. 5. Pengguna dapat menghapus dokumen setelah
konfirmasi.

**Alur alternatif:** - A1: Pengguna membatalkan pemilihan file → tidak
ada perubahan. - A2: Format tidak didukung → file dapat disimpan jika
kebijakan mengizinkan, tetapi preview tidak tersedia. - A3: File terlalu
besar atau ruang tidak cukup → sistem membatalkan impor dengan aman. -
A4: Proses enkripsi gagal → file sementara dibersihkan dan metadata
tidak ditandai berhasil. - A5: File sumber tidak lagi tersedia → sistem
memberi tahu pengguna tanpa merusak salinan internal yang sudah berhasil
dibuat.

**Pasca kondisi:** Dokumen tersimpan terenkripsi, ditampilkan, atau
dihapus sesuai tindakan.

**Kriteria penerimaan:** - Dokumen permanen tidak disimpan plaintext di
direktori publik. - File sementara ditangani dan dibersihkan dengan
aman. - Impor tidak memerlukan izin penyimpanan luas jika Storage Access
Framework mencukupi.

### UC-09 --- Mengelola Kategori

**Aktor:** Pengguna.\
**Tujuan:** Mengelompokkan data berdasarkan kebutuhan.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna membuka pengelolaan kategori atau membuat item
baru.

**Alur utama:** 1. Pengguna membuka kategori. 2. Pengguna memilih
tambah, edit, atau hapus kategori. 3. Pengguna mengisi nama dan opsi
ikon/warna. 4. Sistem memvalidasi nama dan ruang lingkup modul. 5.
Sistem menyimpan perubahan.

**Alur alternatif:** - A1: Nama kategori duplikat dalam modul yang sama
→ sistem meminta nama lain atau menggunakan kategori yang sudah ada. -
A2: Kategori masih digunakan → sistem meminta pengguna memilih kategori
pengganti atau mengonfirmasi perilaku penghapusan. - A3: Pengguna
membatalkan → tidak ada perubahan.

**Pasca kondisi:** Kategori diperbarui tanpa membuat item terkait
kehilangan relasi secara tidak sengaja.

**Kriteria penerimaan:** - Kategori terikat pada modul yang sesuai. -
Penghapusan kategori tidak otomatis menghapus data item.

### UC-10 --- Mengelola Pengaturan Keamanan

**Aktor:** Pengguna; Android OS (biometrik/Keystore).\
**Tujuan:** Mengatur mekanisme perlindungan vault.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna membuka Settings → Security.

**Alur utama:** 1. Pengguna membuka pengaturan keamanan. 2. Sistem
meminta autentikasi ulang untuk perubahan sensitif. 3. Pengguna memilih
pengaturan yang tersedia, seperti auto-lock atau biometrik. 4. Sistem
memvalidasi perubahan. 5. Sistem menyimpan pengaturan dengan aman dan
menerapkannya.

**Pengaturan yang direncanakan:** - durasi auto-lock - aktif/nonaktif
biometrik - kunci manual - kebijakan clipboard - perlindungan preview
recent-apps - ubah master password - tampilkan ulang status recovery
hanya jika desain keamanan mengizinkan (recovery key sebaiknya tidak
dapat ditampilkan ulang sebagai plaintext)

**Alur alternatif:** - A1: Perangkat tidak mendukung biometrik atau
belum memiliki biometrik terdaftar → opsi tidak tersedia dan master
password tetap dapat digunakan. - A2: Autentikasi ulang gagal →
perubahan sensitif dibatalkan. - A3: Pengguna mengubah master password →
sistem melakukan re-wrap/rotasi kunci sesuai desain `SECURITY.md`, bukan
sekadar mengganti string password.

**Pasca kondisi:** Pengaturan diterapkan atau tetap seperti semula jika
proses gagal.

**Kriteria penerimaan:** - Pengaturan sensitif membutuhkan autentikasi
ulang. - Mengubah master password tidak menyebabkan kehilangan data. -
Pengaturan biometrik tidak menghilangkan jalur autentikasi utama.

### UC-11 --- Membuat Backup Terenkripsi

**Aktor:** Pengguna; Android OS (pemilih lokasi file).\
**Tujuan:** Membuat salinan vault yang dapat disimpan pengguna.\
**Prasyarat:** Vault terbuka.\
**Pemicu:** Pengguna memilih Backup.

**Alur utama:** 1. Pengguna membuka menu Backup. 2. Sistem menjelaskan
bahwa backup berisi data pribadi dan harus dilindungi. 3. Pengguna
menentukan password backup atau mekanisme enkripsi yang disetujui desain
keamanan. 4. Sistem membuat snapshot data yang konsisten. 5. Sistem
mengenkripsi backup dengan format dan versi yang terdokumentasi. 6.
Android OS menampilkan pemilih lokasi penyimpanan. 7. Pengguna memilih
lokasi. 8. Sistem menulis file backup dan memverifikasi hasilnya. 9.
Sistem memberi tahu bahwa backup berhasil.

**Alur alternatif:** - A1: Pengguna membatalkan lokasi penyimpanan →
proses dihentikan tanpa mengubah vault. - A2: Ruang tidak cukup atau
penulisan gagal → file parsial ditangani dan tidak dilaporkan sebagai
backup berhasil. - A3: Enkripsi gagal → tidak ada file backup valid yang
ditandai selesai. - A4: Pengguna lupa password backup → backup tidak
dapat dipulihkan tanpa kredensial yang benar.

**Pasca kondisi:** File backup terenkripsi tersimpan di lokasi pilihan
pengguna.

**Kriteria penerimaan:** - File backup tidak memuat data sensitif
plaintext. - Backup mempunyai format/version marker dan validasi
integritas. - Backup dapat diuji dengan proses restore sebelum dianggap
valid.

### UC-12 --- Memulihkan Backup

**Aktor:** Pengguna; Android OS (pemilih file).\
**Tujuan:** Mengembalikan data dari backup terenkripsi.\
**Prasyarat:** Pengguna memiliki file backup yang valid dan kredensial
backup yang benar.\
**Pemicu:** Pengguna memilih Restore.

**Alur utama:** 1. Pengguna membuka menu Restore. 2. Android OS
menampilkan pemilih file. 3. Pengguna memilih file backup. 4. Sistem
memeriksa format dan versi backup. 5. Pengguna memasukkan password
backup atau kredensial yang diperlukan. 6. Sistem memverifikasi
integritas dan mendekripsi ke area sementara yang terlindungi. 7. Sistem
menampilkan ringkasan isi backup dan memperingatkan jika restore akan
mengganti data saat ini. 8. Pengguna mengonfirmasi. 9. Sistem melakukan
restore secara atomik atau melalui strategi staging yang dapat
dipulihkan. 10. Sistem memverifikasi database hasil restore. 11. Sistem
meminta autentikasi ulang jika diperlukan dan menampilkan hasil.

**Alur alternatif:** - A1: Password backup salah → restore dibatalkan;
data saat ini tidak berubah. - A2: File rusak/tidak dikenal → restore
ditolak. - A3: Versi backup tidak didukung → sistem menjelaskan dan
tidak mengubah data. - A4: Pengguna membatalkan konfirmasi → data saat
ini tidak berubah. - A5: Restore gagal di tengah proses → sistem
mempertahankan vault lama atau memulihkannya dari staging. - A6: Backup
berasal dari perangkat lain → sistem mengikuti mekanisme recovery dan
re-key yang ditentukan di `SECURITY.md`; jangan mengasumsikan kunci
Android Keystore perangkat lama tersedia.

**Pasca kondisi:** Data berhasil dipulihkan atau vault lama tetap utuh.

**Kriteria penerimaan:** - Restore tidak menimpa data sebelum backup
tervalidasi. - Kegagalan restore tidak membuat vault lama rusak. -
Format backup memiliki versi dan kompatibilitas yang jelas.

### UC-13 --- Mencari dan Memfilter Data

**Aktor:** Pengguna.\
**Tujuan:** Menemukan item dengan cepat.\
**Prasyarat:** Vault terbuka dan modul terkait tersedia.\
**Pemicu:** Pengguna memasukkan kata kunci atau memilih filter.

**Alur utama:** 1. Pengguna membuka pencarian pada modul. 2. Pengguna
memasukkan kata kunci atau memilih kategori/periode. 3. Sistem melakukan
pencarian lokal pada field yang diizinkan. 4. Sistem menampilkan hasil
yang cocok. 5. Pengguna memilih hasil untuk melihat detail.

**Alur alternatif:** - A1: Tidak ada hasil → sistem menampilkan keadaan
kosong. - A2: Kata kunci dihapus → sistem menampilkan daftar sesuai
filter default. - A3: Modul terkunci → sistem meminta autentikasi
sebelum hasil sensitif ditampilkan.

**Kriteria penerimaan:** - Pencarian bekerja tanpa internet. - Isi
password tidak ditampilkan sebagai cuplikan hasil. - Data sensitif tidak
dikirim ke layanan pencarian eksternal.

### UC-14 --- Membuka Tautan Tutorial

**Aktor:** Pengguna; Android OS / browser / aplikasi tujuan.\
**Tujuan:** Membuka URL yang disimpan.\
**Prasyarat:** Vault terbuka dan item link tersedia.\
**Pemicu:** Pengguna memilih Buka Link.

**Alur utama:** 1. Pengguna membuka detail item. 2. Pengguna memilih
Buka Link. 3. Sistem memvalidasi skema URL. 4. Android OS menerima
intent untuk membuka URL. 5. Browser atau aplikasi tujuan menangani URL.

**Alur alternatif:** - A1: Tidak ada aplikasi yang dapat menangani URL →
sistem menampilkan pesan yang sesuai. - A2: Tidak ada internet →
aplikasi tujuan mungkin tidak dapat memuat konten; item tetap
tersimpan. - A3: URL menggunakan skema yang tidak diizinkan → sistem
menolak membuka URL.

**Kriteria penerimaan:** - URL dibuka melalui mekanisme Android, bukan
dieksekusi sebagai kode. - URL tidak diubah tanpa persetujuan pengguna.

### UC-15 --- Menggunakan Biometrik

**Aktor:** Pengguna; Android OS.\
**Tujuan:** Membuka akses dengan autentikasi biometrik yang didukung
perangkat.\
**Prasyarat:** Vault telah disiapkan, biometrik perangkat tersedia, dan
pengguna telah mengaktifkan opsi ini.\
**Pemicu:** Pengguna memilih Gunakan Biometrik.

**Alur utama:** 1. Aplikasi meminta Android OS menampilkan prompt
biometrik. 2. Pengguna melakukan autentikasi. 3. Android OS
mengembalikan hasil autentikasi. 4. Aplikasi menggunakan hasil tersebut
untuk mengakses kunci yang dilindungi sesuai desain keamanan. 5. Vault
dibuka.

**Alur alternatif:** - A1: Pengguna membatalkan → tetap berada di layar
terkunci. - A2: Biometrik gagal → pengguna dapat mencoba lagi atau
menggunakan master password. - A3: Biometrik perangkat berubah/direset →
akses biometrik dapat dinonaktifkan dan pengguna harus memakai master
password/recovery sesuai kebijakan. - A4: Perangkat tidak mendukung
biometrik → fitur tidak ditampilkan.

**Kriteria penerimaan:** - Biometrik tidak pernah menyimpan data
biometrik di aplikasi. - Master password tetap tersedia sebagai metode
utama/fallback. - Perubahan status biometrik tidak mengakibatkan data
hilang.

### UC-16 --- Memilih File melalui Android

**Aktor:** Pengguna; Android OS.\
**Tujuan:** Memilih file untuk impor dokumen, backup, atau restore.\
**Prasyarat:** Fitur yang memerlukan file sedang digunakan.\
**Pemicu:** Pengguna memilih tombol pilih/impor/restore.

**Alur utama:** 1. Aplikasi meminta Android Storage Access Framework
membuka pemilih file. 2. Pengguna memilih file atau lokasi tujuan. 3.
Android OS memberikan URI dan izin akses sesuai pilihan. 4. Aplikasi
membaca atau menulis file melalui URI tersebut. 5. Aplikasi
menyelesaikan operasi dan melepaskan izin persisten jika tidak lagi
dibutuhkan.

**Alur alternatif:** - A1: Pengguna membatalkan → operasi dibatalkan
tanpa perubahan. - A2: Izin akses tidak tersedia/kedaluwarsa → aplikasi
meminta pengguna memilih ulang. - A3: File tidak dapat dibaca/ditulis →
aplikasi menampilkan pesan dan menjaga data tetap konsisten.

**Kriteria penerimaan:** - Gunakan Storage Access Framework jika
sesuai. - Jangan meminta izin akses seluruh penyimpanan tanpa kebutuhan
yang sah. - Penanganan URI dan izin mengikuti praktik Android yang
berlaku.

## 8. Aturan Umum Use Case

-   Semua use case data memerlukan vault terbuka, kecuali setup dan
    pembukaan vault.
-   Operasi pada modul sensitif dapat meminta autentikasi ulang
    berdasarkan kebijakan keamanan.
-   Setiap operasi simpan/edit/hapus harus memberikan umpan balik yang
    jelas.
-   Operasi gagal tidak boleh dilaporkan berhasil.
-   Penghapusan item tidak sama dengan penghapusan aman dari seluruh
    media flash; jangan menjanjikan secure erase yang tidak dapat
    dijamin Android.
-   Semua fitur inti harus dapat digunakan dalam mode pesawat.
-   Akses internet hanya diperlukan saat pengguna membuka URL eksternal
    atau jika pengguna sendiri memindahkan file melalui layanan pihak
    ketiga.

## 9. Aturan Bisnis

  -----------------------------------------------------------------------
  ID                                  Aturan
  ----------------------------------- -----------------------------------
  BR-01                               Satu instalasi MVP memiliki satu
                                      vault utama.

  BR-02                               Vault harus diinisialisasi sebelum
                                      modul data dapat digunakan.

  BR-03                               Data sensitif hanya boleh diakses
                                      setelah autentikasi berhasil.

  BR-04                               Password tidak ditampilkan secara
                                      default.

  BR-05                               Backup selalu terenkripsi.

  BR-06                               Restore harus memvalidasi backup
                                      sebelum mengganti data aktif.

  BR-07                               Kategori yang dihapus tidak
                                      otomatis menghapus item terkait.

  BR-08                               Transaksi keuangan dicatat manual
                                      oleh pengguna.

  BR-09                               Tautan disimpan lokal; konten situs
                                      eksternal tidak dijamin tersedia
                                      offline.

  BR-10                               Master password yang terlupa hanya
                                      dapat dipulihkan melalui mekanisme
                                      recovery yang telah dirancang.

  BR-11                               Tidak ada sinkronisasi atau
                                      pengiriman data otomatis ke server.

  BR-12                               Operasi file dan enkripsi harus
                                      berjalan di luar main thread.
  -----------------------------------------------------------------------

## 10. Kriteria Penerimaan Sistem

MVP use case dianggap siap diimplementasikan jika: - \[ \] Setup vault
dan recovery key telah ditentukan secara teknis. - \[ \] Pembukaan dan
penguncian vault memiliki alur yang jelas. - \[ \] Password Vault
memiliki alur CRUD lengkap. - \[ \] Autentikasi ulang dan auto-lock
didefinisikan. - \[ \] Backup dan restore memiliki skenario gagal yang
aman. - \[ \] Semua use case memiliki validasi dan alur alternatif. - \[
\] Data tetap dapat diakses tanpa internet setelah autentikasi. - \[ \]
Tidak ada use case yang membutuhkan akun server.

## 11. Hal yang Masih Perlu Diputuskan

Hal berikut harus diselesaikan pada dokumen arsitektur/keamanan sebelum
implementasi: 1. Detail derivasi master key, key-encryption key, dan
data-encryption key. 2. Apakah biometrik diaktifkan pada MVP atau
setelah fondasi master password selesai. 3. Format recovery key,
prosedur verifikasi, dan pemulihan pada perangkat baru. 4. Format file
backup, KDF, parameter, versi, dan strategi migrasi. 5. Apakah
penguncian per modul memakai autentikasi ulang vault atau kredensial
independen. Baseline MVP: autentikasi ulang vault. 6. Kebijakan durasi
auto-lock dan clipboard timeout. 7. Format dokumen yang mendukung
preview secara lokal.

Jangan mengisi keputusan teknis sensitif dengan asumsi tersembunyi.
Catat keputusan akhir di `SECURITY.md` dan `ARCHITECTURE.md`.
