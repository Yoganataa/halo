# Izin dan data

Halo dirancang tanpa koneksi jaringan. Aplikasi tidak mendeklarasikan izin `INTERNET`, tidak memakai analytics, tidak mengaktifkan backup, dan menolak lalu lintas plaintext (`usesCleartextTraffic=false`).

## Permission Android

| Permission atau komponen | Kapan dipakai | Fungsi |
| --- | --- | --- |
| `SYSTEM_ALERT_WINDOW` | Saat onboarding | Menampilkan bubble dan panel aksi di atas aplikasi lain. Diminta lewat pengaturan **Tampil di atas aplikasi lain**. |
| `FOREGROUND_SERVICE` dan `FOREGROUND_SERVICE_SPECIAL_USE` | Selama Halo aktif | Layanan foreground bertipe `specialUse` yang memiliki overlay bubble. |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Saat merekam layar | Layanan rekam layar berjalan di foreground. |
| `FOREGROUND_SERVICE_MICROPHONE` dan `RECORD_AUDIO` | Saat memilih Rekam suara | Merekam audio. `RECORD_AUDIO` diminta saat aksi pertama kali dipakai, bukan saat onboarding. |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Hanya Android 9 | Menyimpan screenshot atau rekaman lewat jalur penyimpanan lama. Android 10 ke atas memakai MediaStore. |
| `POST_NOTIFICATIONS` | Tidak pernah diminta lewat dialog | Dideklarasikan agar pengguna bisa menyalakan notifikasi layanan lewat pengaturan sistem. Di Android 13 ke atas default-nya mati. |
| `RECEIVE_BOOT_COMPLETED` | Hanya jika **Mulai saat boot** aktif | Menyalakan layanan bubble setelah boot. |
| `HaloAccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`) | Opsional, diaktifkan manual | Menjalankan Screenshot, Kunci layar, dan Panel notifikasi tanpa root. Tidak membaca isi layar, teks, atau input. |
| `<queries>` intent `MAIN`/`LAUNCHER` | Saat membuka pemilih aplikasi | Menampilkan daftar aplikasi yang punya launcher untuk aksi Buka aplikasi. Tidak memakai `QUERY_ALL_PACKAGES`. |
| Root lewat libsu | Opsional, hanya jika Mode root diaktifkan | Menjalankan perintah root tetap untuk Screenshot, Kunci layar, dan Panel notifikasi. |

Halo tidak mendeklarasikan izin kamera. Aksi Senter memakai flash lewat `CameraManager` tanpa perekaman gambar.

## Izin aksesibilitas

Layanan aksesibilitas Halo hanya menjalankan tiga aksi global: Screenshot, Kunci layar, dan Panel notifikasi. Halo tidak membaca isi layar, teks, atau input, dan tidak mengirim data ke mana pun. Pengguna dapat memakai Mode root sebagai alternatif untuk tiga aksi tersebut tanpa mengaktifkan aksesibilitas.

Teks yang tampil di pengaturan aksesibilitas Android menyatakan cakupan ini. Izin aksesibilitas tidak diminta saat onboarding; dialog penjelasan baru muncul saat pengguna memilih aksi yang membutuhkannya.

## Mode root

Mode root nonaktif secara default dan hanya memakai library libsu. Perintah yang diizinkan dikunci dalam kebijakan aplikasi: `screencap` ke cache lalu MediaStore, `input keyevent 223` untuk kunci layar, dan `cmd statusbar expand-notifications` untuk panel notifikasi. Argumen divalidasi sebelum dipakai. Tidak ada perintah bebas dari pengguna, dan perintah reboot atau force-stop tidak diekspos ke antarmuka.

## Data yang disimpan

Semua pengaturan disimpan lokal dengan DataStore Preferences dan tidak ikut backup (`allowBackup=false`):

- status Mode root dan permintaan root;
- sakelar **Mulai saat boot**;
- urutan dan pilihan aksi bubble;
- paket aplikasi target untuk **Buka aplikasi**;
- persentase **Redup saat diam**;
- posisi bubble (tepi dan posisi vertikal);
- penanda bubble terakhir aktif untuk mendeteksi layanan yang dihentikan sistem.

Menghapus data aplikasi atau meng-uninstall Halo akan menghapus pengaturan tersebut.

## File hasil aksi

| Hasil | Lokasi | Format |
| --- | --- | --- |
| Screenshot | `Pictures/Halo` | PNG |
| Rekam layar | `Movies/Halo` | MP4 |
| Rekam suara | `Music/Halo` | M4A |

Di Android 10 ke atas file ditulis lewat MediaStore dengan scoped storage. Di Android 9 Halo memakai penyimpanan lama dan meminta izin penyimpanan saat aksi pertama membutuhkannya.

## Notifikasi dan izin overlay sistem

- Android mewajibkan notifikasi untuk layanan foreground. Di Android 13 ke atas Halo tidak meminta izin notifikasi sehingga notifikasi layanan tidak tampil setelah instalasi baru; pengguna dapat menyalakannya di pengaturan notifikasi Halo.
- Di Android 9–12 notifikasi layanan tampil selama Halo berjalan. Pengguna bisa mematikannya lewat kartu **Notifikasi layanan** atau pengaturan notifikasi sistem tanpa menghentikan bubble.
- Notifikasi sistem **Halo is displaying over other apps** tetap dikelola Android selama izin overlay aktif dan tidak bisa disembunyikan oleh Halo.
- Kanal notifikasi Halo: **Bubble aktif** (layanan), **Peringatan Halo** (kegagalan volume atau rekaman), dan **Rekaman** (rekaman layar/suara).

Kembali ke [referensi aksi](aksi.md), [kompatibilitas](kompatibilitas.md), atau [indeks dokumentasi](../README.md).
