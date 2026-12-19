# KasirKu

Aplikasi kasir (Point of Sale / POS) Android yang berjalan **100% offline** dengan tampilan minimalis modern, dibangun menggunakan **Kotlin** dan **Jetpack Compose (Material Design 3)**.

---

## Download APK

File `.apk` hasil build otomatis tersedia di halaman **Releases** repositori GitHub ini:

1. Buka tab **Releases** di sisi kanan halaman repositori GitHub.
2. Pilih rilis terbaru (**Latest** / `v1.0.0`).
3. Unduh file **`KasirKu-*.apk`** pada bagian **Assets**, lalu pasang di perangkat Android Anda (minimal Android 7.0 / API 24).

> **Build Otomatis (GitHub Actions):** Workflow `.github/workflows/build-release.yml` akan otomatis menjalankan pengujian dan membangun APK ke halaman **Releases** setiap kali ada *push* ke branch `main`, pembuatan tag versi (`v*`), atau dijalankan manual dari tab **Actions → Build & Release APK → Run workflow**.
>
> Untuk menghasilkan **Release APK** yang ditandatangani kunci rilis Anda sendiri, tambahkan *Repository Secrets* berikut: `KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD`. Jika belum diatur, workflow otomatis membangun APK yang tetap siap diinstal menggunakan *debug keystore*.

---

## Fitur Utama

- **Kasir & Keranjang Belanja Offline**
  - Pencarian cepat berdasarkan nama atau kode barcode serta filter kategori.
  - Perhitungan otomatis subtotal, diskon transaksi, pajak/PPN (opsional), dan kembalian.
  - Mendukung beberapa metode pembayaran: **TUNAI**, **QRIS**, **TRANSFER**, dan **DEBIT**.
  - Tata letak adaptif untuk layar ponsel (bottom bar & keranjang bottom sheet) dan tablet/foldable (navigation rail & panel keranjang berdampingan).

- **Pemindai Barcode 1D & QR Code (Kamera)**
  - Memindai barcode 1D (EAN-13, EAN-8, UPC-A, Code 128, dll.) dan QR Code langsung melalui kamera dengan **CameraX** dan **Google ML Kit Barcode Scanning** secara lokal.
  - Dilengkapi tombol lampu kilat (torch), mode scan beruntun, dan input kode manual.
  - Kartu konfirmasi jumlah item (`-` / `+`) saat barcode terdeteksi untuk mencegah penambahan ganda yang tidak disengaja.
  - Pencocokan otomatis variasi angka nol di depan (UPC-A / EAN-13) dan pintasan tambah barang baru jika kode belum terdaftar.

- **Impor & Ekspor Excel / Database PC**
  - Mendukung impor daftar barang dan harga dari file **`.xlsx`**, **`.xls`**, **`.csv`**, maupun database **SQLite (`.db`, `.sqlite`, `.sqlite3`)** dari PC.
  - Deteksi kolom otomatis dengan dialog pemetaan kolom manual, pemilihan tabel SQLite, serta pratinjau data sebelum impor.
  - Opsi perbarui data barang otomatis jika barcode/nama sudah ada.
  - Ekspor daftar barang (atau template kosong) dan laporan penjualan harian ke file **Excel (`.xlsx`)**.

- **Cetak Struk Thermal Bluetooth (ESC/POS)**
  - Mendukung printer thermal Bluetooth **58 mm** (32 karakter/baris) dan **80 mm** (48 karakter/baris).
  - Fitur cari perangkat *paired*, tes cetak, cetak ulang struk dari riwayat, cetak otomatis setelah checkout, serta bagikan struk sebagai teks.
  - Kustomisasi header struk (nama toko, alamat, nomor telepon, catatan kaki).

- **Laporan Penjualan Harian Otomatis**
  - Ringkasan otomatis per tanggal: total omzet, estimasi laba kotor, rata-rata transaksi, jumlah transaksi sukses, dan total barang terjual.
  - Grafik penjualan per jam, rincian metode pembayaran, dan daftar produk terlaris.
  - Riwayat transaksi lengkap dengan opsi **Batalkan (Void)** yang mengembalikan stok secara otomatis.

---

## Teknologi yang Digunakan

- **Bahasa:** Kotlin
- **UI:** Jetpack Compose, Material Design 3, Navigation Compose (type-safe routes)
- **Font Lokal:** Plus Jakarta Sans & JetBrains Mono
- **Database Lokal:** Room (SQLite) & DataStore Preferences
- **Kamera & Barcode:** CameraX & Google ML Kit Barcode Scanning (on-device)
- **Impor Excel:** Parser OpenXML `.xlsx` bawaan, JXL (`.xls`), parser CSV, & SQLite reader
- **Cetak Struk:** Bluetooth Classic SPP (ESC/POS)
- **Pengujian:** JUnit, Robolectric, & Kotlin Coroutines Test

---

## Struktur Proyek

```text
app/src/main/java/com/example/
├── MainActivity.kt               # Navigasi utama & tata letak adaptif
├── data/
│   ├── importer/                 # Parser Excel/CSV/SQLite & eksportir .xlsx
│   ├── local/                    # Room entities, DAO, & KasirDatabase
│   ├── preferences/              # StoreSettingsRepository (DataStore)
│   └── repository/               # PosRepository (stok, checkout atomik, laporan)
├── printer/                      # BluetoothPrinterManager (ESC/POS & pratinjau struk)
├── ui/
│   ├── components/               # BarcodeScannerDialog, ExcelImportDialog, ReceiptPreviewDialog, ProductEditorDialog
│   ├── navigation/               # Definisi rute Navigation Compose
│   ├── pos/                      # Layar Kasir, keranjang, pembayaran, & PosViewModel
│   ├── products/                 # Manajemen katalog barang, impor/ekspor Excel
│   ├── reports/                  # Laporan harian, grafik per jam, & riwayat transaksi
│   ├── settings/                 # Pengaturan toko, pajak, & printer Bluetooth
│   └── theme/                    # Palet warna, tipografi, & tema Material 3
└── util/                         # Format Rupiah & utilitas tanggal/waktu
```

---

## Persyaratan & Cara Menjalankan

### Persyaratan
- **Android Studio** terbaru (mendukung AGP `9.1.1`)
- **JDK 11+**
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

> **Catatan Izin:** Aplikasi hanya meminta izin **Kamera** (untuk pemindai barcode) dan **Bluetooth** (untuk printer thermal). Tidak ada izin penyimpanan luas karena impor/ekspor file menggunakan Storage Access Framework (`OpenDocument` & `CreateDocument`).

---

## Format Kolom Impor Excel / CSV

Saat mengimpor file `.xlsx`, `.xls`, atau `.csv`, kolom akan dideteksi otomatis berdasarkan nama header (seperti *Barcode*, *Nama Barang*, *Harga Jual*, *Harga Modal*, *Stok*, *Kategori*, *Satuan*). Anda juga dapat menyesuaikan pemetaan kolom secara manual di dalam aplikasi sebelum menyimpan.

---

## Kontribusi

Kontribusi sangat terbuka untuk pengembangan **KasirKu**. Silakan baca [CONTRIBUTING.md](CONTRIBUTING.md) untuk panduan pengiriman perubahan.

---

## Lisensi

Proyek ini dirilis di bawah lisensi **MIT**. Lihat file [LICENSE](LICENSE) untuk informasi selengkapnya.
