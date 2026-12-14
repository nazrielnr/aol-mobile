# Artha Tracker

Aplikasi pencatat keuangan pribadi untuk Android, dibuat dengan Kotlin dan Jetpack Compose sebagai tugas mata kuliah Mobile Programming. Tampilannya bergaya "liquid glass", tersedia dalam bahasa Indonesia dan Inggris, dengan tema terang dan gelap.

## Fitur

**Pencatatan**
- Catat pengeluaran dan pemasukan secara manual.
- Catat lewat suara. Hasilnya dikonfirmasi dengan slider: geser ke kanan untuk simpan, ke kiri untuk edit.
- Pindai struk dari kamera atau galeri. Teksnya dibaca di perangkat dengan ML Kit.
- Deteksi transaksi dari notifikasi bank dan e-wallet, lalu dikonfirmasi dulu sebelum dicatat. Transfer antar rekening sendiri dan notifikasi ganda dikenali.

**Milikku**
- Rekening bank, e-wallet, dan uang tunai dalam bentuk kartu, dengan desain yang bisa diganti.
- Transfer antar rekening.
- Langganan (Netflix, Spotify, dan sejenisnya) beserta riwayat pembayarannya.

**Melihat data**
- Beranda dengan total saldo, pemasukan, dan pengeluaran.
- Aktivitas dengan kalender yang bisa dilipat, pencarian, dan filter.
- Laporan per kategori dalam bentuk grafik.

## Sumber notifikasi yang dikenali

Bank BCA, blu, Mandiri, BRI, BNI, BSI, CIMB Niaga, Permata, Jago, SeaBank, Krom, Jenius, Neo Bank, Allo Bank, GoPay, OVO, DANA, ShopeePay, Shopee, LinkAja, AstraPay, dan Flip.

Daftar nama paketnya ada di [`NotificationSourceRegistry.kt`](app/src/main/java/com/aol/moneytracker/domain/notification/NotificationSourceRegistry.kt). Tidak semuanya sudah dicoba dengan notifikasi asli.

## Teknologi

| Bagian | Yang dipakai |
|---|---|
| Bahasa | Kotlin 2.0 |
| UI | Jetpack Compose, Material 3, shader AGSL |
| Data | Room (SQLite), Kotlin Coroutines dan Flow |
| OCR | ML Kit Text Recognition |
| Logo bank | idn-finlogos, Coil SVG |
| Android | minSdk 26, targetSdk 35 |

## Struktur project

```
app/src/main/java/com/aol/moneytracker/
├── data/          # Room: entity, DAO, database, repository
├── domain/        # model, aturan saldo, parsing notifikasi
├── notification/  # listener notifikasi dan notifikasi konfirmasi
├── presentation/  # komponen, layar, navigasi, tema
└── util/          # format mata uang dan tanggal, bahasa, tema
```

## Menjalankan

Yang dibutuhkan: Android Studio (atau Android SDK 35) dan JDK 17 ke atas.

```bash
git clone https://github.com/nazrielnr/aol-mobile.git
cd aol-mobile
./gradlew assembleDebug        # APK di app/build/outputs/apk/debug/
./gradlew installDebug         # pasang ke perangkat atau emulator yang tersambung
./gradlew testDebugUnitTest    # unit test
```

Di PowerShell, ganti `./gradlew` dengan `.\gradlew.bat`.

Build release memakai R8 dan masih ditandatangani dengan kunci debug, jadi belum untuk dirilis ke Play Store.

## Izin dan data

- **Akses notifikasi** (opsional, diaktifkan di Pengaturan Android): untuk membaca notifikasi dari aplikasi bank dan e-wallet yang ada di daftar.
- **Kirim notifikasi:** untuk menanyakan konfirmasi transaksi.
- **Mikrofon:** untuk catat suara. Pengenalan suara ditangani layanan bawaan Android, yang bisa saja memakai internet.
- **Kamera dan getar:** untuk memindai struk dan umpan balik sentuhan.

Transaksi disimpan di database lokal pada perangkat. Izin internet muncul di APK karena dibawa oleh library, dan backup otomatis Android masih aktif.

## Dokumen lain

- [Audit siklus transaksi](docs/phase-4-audit.md)
- [Validasi di perangkat asli](docs/phase-4-real-device-validation.md)
