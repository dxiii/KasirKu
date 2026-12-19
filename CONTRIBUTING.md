# Panduan Kontribusi

Terima kasih telah tertarik berkontribusi pada **KasirKu**!

## Cara Berkontribusi

1. **Fork** repositori ini ke akun GitHub Anda.
2. Buat branch baru untuk fitur atau perbaikan bug:
   ```bash
   git checkout -b fitur/nama-fitur
   ```
3. Lakukan perubahan dengan tetap menjaga gaya kode Kotlin dan Material Design 3 yang konsisten.
4. Pastikan semua unit test lolos sebelum melakukan commit:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
5. Commit perubahan dengan pesan yang jelas:
   ```bash
   git commit -m "feat: deskripsi singkat perubahan"
   ```
6. Push ke branch Anda dan buka **Pull Request**.

## Melaporkan Bug atau Mengusulkan Fitur

Silakan buka **Issue** di GitHub dengan menyertakan:
- Deskripsi masalah atau fitur yang diusulkan.
- Langkah untuk mereproduksi bug (jika ada).
- Versi Android dan jenis perangkat / printer Bluetooth yang digunakan (bila relevan).
