# Verifikasi

Halaman ini merangkum bukti pengujian dan pengukuran untuk rilis 1.0.0.

## Hasil build dan tes

| Pemeriksaan | Hasil |
| --- | --- |
| Unit test (`:app:testDebugUnitTest`) | 96 tes lulus, 0 gagal |
| Lint (`:app:lintRelease`) | 0 error, 11 peringatan non-blocking |
| Release build (`:app:assembleRelease`) | Sukses, R8 minify + shrink resources, APK ±2,7 MB |
| Metadata APK | `me.yoganata.halo`, versionName `1.0.0`, versionCode 5, minSdk 28, targetSdk 37 |

Peringatan lint berasal dari pemeriksaan yang disengaja atau tidak memblokir: akses internal API untuk info perangkat, pemanggilan `getIdentifier` untuk batas tampilan, pemformatan string jamak, dan saran pembaruan versi Gradle/plugin.

## Pengujian perangkat

### BrowserStack

- **Google Pixel 7, Android 13 (API 33):** instalasi baru, onboarding, izin overlay, aktivasi, layanan foreground `specialUse`, notifikasi default mati, pemilih aplikasi, peluncuran pintasan, geser hapus notifikasi.
- **Google Pixel 8, Android 14 (API 34):** instalasi baru, aktivasi, notifikasi default mati, pemilih aplikasi dengan ikon, pemilihan Settings.
- **Google Pixel 9, Android 15 (API 35):** aktivasi, layanan `specialUse`, notifikasi default mati, pemilih aplikasi, peluncuran Calculator.
- **Google Pixel 9, Android 17 (API 37):** instalasi baru target 37, aktivasi berhasil, notifikasi default mati, pemilih aplikasi, peluncuran Calculator.
- **Google Pixel 7, Android 13 (API 33), sesi dokumentasi 1.0.0:** onboarding, izin overlay, aktivasi, bloom, slider volume, pemilih aplikasi, dan kustomisasi; sesi ditandai lulus lalu dihapus.

Semua tangkapan layar di [galeri](../galeri.md) berasal dari sesi BrowserStack terakhir tersebut.

### Perangkat fisik Android 11 (API 30)

Verifikasi perangkat fisik mencakup aktivasi, bubble, bloom 1–5 aksi, penutupan lewat tap luar/bubble/Back, tahan volume, geser dan snap ke tepi, redup dan garis tepi, rekaman layar dan suara dengan garis merah, Volume sistem, pintasan aplikasi Buka aplikasi, notifikasi yang dimatikan lewat pengaturan kanal, serta mulai saat boot dengan reboot nyata. Verifikasi ini dilakukan pada kode optimasi yang sama dengan 1.0.0; perbedaan build 1.0.0 hanya metadata versi dan konfigurasi signing.

### Bukti optimasi resource saat idle

Diukur pada perangkat fisik Android 11 (API 30) dengan APK release minified setelah data dibersihkan dan hanya layanan bubble yang berjalan. Dua jalur diukur: layanan dinyalakan lewat UI aplikasi dan layanan dinyalakan langsung tanpa Activity.

| Metrik idle | Sebelum optimasi | Sesudah optimasi |
| --- | --- | --- |
| Views / ViewRootImpl | 5 / 2 | 3 / 2 |
| Surface overlay aktif | 2 | 1 (window bloom 1×1 tanpa surface) |
| Thread proses | 19 (lewat UI) / 18 (langsung) | 16 / 16 |
| Private Dirty RAM | 16,3 MB / 15,9 MB | 13,7 MB / 10,8–13,5 MB |
| Native Heap | 7,5 MB / 7,2 MB | 7,5 MB / 6,0 MB |
| CPU idle 30 detik | 4 / 0 ticks | 2 / 0 ticks |
| Katalog aplikasi saat Activity resume | Setiap resume | Hanya saat pemilih dibuka |
| Receiver volume | Hingga 2 | 1 aliran dibagikan |

Total PSS tidak dipakai sebagai pembanding utama karena halaman file dan library yang bisa direklaim memengaruhi nilainya; gunakan Private Dirty, jumlah view/surface, thread, dan ticks CPU.

Perubahan utama optimasi:

- Window bloom idle tidak memiliki `ComposeView` maupun surface; komposisi dibuat saat disentuh atau dibuka dan dilepas 5 detik setelah ditutup.
- Path overlay layanan tidak memuat Material3 atau tema aplikasi.
- `AppContainer` dan `ActionCoordinator` membuat kamera, root shell, MediaStore, katalog aplikasi, dan dependensi lain saat pertama dipakai.
- Satu receiver volume dibagikan antara UI dan layanan; animasi volume di bubble idle tidak berjalan.
- Katalog aplikasi untuk pemilih dimuat saat dialog dibuka, bukan setiap Activity resume.
- Initializer startup `ProfileInstaller` dan `EmojiCompat` dihapus karena tidak dipakai.

## Batasan pengujian

Perangkat yang belum tercakup dan fitur yang belum diverifikasi di perangkat fisik dirinci di [kompatibilitas](../referensi/kompatibilitas.md). Ringkasnya: reboot nyata hanya di API 30, aksi Kunci layar dan Notifikasi belum diuji di perangkat, TalkBack fisik belum diuji, rekaman di API 33–37 belum diuji, dan mode root baru diuji dengan ReSukiSU.

Kembali ke [indeks dokumentasi](../README.md).
