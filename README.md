# KasirKu v1.1.1

Aplikasi kasir (Point of Sale / POS) Android yang berjalan **100% offline** dengan tampilan minimalis modern, ringan, dan mendukung layar **120 Hz / 120 fps**. Dibangun menggunakan **Kotlin** dan **Jetpack Compose (Material Design 3)**.

---

## Download APK

File `.apk` hasil build otomatis tersedia di halaman **Releases** repositori GitHub ini:

1. Buka tab **Releases** di sisi kanan halaman repositori GitHub.
2. Pilih rilis terbaru (**Latest** / `v1.1.1`).
3. Unduh file **`KasirKu-*.apk`** pada bagian **Assets**, lalu pasang di perangkat Android Anda (minimal Android 7.0 / API 24).

> **Build Otomatis (GitHub Actions):** Workflow `.github/workflows/build-release.yml` akan otomatis menjalankan unit test dan membangun APK ke halaman **Releases** setiap kali ada *push* ke branch `main`, pembuatan tag versi (`v*`), atau dijalankan manual dari tab **Actions → Build & Release APK → Run workflow**.
>
> Untuk menghasilkan **Release APK** yang ditandatangani kunci rilis Anda sendiri, tambahkan *Repository Secrets* berikut: `KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD`. Jika belum diatur, workflow otomatis membangun APK yang tetap siap diinstal menggunakan *debug keystore*.

---

## Apa yang Baru di v1.1.1

- **Perbaikan Bug Kolom Pencarian:** mengetik cepat pada kolom pencarian nama barang di tab **Kasir** dan **Produk** kini sinkron secara instan tanpa huruf teracak atau kursor melompat.
- **Scroll 120 Hz Lebih Halus (Ribuan Produk):** pemformatan harga Rupiah dipercepat, data tampilan produk diproses di *background thread*, dan kartu produk diringankan agar scroll tetap mulus pada katalog besar.
- **Ekspor Laporan PDF 1 Lembar Profesional:** menu **Ekspor** di tab **Laporan** kini mendukung ekspor laporan penjualan 1 halaman A4 lengkap dengan ringkasan KPI, grafik penjualan per jam, grafik donat metode pembayaran, tabel produk terlaris, rekonsiliasi kas, pengeluaran, kasbon, dan ringkasan transaksi (opsi sertakan/sembunyikan laba sesuai PIN Admin).

## Apa yang Baru di v1.1.0

- **Performa Ringan & 120 Hz / 120 fps:** otomatis memilih mode *refresh rate* tertinggi yang sesuai resolusi layar, pemfilteran daftar produk/laporan di *background thread* (`Dispatchers.Default`), serta daftar yang lebih halus dengan model `@Immutable` dan `contentType`.
- **Simpan Sementara Keranjang (Hold / Pending Orders):** tahan transaksi yang sedang berlangsung dan lanjutkan kembali tanpa kehilangan item atau diskon.
- **Diskon per Item & Harga Grosir Otomatis:** dukungan diskon nominal (`Rp`) atau persen (`%`) di tiap barang, serta harga grosir otomatis berdasarkan minimal kuantitas beli.
- **Tampilan QRIS Toko Offline:** simpan gambar QRIS toko via Android Photo Picker dan tampilkan langsung (bisa diperbesar) saat pembayaran QRIS.
- **Stok Masuk, Stok Keluar & Stok Opname:** penyesuaian stok lengkap dengan riwayat pergerakan otomatis dari penjualan maupun pembatalan (*void*).
- **Cetak Label Barcode Thermal (Code128):** cetak label barcode produk langsung ke printer Bluetooth dengan jumlah salinan yang dapat diatur.
- **Laporan Mingguan/Bulanan, Tutup Kasir (Z-Report) & Pengeluaran:** pantau omzet multi-periode, catat modal awal kas laci, pengeluaran operasional, estimasi kas di laci, dan laba bersih.
- **Piutang / Kasbon Pelanggan:** catat transaksi belum lunas dengan nama pelanggan dan lunasi dalam satu ketuk.
- **Backup & Restore Offline (`.zip`):** cadangkan dan pulihkan seluruh database, pengaturan toko, hingga gambar QRIS tanpa koneksi internet.
- **PIN Admin (SHA-256 salted):** proteksi opsional untuk laba bersih, edit/hapus produk, hapus pengeluaran, dan pembatalan transaksi.

---

## Fitur Utama

- **Kasir & Keranjang Belanja Offline (120 Hz Smooth)**
  - Pencarian cepat dan pemfilteran ringan di *background thread* dengan dukungan **refresh rate tinggi hingga 120 Hz / 120 fps**.
  - **Simpan Sementara (Hold / Pending Orders):** tunda transaksi pelanggan dan lanjutkan kembali kapan saja.
  - **Diskon per Item & Harga Grosir Otomatis:** atur diskon nominal (`Rp`) atau persen (`%`) per barang, serta harga grosir otomatis berdasarkan minimal pembelian.
  - Metode pembayaran: **TUNAI**, **QRIS** (tampil gambar QRIS toko offline), **TRANSFER**, **DEBIT**, dan **KASBON (Piutang)**.
  - Tata letak adaptif untuk layar ponsel (bottom bar & keranjang bottom sheet) dan tablet/foldable (navigation rail & panel keranjang berdampingan).

- **Pemindai Barcode 1D & QR Code (Kamera)**
  - Memindai barcode 1D (EAN-13, EAN-8, UPC-A, Code 128, dll.) dan QR Code langsung melalui kamera dengan **CameraX** dan **Google ML Kit Barcode Scanning** secara lokal.
  - Dilengkapi tombol lampu kilat (torch), mode scan beruntun, dan input kode manual.
  - Kartu konfirmasi jumlah item (`-` / `+`) saat barcode terdeteksi untuk mencegah penambahan ganda yang tidak disengaja.
  - Pencocokan otomatis variasi angka nol di depan (UPC-A / EAN-13) dan pintasan tambah barang baru jika kode belum terdaftar.

- **Manajemen Stok, Impor Excel & Label Barcode**
  - **Stok Masuk, Stok Keluar & Stok Opname** lengkap dengan **Riwayat Pergerakan Stok** (termasuk pencatatan otomatis saat penjualan dan pembatalan/void).
  - **Cetak Label Barcode Thermal (Code128)** langsung ke printer Bluetooth dengan jumlah salinan yang dapat dipilih.
  - Impor daftar barang dan harga dari file **`.xlsx`**, **`.xls`**, **`.csv`**, maupun database **SQLite (`.db`, `.sqlite`, `.sqlite3`)** dari PC.
  - Deteksi kolom otomatis, pemetaan kolom manual, pemilihan tabel SQLite, serta ekspor daftar barang & laporan penjualan ke **Excel (`.xlsx`)**.

- **Cetak Struk Thermal Bluetooth (ESC/POS)**
  - Mendukung printer thermal Bluetooth **58 mm** (32 karakter/baris) dan **80 mm** (48 karakter/baris).
  - Cetak struk penjualan (termasuk diskon item, nama pelanggan & status KASBON), **Z-Report / Tutup Kasir**, dan **label barcode produk**.
  - Kustomisasi header/footer struk dan cetak ulang dari riwayat transaksi.

- **Laporan Harian/Mingguan/Bulanan, Shift & Kasbon**
  - Pilihan periode laporan **Harian**, **Mingguan**, dan **Bulanan** dengan grafik penjualan per jam, rincian metode pembayaran, dan daftar produk terlaris.
  - **Tutup Kasir / Shift (Z-Report):** catat modal awal kas laci, pengeluaran operasional, estimasi uang di laci, dan laba bersih.
  - **Piutang / Kasbon Pelanggan:** daftar transaksi belum lunas dengan pelunasan satu ketuk.
  - Riwayat transaksi lengkap dengan opsi **Batalkan (Void)** yang mengembalikan stok otomatis.

- **Backup Offline & Keamanan PIN Admin**
  - **Backup & Restore Offline (`.zip`):** simpan dan pulihkan seluruh database produk, transaksi, pergerakan stok, pengeluaran, pengaturan toko, dan gambar QRIS tanpa internet.
  - **PIN Admin (SHA-256 salted):** opsional mengunci laba bersih, edit/hapus produk, hapus pengeluaran, dan pembatalan transaksi.
  - **QRIS Toko Offline:** pilih gambar QRIS via Android Photo Picker (tanpa izin penyimpanan luas) untuk ditampilkan saat pembayaran QRIS.

---

## Teknologi yang Digunakan

- **Bahasa:** Kotlin
- **UI & Performa:** Jetpack Compose, Material Design 3, Navigation Compose (type-safe routes), `@Immutable` state, & dukungan *high refresh rate* (hingga 120 Hz)
- **Font Lokal:** Plus Jakarta Sans & JetBrains Mono
- **Database & Penyimpanan Lokal:** Room (SQLite v2 dengan migrasi `MIGRATION_1_2`), DataStore Preferences, & `kotlinx.serialization`
- **Backup & Keamanan:** Arsip `.zip` offline (database, pengaturan, & gambar QRIS) serta *hashing* PIN Admin **SHA-256 salted**
- **Kamera & Barcode:** CameraX & Google ML Kit Barcode Scanning (on-device)
- **Media:** Android Photo Picker (`PickVisualMedia`) tanpa izin penyimpanan luas
- **Impor Excel:** Parser OpenXML `.xlsx` bawaan, JXL (`.xls`), parser CSV, & SQLite reader
- **Cetak Thermal:** Bluetooth Classic SPP (ESC/POS: struk penjualan, Z-Report, & label barcode Code128)
- **Pengujian:** JUnit, Robolectric, & Kotlin Coroutines Test

---

## Struktur Proyek

```text
app/src/main/java/com/example/
├── MainActivity.kt               # Navigasi utama, tata letak adaptif, & konfigurasi 120 Hz
├── data/
│   ├── backup/                   # BackupManager (ekspor/restore .zip & simpan gambar QRIS offline)
│   ├── importer/                 # Parser Excel/CSV/SQLite & eksportir .xlsx
│   ├── local/                    # Room entities (Product, Transaction, HeldOrder, StockMovement, Expense), DAO, & KasirDatabase v2
│   ├── preferences/              # StoreSettingsRepository (DataStore: toko, printer, modal awal, QRIS, PIN Admin)
│   └── repository/               # PosRepository (grosir, diskon item, hold, stok, kasbon, pengeluaran, laporan)
├── printer/                      # BluetoothPrinterManager (ESC/POS struk, Z-Report, & label Code128)
├── ui/
│   ├── components/               # BarcodeScannerDialog, ExcelImportDialog, ReceiptPreviewDialog, ProductEditorDialog, AdminPinDialog
│   ├── navigation/               # Definisi rute Navigation Compose
│   ├── pos/                      # Layar Kasir, keranjang, hold order, diskon item, QRIS, kasbon, & PosViewModel
│   ├── products/                 # Manajemen katalog barang, impor/ekspor Excel, stok opname & riwayat stok
│   ├── reports/                  # Laporan harian/mingguan/bulanan, Z-Report, pengeluaran, kasbon, & riwayat transaksi
│   ├── settings/                 # Pengaturan toko, pajak, printer, modal awal, QRIS, PIN Admin, & backup/restore
│   └── theme/                    # Palet warna, tipografi, & tema Material 3
└── util/                         # FormatUtils (Rupiah, tanggal/waktu) & PinHasher (SHA-256 salted)
```

---

## Persyaratan & Cara Menjalankan

### Persyaratan
- **Android Studio** terbaru (mendukung AGP `9.1.1`)
- **JDK 21** (atau JDK 11+ untuk kompilasi lokal)
- Perangkat Android minimal **API 24 (Android 7.0)** (`targetSdk 37`)

### Build & Uji Lokal
1. Clone repositori ini:
   ```bash
   git clone https://github.com/<username>/KasirKu.git
   cd KasirKu
   ```
2. Buka proyek di Android Studio, lalu sinkronkan Gradle.
3. Jalankan unit test & Robolectric test:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Build dan pasang ke perangkat Android:
   ```bash
   ./gradlew :app:installDebug
   ```

> **Catatan Izin:** Aplikasi hanya meminta izin **Kamera** (untuk pemindai barcode) dan **Bluetooth** (untuk printer thermal). Tidak ada izin penyimpanan luas karena impor/ekspor Excel & backup `.zip` menggunakan Storage Access Framework (`OpenDocument` & `CreateDocument`), dan pemilihan gambar QRIS menggunakan **Android Photo Picker** (`PickVisualMedia`).

---

## Format Kolom Impor Excel / CSV

Saat mengimpor file `.xlsx`, `.xls`, atau `.csv`, kolom akan dideteksi otomatis berdasarkan nama header (seperti *Barcode*, *Nama Barang*, *Harga Jual*, *Harga Modal*, *Stok*, *Kategori*, *Satuan*). Anda juga dapat menyesuaikan pemetaan kolom secara manual di dalam aplikasi sebelum menyimpan.

---

## Kontribusi

Kontribusi sangat terbuka untuk pengembangan **KasirKu**. Silakan baca [CONTRIBUTING.md](CONTRIBUTING.md) untuk panduan pengiriman perubahan.

---

## Lisensi

Proyek ini dirilis di bawah lisensi **MIT**. Lihat file [LICENSE](LICENSE) untuk informasi selengkapnya.
