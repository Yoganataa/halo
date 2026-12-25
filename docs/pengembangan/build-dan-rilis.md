# Build dan rilis

## Prasyarat

- JDK 17 atau lebih baru.
- Android SDK Platform 37 dan Build Tools 37.0.0.
- `ANDROID_HOME` atau `ANDROID_SDK_ROOT` mengarah ke SDK Android, atau buat `local.properties` berisi `sdk.dir=...` (file ini di-ignore).
- Gradle wrapper sudah disertakan; gunakan `./gradlew` dan jangan mengandalkan Gradle sistem.

Konfigurasi proyek: Gradle 9.7.0, Android Gradle Plugin 9.5.3, Kotlin 2.4.21, Compose BOM 2026.12.00, Java 17, `minSdk 28`, `compileSdk 37`, `targetSdk 37`.

## Perintah

```bash
# Build debug dan pasang ke perangkat
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Unit test JVM
./gradlew :app:testDebugUnitTest

# Lint varian release
./gradlew :app:lintRelease

# Build release minified + shrink resources
./gradlew :app:assembleRelease
```

Laporan unit test ada di `app/build/reports/tests/testDebugUnitTest/`, laporan lint di `app/build/reports/lint-results-release.html`, dan APK di `app/build/outputs/apk/release/`.

## Signing release

Tanpa konfigurasi signing, `assembleRelease` menghasilkan APK unsigned `app-release-unsigned.apk`. Build release hanya ditandatangani jika salah satu sumber berikut tersedia:

### Environment variable

```bash
KEYSTORE_PATH=/path/ke/di/halo-release.jks \
STORE_PASSWORD='...' \
KEY_PASSWORD='...' \
KEY_ALIAS=upload \
./gradlew :app:assembleRelease
```

### File lokal `keystore.properties`

Buat file `keystore.properties` di root proyek (sudah masuk `.gitignore`):

```properties
storeFile=/path/ke/di/halo-release.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Environment variable menimpa nilai dari `keystore.properties`. Jika `KEY_ALIAS` tidak diisi, alias default adalah `upload`. Path relatif diselesaikan dari root proyek. Dengan signing aktif, output berada di `app/build/outputs/apk/release/app-release.apk`.

Verifikasi signature:

```bash
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

Jangan pernah commit keystore, `keystore.properties`, atau kata sandinya. Simpan cadangan keystore di tempat aman; keystore yang hilang tidak bisa dipakai lagi untuk memperbarui aplikasi yang sudah terpasang.

## Versi dan rilis

- Versi saat ini: `versionName = "1.0.0"`, `versionCode = 5` di `app/build.gradle.kts`.
- Naikkan `versionCode` (dan `versionName` sesuai Semantic Versioning) sebelum merilis build baru. `versionCode` harus selalu naik agar pembaruan bisa dipasang.
- Perbarui [CHANGELOG](../../CHANGELOG.md) untuk perubahan yang terlihat pengguna.
- Build rilis harus memakai keystore produksi, bukan debug keystore. APK debug-signed hanya untuk pengujian dan tidak boleh dipublikasikan.
- Rilis APK dipublikasikan lewat GitHub Releases repo ini dengan tag SemVer (misalnya `v1.0.0`) dan aset bernama `halo.apk`. URL unduhan di [README](../../README.md) memakai `https://github.com/Yoganataa/halo/releases/latest/download/halo.apk`; `versionCode` tetap harus naik di setiap rilis meskipun nama asetnya sama.

## Kebersihan repo Git

`.gitignore` mencakup artefak Gradle/build (`build/`, `.gradle/`, `.kotlin/`), konfigurasi lokal (`local.properties`, `keystore.properties`), kunci (`*.jks`, `*.keystore`, `*.p12`), hasil build (`*.apk`, `*.aab`, `*.idsig`, mapping), IDE/OS, log, file `.env`, dan catatan internal `AGENTS.md`.

Aturan penting:

- Periksa `git status` dan `git diff --cached` sebelum commit; jangan gunakan `git add .` secara buta.
- File yang sudah terlanjur dilacak tetap perlu `git rm --cached <file>` meskipun sudah masuk `.gitignore`.
- Jika kredensial pernah ter-commit, cabut dan rotasi kredensial lebih dulu. Setelah itu bersihkan riwayat dengan `git filter-repo` (versi 2.47+) atau BFG, lalu force-push ke remote. Semua clone dan PR lama perlu diperbarui karena hash commit berubah. Panduan resmi: [Removing sensitive data from a repository](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository).

Contoh pembersihan riwayat setelah rotasi kredensial (jalankan di clone terpisah dan berkoordinasi dengan kontributor):

```bash
git filter-repo --sensitive-data-removal --invert-paths --path path/ke/file
git push --force --mirror origin
```

Kembali ke [indeks dokumentasi](../README.md).
