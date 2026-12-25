# Changelog

Semua perubahan penting Halo dicatat di file ini. Format mengikuti [Keep a Changelog](https://keepachangelog.com/id/1.1.0/) dan versi mengikuti [Semantic Versioning](https://semver.org/lang/id/).

## [1.0.0] - 2026-12-25

Rilis stabil pertama.

### Ditambahkan

- Bubble mengambang 50 dp dengan aksi cepat 1–5 slot di sekitar bubble.
- Gesture ketuk untuk aksi, tahan 400 ms untuk slider volume cepat, dan geser untuk pindah tepi.
- Sembilan aksi: Screenshot, Rekam layar, Rekam suara, Asisten, Volume sistem, Kunci layar, Senter, Notifikasi, dan Buka aplikasi.
- Mode root opsional untuk Screenshot, Kunci layar, dan Panel notifikasi.
- Rekaman layar dan suara dengan penghentian lewat garis merah di tepi layar.
- Kustomisasi urutan aksi dan persentase redup saat diam.
- Mulai otomatis saat boot (opsional) dan pemilih aplikasi untuk pintasan Buka aplikasi.
- Dokumentasi pengguna, referensi, pengembangan, dan galeri tangkapan layar BrowserStack.
- Konfigurasi signing rilis lewat environment variable atau `keystore.properties` lokal.

### Diubah

- Optimasi konsumsi resource saat idle: komposisi overlay dibuat malas, receiver volume dibagi, dependensi dibuat saat dipakai, dan animasi volume idle dihapus.
- Build rilis memakai R8 minify dan shrink resources.

### Catatan

- Tanpa izin `INTERNET`, analytics, atau backup otomatis.
- Batasan perangkat dan fitur yang belum diverifikasi ada di [kompatibilitas](docs/referensi/kompatibilitas.md).
