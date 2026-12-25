# Panduan penggunaan

Panduan ini menjelaskan cara memakai Halo 1.0.0 di Android 9 ke atas.

## Izin dan aktivasi

1. Buka aplikasi Halo.
2. Ketuk **Buka pengaturan izin**, aktifkan **Tampil di atas aplikasi lain** untuk Halo, lalu kembali ke Halo.
3. Ketuk **Aktifkan Halo**. Bubble akan muncul di tepi layar dan status berubah menjadi **Aktif**.

Halo tidak meminta izin notifikasi saat onboarding. Di Android 13 ke atas, notifikasi layanan mati secara default dan Halo tetap berjalan. Lihat [Notifikasi layanan](#notifikasi-layanan).

## Gesture bubble

| Gesture | Hasil |
| --- | --- |
| Ketuk bubble | Membuka ikon aksi di sekitar bubble. Ketuk lagi untuk menutup. |
| Tahan 400 ms | Membuka slider volume cepat. Geser atas atau bawah untuk mengubah volume, lalu lepas untuk menutup. |
| Geser bubble | Memindahkan posisi bubble; saat dilepas, bubble menempel ke tepi kiri atau kanan terdekat. |
| Ketuk di luar, bubble, atau Kembali | Menutup panel aksi yang sedang terbuka. |

Saat bubble diam, Halo meredupkan bubble setelah 1,5 detik sesuai pengaturan **Redup saat diam**, lalu menyingirkannya menjadi garis kecil di tepi layar setelah 3 detik. Ketuk garis tersebut untuk menampilkan bubble lagi; ketukan berikutnya baru membuka panel aksi.

Setiap langkah volume mengubah 16 dp gerakan jari. Slider volume cepat tetap bisa dipakai saat Halo sedang merekam.

## Aksi bubble

Bawaan Halo memasang lima aksi: **Screenshot**, **Rekam layar**, **Rekam suara**, **Asisten**, dan **Volume sistem**. Aksi lain yang bisa dipilih adalah **Kunci layar**, **Senter**, **Notifikasi**, dan **Buka aplikasi**.

Menyentuh ikon aksi langsung menjalankan aksinya. Beberapa aksi membutuhkan izin tambahan atau aksesibilitas; rincian syarat dan lokasi simpan ada di [referensi aksi](../referensi/aksi.md).

## Rekaman

### Rekam layar

1. Ketuk bubble, lalu ketuk **Rekam layar**.
2. Setujui dialog izin rekam layar dari Android.
3. Selama merekam, bubble berubah menjadi garis merah di tepi layar dan panel aksi dikunci.
4. Ketuk garis merah untuk berhenti dan menyimpan rekaman.

Hasil disimpan di `Movies/Halo`.

### Rekam suara

1. Ketuk bubble, lalu ketuk **Rekam suara**.
2. Setujui permintaan izin mikrofon.
3. Selama merekam, bubble menjadi garis merah di tepi layar dan panel aksi dikunci.
4. Ketuk garis merah untuk berhenti dan menyimpan rekaman.

Hasil disimpan di `Music/Halo`. Hanya satu rekaman yang bisa berjalan dalam satu waktu. Memilih aksi rekaman lain saat merekam akan menampilkan pesan sibuk; memilih aksi yang sama akan menghentikan rekaman.

Rekaman juga bisa dihentikan dari layar utama Halo atau dari tombol **Hentikan rekaman** di notifikasi rekaman.

## Kustomisasi

Bagian **Kustomisasi** muncul setelah izin overlay diberikan atau saat Halo aktif.

- **Redup saat diam:** slider 15–100%, default 35%. Nilai 100% membuat bubble tidak meredup, tetapi bubble tetap menyingkir ke garis tepi setelah 3 detik.
- **Aksi bubble:** Halo memasang 1–5 aksi unik. Gunakan tombol panah untuk mengubah urutan, tombol silang untuk melepas aksi, dan **Tambah aksi** untuk menambah aksi baru. Aksi terakhir tidak dapat dilepas.
- **Kembalikan default:** muncul saat susunan aksi berbeda dari bawaan dan mengembalikan lima aksi default.
- **Buka aplikasi:** saat aksi ini ditambahkan, dialog **Pilih aplikasi** terbuka otomatis. Cari aplikasi lewat kolom pencarian, lalu pilih salah satu. Setelah terpasang, ketuk judul barisnya untuk mengganti aplikasi target.

Semua perubahan langsung berlaku pada bubble yang sedang berjalan dan tersimpan otomatis di perangkat.

## Mulai saat boot

Aktifkan sakelar **Mulai saat boot** agar Halo menyalakan bubble otomatis setelah perangkat selesai boot. Opsi ini nonaktif secara default dan hanya berjalan jika izin overlay masih diberikan serta perangkat didukung. Halo tidak perlu aktif sebelum reboot; sakelar ini berdiri sendiri, bukan pemulihan status terakhir.

## Notifikasi layanan

Android mewajibkan notifikasi untuk layanan foreground. Perilaku di tiap versi Android:

- **Android 13 ke atas:** Halo tidak meminta izin notifikasi. Setelah instalasi baru, notifikasi layanan mati dan tidak tampil di panel notifikasi; Halo tetap berjalan. Pengguna bisa menyalakannya lewat pengaturan notifikasi aplikasi.
- **Android 9–12:** notifikasi layanan tampil selama Halo berjalan. Kartu **Notifikasi layanan** menampilkan **Tampil** dan tombol **Atur** membuka pengaturan notifikasi aplikasi. Matikan seluruh notifikasi atau kanal **Bubble aktif**; Halo tetap berjalan dan kartu berubah menjadi **Mati**.

Notifikasi sistem **Halo is displaying over other apps** tetap muncul saat izin overlay aktif; Halo tidak bisa menyembunyikannya.

## Menghentikan Halo

Buka aplikasi Halo lalu ketuk **Matikan Halo**. Bubble, layanan, dan notifikasi layanan akan berhenti. Rekaman yang sedang berjalan bisa dihentikan dari tombol **Hentikan rekaman** di layar utama.

Di Android standar, menggeser kartu Halo dari daftar aplikasi terbaru tidak menghentikan Halo. Di MIUI/HyperOS, tombol **X** atau **Bersihkan semua** di daftar aplikasi terbaru menghentikan paksa aplikasi, dan menggeser kartu juga bisa menghentikannya tergantung versi. Agar Halo tetap berjalan, kunci kartu Halo di daftar aplikasi terbaru (tekan lama kartu, lalu pilih ikon kunci) dan aktifkan **Autostart** di pengaturan aplikasi. Jika Halo sudah hilang, buka Halo lalu ketuk **Aktifkan Halo** lagi.

Jika ada kendala, lihat [mengatasi masalah](mengatasi-masalah.md).
