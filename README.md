# CPNS AI

Aplikasi Android untuk latihan soal CPNS dengan kamera, unggah foto dari galeri, OCR, dan pembahasan berbantuan AI.

## Fitur
- Kategori SKD, TWK, TIU, TKP, dan SKB.
- Ambil foto menggunakan kamera perangkat atau pilih gambar dari galeri.
- OCR Google ML Kit; teks hasil pembacaan dapat diperiksa dan diedit.
- Analisis AI: jawaban, alasan, pembahasan opsi, dan tips belajar.
- GitHub Actions membangun APK debug otomatis pada push ke `main` atau melalui manual dispatch.

## Struktur
- `app/`: aplikasi Android Kotlin + Jetpack Compose.
- `backend/`: API Node.js untuk mengakses AI tanpa menyimpan API Key di APK.
- `.github/workflows/android-build.yml`: workflow build APK.

## Konfigurasi backend
1. Deploy folder `backend/` ke layanan hosting Node.js.
2. Atur `GEMINI_API_KEY` pada environment hosting. Opsional: `GEMINI_MODEL` (default `gemini-3.5-flash`) dan `PORT` (default `3000`).
3. Jalankan `npm install` dan `npm start`.
4. Ganti `BACKEND_URL` di `app/build.gradle.kts` dengan URL HTTPS backend yang aktif.

Jangan pernah commit API Key ke repository atau memasukkannya langsung ke APK.

## Build APK
Buka tab **Actions** di GitHub, pilih workflow **Android APK Build**, lalu unduh artifact **CPNS-AI-debug-APK** setelah proses build berhasil. Build juga dapat dijalankan melalui **Run workflow**.

Build lokal membutuhkan JDK 17 dan Gradle 8.9: `gradle assembleDebug`.

## Catatan
APK debug untuk pengujian. Sebelum rilis publik, siapkan signing key release, kebijakan privasi, pembatasan request backend, dan pengujian perangkat nyata. Versi awal memakai aplikasi kamera sistem; foto dan hasil OCR dapat diedit sebelum dianalisis.
