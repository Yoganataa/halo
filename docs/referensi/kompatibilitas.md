# Kompatibilitas

Halo 1.0.0 mendukung Android 9 (API 28) sampai Android 17 (API 37). Aplikasi memakai `minSdk 28`, `compileSdk 37`, dan `targetSdk 37`.

## Perangkat yang sudah diuji

| Lingkungan | Android / API | Cakupan verifikasi |
| --- | --- | --- |
| Perangkat fisik (LineageOS) | Android 11 / API 30 | Aktivasi, bubble, bloom 1–5 aksi, dismiss di luar/bubble/Back, tahan volume, geser dan snap, redup dan garis tepi, rekaman layar dan suara dengan garis merah, Volume sistem, pintasan aplikasi, mulai saat boot setelah reboot nyata, notifikasi dimatikan lewat kanal. |
| BrowserStack Google Pixel 7 | Android 13 / API 33 | Instalasi baru, onboarding satu langkah tanpa prompt notifikasi, izin overlay, aktivasi, layanan foreground `specialUse`, notifikasi layanan tersembunyi secara default, pemilih aplikasi, peluncuran pintasan, geser matikan notifikasi. |
| BrowserStack Google Pixel 8 | Android 14 / API 34 | Instalasi baru, aktivasi, notifikasi default mati, pemilih aplikasi dengan ikon, pemilihan pintasan Settings. |
| BrowserStack Google Pixel 9 | Android 15 / API 35 | Aktivasi dengan layanan foreground `specialUse`, notifikasi default mati, pemilih aplikasi, peluncuran pintasan Calculator. |
| BrowserStack Google Pixel 9 | Android 17 / API 37 | Instalasi baru dengan target 37, aktivasi tanpa kegagalan FGS, notifikasi default mati, pemilih aplikasi, peluncuran pintasan Calculator. |
| BrowserStack Google Pixel 7 | Android 13 / API 33 | Sesi tangkapan layar dokumentasi 1.0.0: onboarding, izin overlay, aktivasi, bloom, slider volume, pemilih aplikasi, dan kustomisasi. |

Unit test JVM mencakup kebijakan domain: gesture, geometri bubble dan bloom, kebijakan aksi, perizinan root, onboarding, dukungan perangkat, kebijakan boot, volume, dan reproduksi status bubble. Hasil terbaru: **96 tes lulus**, lint **0 error** dan 11 peringatan non-blocking.

## Batasan yang diketahui

- **Daftar aplikasi terbaru:** di Android standar (diuji di LineageOS), menggeser kartu Halo saja tidak menghentikan Halo. Di MIUI/HyperOS, tombol **X** atau **Bersihkan semua** menghentikan paksa aplikasi, termasuk layanan foreground; menggeser kartu juga bisa menghentikannya tergantung versi. Kunci kartu Halo di daftar aplikasi terbaru dan aktifkan **Autostart** agar Halo tidak ikut dibersihkan. Perilaku ini berasal dari sistem, bukan dari Halo.
- **Mulai saat boot:** sudah diuji dengan reboot nyata di Android 11 (API 30). Di Android 13–17 perilaku boot belum diuji dengan reboot nyata karena BrowserStack tidak menyediakan reboot atau shell; jalur ini hanya diverifikasi lewat dokumentasi Android dan pengujian manual layanan.
- **Kunci layar dan Notifikasi:** sudah diimplementasikan dan bisa dipilih, tetapi belum diuji di perangkat fisik.
- **TalkBack:** label aksesibilitas sudah tersedia, tetapi navigasi TalkBack fisik belum diuji.
- **Rekaman di Android 13 ke atas:** BrowserStack tidak dipakai untuk menguji aksi rekaman, batasan foreground service mikrofon, atau preflight `control_audio` Android 17. Rekaman terverifikasi di perangkat fisik Android 11.
- **Android 9–10:** jalur penyimpanan lama API 28 dan perilaku MediaProjection API 29 belum diuji di perangkat fisik.
- **Mode root:** baru diuji dengan ReSukiSU; Magisk dan KernelSU varian lain belum diuji.
- **Notifikasi Android 13 ke atas:** menyalakan notifikasi saat Halo sudah aktif baru menampilkan notifikasi layanan setelah Halo dihentikan dan diaktifkan ulang. Menghapus notifikasi dengan geser tidak mengubah kartu status menjadi **Mati** karena Android tidak menyediakan API untuk mendeteksinya.
- **Notifikasi sistem:** di Android 13–15, Android tetap menampilkan notifikasi sistem **Halo is displaying over other apps** selama izin overlay aktif. Di Android 9–12 notifikasi layanan foreground bisa dimatikan lewat pengaturan notifikasi; Halo tidak dapat menyembunyikannya secara programatik.
- **HarmonyOS 5 ke atas:** tidak didukung. Halo menampilkan layar **Perangkat belum didukung**.

Detail bukti dan pengukuran performa ada di [verifikasi](../pengembangan/verifikasi.md).

Kembali ke [indeks dokumentasi](../README.md).
