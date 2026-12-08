# Personal Vault — Panduan Sistem UI/UX (iOS Liquid Glass & 60-30-10)

Dokumen ini mendefinisikan sistem desain visual, tipografi, interaksi gerak, aksesibilitas, dan peta layar **Personal Vault** yang mengadaptasi bahasa desain **iOS Liquid Glass** dengan aturan warna **60-30-10 Sapphire-Obsidian** untuk platform Android (Jetpack Compose + Material 3).

---

## 1. Filosofi Desain & Aturan 60-30-10

Desain antarmuka Personal Vault menggabungkan kedalaman gelap yang tenang untuk keterbacaan brankas pribadi dengan sorotan atmosferik biru safir dan panel kaca berlapis (*translucent layered glass*):

| Proporsi | Peran Visual | Token & Warna Utama (Dark Default) | Adaptasi Light Mode |
| --- | --- | --- | --- |
| **60% — Dominan (Kanvas)** | Latar kanvas utama & ruang negatif yang menjaga fokus konten | `ObsidianCanvas` (`#05070E`), `MidnightSlate` (`#0B1120`) | `GlacialPorcelain` (`#F2F6FC`) |
| **30% — Sekunder (Atmosfer & Kaca)** | Gradasi aura atmosferik di bagian atas & kartu kaca berlapis | `AuraGlacialSky` (`#9EC5FE`), `AuraLuminousCobalt` (`#2B7FFF`), `AuraDeepSapphire` (`#0F2557`), `DeepNavySurface` (`#0D1528`) | Panel frosted terang dengan batas spekular lembut |
| **10% — Aksen (Aksi & Status)** | Tombol CTA utama, status aktif, filter terpilih, dan indikator semantik | `ElectricSapphire` (`#2B7FFF`), `SemanticEmerald` (`#34D399`), `SemanticCoral` (`#F87171`) | `ElectricSapphire` (`#2B7FFF`) + warna semantik terjaga kontrasnya |

> [!NOTE]
> Mode default aplikasi (`AppThemeMode.DARK`) disetel pada `SecurityPreferences.kt` dan `AppPreferencesDataStore.kt`, serta disinkronkan dengan `enableEdgeToEdge` (`SystemBarStyle.dark` / `SystemBarStyle.light`) pada `MainActivity.kt` dan `themes.xml`.

---

## 2. Token Tema & Tipografi

Seluruh token berada di paket `com.personalvault.app.app.theme`:

- **`Color.kt`**: Mendefinisikan palet dasar 60-30-10 serta kelas token kaca `VaultGlassColors` (`DarkVaultGlassColors`, `LightVaultGlassColors`, dan `LocalVaultGlassColors`).
- **`Theme.kt`**: Menyediakan `PersonalVaultTheme` (ekspos `VaultTheme.glass` via `LocalVaultGlassColors`) dan `PersonalVaultShapes` dengan skala sudut terkunci:
  - Kartu / Hero / Kontainer besar: `24.dp`
  - Input / Seksi / Panel menengah: `20.dp`
  - Chip / Elemen kompak: `16.dp`
  - Tombol pil utama & ikon: `CircleShape` (tinggi sentuh minimal `44.dp`)
- **`Type.kt`**: Skala tipografi optik terinspirasi Apple dengan angka tabular (`fontFeatureSettings = "tnum"`) untuk saldo, penghitung, dan metrik:
  - `displaySmall`: `32.sp`, `letterSpacing = (-0.8).sp`, `fontFeatureSettings = "tnum"`
  - `headlineMedium`: `26.sp`
  - `titleLarge`: `20.sp`
  - `titleMedium`: `16.sp`
  - `bodyLarge`: `15.sp`
  - `bodyMedium`: `14.sp`
  - `bodySmall`: `12.sp`
  - `labelLarge`: `14.sp`
  - `labelMedium`: `12.sp`
  - `labelSmall`: `11.sp`

---

## 3. Komponen Design System (`core/designsystem`)

Seluruh komponen reusable berada di `com.personalvault.app.core.designsystem` dan tidak memuat logika domain/keamanan secara langsung:

### `VaultBackdrop.kt`
- **`VaultAtmosphereBackground`**: Merender kanvas `ObsidianCanvas` / `GlacialPorcelain` dengan dua radial gradient (`AuraGlacialSky` & `AuraLuminousCobalt` / `AuraDeepSapphire`) dan vignette bawah agar kartu tetap terbaca kontras.
- **`LiquidGlassScaffold`**: Kerangka layar edge-to-edge yang membungkus `VaultAtmosphereBackground`, `Scaffold` transparan, top bar, dan slot konten/FAB.

### `LiquidGlassComponents.kt`
- **`Modifier.liquidPressScale`**: Umpan balik tekan langsung (*press-down feedback*) berskala `0.97f` menggunakan pegas tanpa pantulan (`Spring.DampingRatioNoBouncy`).
- **Kontainer & Kartu**:
  - `LiquidGlassCard`: Kartu kaca berlapis dengan latar translusen dan garis tepi spekular atas (*top specular border*).
  - `LiquidGlassHeroCard`: Kartu sorotan atas untuk ringkasan saldo/status brankas.
  - `LiquidQuickActionTile`: Ubin aksi cepat di beranda.
  - `LiquidSectionRow`: Baris daftar bergaya iOS grouped row dengan ikon/judul/aksi.
- **Navigasi & Kontrol**:
  - `LiquidTopBar`: Bilah atas transparan dengan tombol kembali `LiquidGlassIconButton` berbentuk kapsul/lingkaran.
  - `LiquidPillButton` & `LiquidOutlinedPillButton`: Tombol aksi utama/sekunder berbentuk pil (`CircleShape`, area sentuh ≥ `44.dp`).
  - `LiquidTextField`: Kolom input berkaca dengan batas fokus safir dan opsi masker password.
  - `LiquidFilterChip` & `LiquidStatusPill`: Pil filter dan badge status (`Emerald`, `Sapphire`, `Coral`).

---

## 4. Aturan Gerak, Keamanan Visual, & Aksesibilitas

1. **Pegas Tanpa Overshoot**: Interaksi tekan memakai `Spring.DampingRatioNoBouncy` agar responsif dan tenang seperti antarmuka iOS tanpa mengorbankan kejelasan state.
2. **Keamanan Tidak Dikompromikan oleh UI**:
   - `FLAG_SECURE` tetap aktif di `MainActivity` untuk melindungi layar sensitif dari screenshot/screen recording.
   - Kata sandi dan data sensitif tetap tersamar (*masked*) secara default dan hanya dibuka setelah re-autentikasi bila diwajibkan.
   - Tidak ada rahasia yang disimpan ke `rememberSaveable` atau argumen navigasi, dan tidak ada klaim keamanan berlebihan seperti "100% aman".
3. **Status Lengkap**: Setiap layar mempertahankan status kosong (*empty state*), memuat (*loading*), galat (*error*), serta dialog konfirmasi untuk tindakan destruktif (hapus data, reset vault, restore backup).
4. **Target Sentuh & Kontras**: Seluruh tombol interaktif mempertahankan area sentuh minimal `44.dp` dengan kontras teks terang di atas permukaan obsidian/navy (`Dark`) atau teks gelap di atas porcelain (`Light`).

---

## 5. Inventaris Layar & Peta Navigasi (`VaultDestination`)

Seluruh layar dikelola oleh `VaultNavHost.kt` dengan rute di `VaultDestination.kt`:

| Rute `VaultDestination` | Layar (`feature/*`) | Peran Utama |
| --- | --- | --- |
| `SETUP` | `onboarding/SetupVaultScreen.kt` | Onboarding pembuatan vault & penetapan master password |
| `RESTORE_ONBOARDING` | `backup/BackupRestoreScreen.kt` | Pemulihan brankas dari berkas cadangan terenkripsi |
| `UNLOCK` | `unlock/UnlockVaultScreen.kt` | Pembukaan brankas via master password / biometrik |
| `RECOVER` | `unlock/RecoverVaultScreen.kt` | Pemulihan akses brankas menggunakan Recovery Key |
| `HOME` | `home/HomeScreen.kt` | Dasbor utama brankas, quick actions, ringkasan modul & status kunci |
| `PASSWORDS` | `passwords/PasswordVaultScreen.kt` | Daftar akun & pencarian kata sandi tersimpan |
| `PASSWORD_DETAIL` | `passwords/PasswordDetailScreen.kt` | Detail kredensial (masked default, salin aman, re-auth) |
| `PASSWORD_EDITOR` | `passwords/PasswordEditorScreen.kt` | Tambah/ubah entri kata sandi + generator password |
| `LINKS` | `links/TutorialLinksScreen.kt` | Pengelola tautan tutorial & referensi pribadi |
| `FINANCE` | `finance/FinanceTrackerScreen.kt` | Pelacak transaksi & ringkasan keuangan pribadi |
| `NOTES` | `notes/PrivateNotesScreen.kt` | Daftar catatan pribadi terenkripsi |
| `NOTE_EDITOR` | `notes/PrivateNoteEditorScreen.kt` | Editor catatan pribadi |
| `DOCUMENTS` | `documents/DocumentVaultScreen.kt` | Brankas lampiran/dokumen pribadi terenkripsi |
| `CATEGORIES` | `categories/CategoriesScreen.kt` | Manajemen kategori item lintas modul |
| `BACKUP_RESTORE` | `backup/BackupRestoreScreen.kt` | Ekspor & impor cadangan brankas terenkripsi |
| `SECURITY_SETTINGS` | `settings/SecuritySettingsScreen.kt` | Pengaturan tema (Dark/Light/System), auto-lock, biometrik, & keamanan |
