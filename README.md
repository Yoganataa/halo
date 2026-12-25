# Halo

Bubble mengambang untuk aksi cepat di Android. Ketuk bubble untuk membuka hingga lima aksi, tahan 400 ms untuk slider volume, atau geser bubble ke tepi layar. Tanpa internet dan tanpa pelacakan.

<p align="center">
  <img src="docs/assets/screenshots/03-aktif.webp" alt="Layar utama Halo saat bubble aktif" width="240">
  <img src="docs/assets/screenshots/04-bloom.webp" alt="Lima aksi cepat terbuka di sekitar bubble Halo" width="240">
  <img src="docs/assets/screenshots/05-volume.webp" alt="Slider volume cepat Halo terbuka saat bubble ditahan" width="240">
</p>

## Fitur

- **Aksi cepat 1–5 slot:** Screenshot, Rekam layar, Rekam suara, Asisten, Volume sistem, Kunci layar, Senter, Notifikasi, dan Buka aplikasi.
- **Gesture:** ketuk untuk membuka aksi, tahan 400 ms untuk volume, geser untuk pindah tepi.
- **Otomatis ringkas:** bubble meredup setelah 1,5 detik dan menyingkir ke garis tepi setelah 3 detik.
- **Kustomisasi:** atur komposisi dan urutan aksi serta persentase redup; perubahan langsung tersimpan.
- **Mode root opsional:** Screenshot, Kunci layar, dan Panel notifikasi tanpa aksesibilitas.
- **Mulai saat boot opsional** dan target pintasan **Buka aplikasi** yang dapat dipilih.
- **Privasi:** tanpa izin `INTERNET`, tanpa analytics, tanpa backup; pengaturan hanya tersimpan di perangkat.

## Unduh

[Unduh APK Halo 1.0.0](https://github.com/Yoganataa/halo/releases/latest/download/halo.apk)

- Minimal Android 9 (API 28), target Android 17 (API 37).
- Tidak membutuhkan root atau aksesibilitas untuk fitur dasar; keduanya opsional.
- Tangkapan layar di [galeri](docs/galeri.md) diambil dari BrowserStack.

## Mulai cepat

1. Buka Halo, lalu ikuti langkah izin **Tampil di atas aplikasi lain**.
2. Ketuk **Aktifkan Halo**.
3. Ketuk bubble untuk membuka aksi, tahan 400 ms untuk volume, atau geser untuk pindah tepi.

Panduan lengkap ada di [penggunaan](docs/panduan/penggunaan.md) dan [mengatasi masalah](docs/panduan/mengatasi-masalah.md).

## Dokumentasi

Mulai dari [indeks dokumentasi](docs/README.md).

| Bagian | Isi |
| --- | --- |
| [Panduan penggunaan](docs/panduan/penggunaan.md) | Izin, gesture, aksi, rekaman, kustomisasi, boot, dan notifikasi |
| [Mengatasi masalah](docs/panduan/mengatasi-masalah.md) | Pesan error umum dan tindakannya |
| [Referensi aksi](docs/referensi/aksi.md) | Perilaku dan syarat setiap aksi |
| [Izin dan data](docs/referensi/izin-dan-data.md) | Permission, aksesibilitas, root, dan lokasi file |
| [Kompatibilitas](docs/referensi/kompatibilitas.md) | Perangkat teruji dan batasan yang diketahui |
| [Arsitektur](docs/pengembangan/arsitektur.md) | Susunan kode dan alur utama |
| [Build dan rilis](docs/pengembangan/build-dan-rilis.md) | Prasyarat build, signing, dan rilis |
| [Verifikasi](docs/pengembangan/verifikasi.md) | Hasil tes, matriks perangkat, dan performa |
| [Panduan dokumentasi](docs/pengembangan/dokumentasi.md) | Aturan Markdown dan navigasi docs |
| [Galeri](docs/galeri.md) | Semua tangkapan layar BrowserStack |
| [Riwayat perubahan](CHANGELOG.md) | Catatan rilis |

## Pengembangan

Butuh JDK 17+ dan Android SDK 37.

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

Detail ada di [build dan rilis](docs/pengembangan/build-dan-rilis.md) serta [verifikasi](docs/pengembangan/verifikasi.md).

## Privasi

Halo tidak meminta izin `INTERNET`. Pengaturan disimpan lokal dengan DataStore, dan file hasil aksi disimpan ke MediaStore di perangkat. Detailnya ada di [izin dan data](docs/referensi/izin-dan-data.md).

## Lisensi

Halo tersedia di bawah [MIT License](LICENSE).
