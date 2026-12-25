# Referensi aksi

Halo menyediakan sembilan aksi yang bisa dipasang di 1–5 slot bubble. Menu **Aksi bubble** di Kustomisasi mengatur aksi mana yang terpasang dan urutannya.

## Ringkasan aksi

| Aksi | Fungsi | Syarat | Hasil |
| --- | --- | --- | --- |
| Screenshot | Mengambil tangkapan layar | Aksesibilitas Halo aktif, atau Mode root aktif | File di `Pictures/Halo` |
| Rekam layar | Merekam layar sebagai video | Izin overlay dan persetujuan rekam layar dari sistem | File MP4 di `Movies/Halo` |
| Rekam suara | Merekam audio dari mikrofon | Izin mikrofon saat pertama dipakai | File M4A di `Music/Halo` |
| Asisten | Membuka asisten suara perangkat | Aplikasi asisten default tersedia | Asisten terbuka |
| Volume sistem | Menampilkan panel volume Android | Tidak ada syarat tambahan | Panel volume sistem tampil |
| Kunci layar | Mengunci layar perangkat | Aksesibilitas Halo aktif, atau Mode root aktif | Layar terkunci |
| Senter | Menyalakan atau mematikan flash | Perangkat memiliki flash dan kamera tidak sedang dipakai | Flash menyala atau mati |
| Notifikasi | Membuka panel notifikasi | Aksesibilitas Halo aktif, atau Mode root aktif | Panel notifikasi terbuka |
| Buka aplikasi | Membuka aplikasi pilihan atau Halo | Aplikasi target terpasang dan memiliki launcher | Aplikasi target di latar depan |

## Perilaku detail

- **Screenshot:** dengan aksesibilitas Halo, Halo memakai aksesibilitas untuk mengambil gambar. Dengan Mode root, Halo menjalankan perintah `screencap` lewat shell root lalu menyimpan hasilnya lewat MediaStore. Di Android 9, izin penyimpanan lama diperlukan untuk menulis file.
- **Rekam layar:** Halo memakai foreground service bertipe `mediaProjection` dan meminta persetujuan sistem setiap kali rekaman dimulai. Video disimpan sebagai MP4. Tap garis merah di tepi layar untuk berhenti dan menyimpan.
- **Rekam suara:** Halo memakai foreground service bertipe `microphone` dan meminta izin `RECORD_AUDIO` saat pertama dibutuhkan, bukan saat onboarding. Audio disimpan sebagai M4A.
- **Volume sistem:** membuka panel volume bawaan Android. Aksi ini selalu memakai API standar, termasuk saat Mode root aktif.
- **Kunci layar dan Notifikasi:** memakai aksesibilitas Halo untuk menjalankan aksi global, atau shell root saat Mode root aktif. Kedua aksi sudah bisa dipilih tetapi belum diuji di perangkat fisik.
- **Asisten:** mengirim intent `ACTION_VOICE_COMMAND` ke asisten default. Jika tidak ada asisten yang menanggapi, Halo menampilkan pesan gagal.
- **Senter:** memakai `CameraManager.setTorchMode`. Jika kamera sedang dipakai aplikasi lain, Halo menampilkan pesan sibuk.
- **Buka aplikasi:** target disimpan terpisah dari slot aksi. Tanpa target, Halo membuka aplikasi Halo sendiri dengan label **Buka Halo**. Setelah target dipilih, label menjadi **Buka <nama aplikasi>** dan ikon mengikuti aplikasi tersebut.

## Mode root

Mode root hanya berlaku untuk **Screenshot**, **Kunci layar**, dan **Notifikasi**. Aksi lain selalu memakai API Android standar meskipun Mode root aktif.

Mode root nonaktif secara default. Saat diaktifkan, Halo meminta akses root lewat library libsu dan menyimpan status aktif hanya jika permintaan disetujui. Perintah root dibatasi pada daftar tetap untuk tiga aksi tersebut; perintah reboot dan force-stop hanya tersedia di kebijakan internal dan tidak dipakai oleh antarmuka.

## Rekaman dan status sibuk

- Hanya satu rekaman yang bisa berjalan dalam satu waktu.
- Saat merekam, bubble berubah menjadi garis merah di tepi layar, panel aksi terkunci, tarikan geser diabaikan, dan bubble tidak menyingkir.
- Mengetuk garis merah menghentikan rekaman dan menyimpan hasil. Menahan garis merah tetap membuka slider volume cepat.
- Mengetuk aksi rekaman yang sedang berjalan akan menghentikannya. Mengetuk jenis rekaman lain menampilkan pesan sibuk.
- Jika proses aplikasi berhenti saat merekam, state rekaman di memori ikut hilang; file yang belum selesai dibuang oleh layanan rekaman.

Kembali ke [panduan penggunaan](../panduan/penggunaan.md) atau [indeks dokumentasi](../README.md).
