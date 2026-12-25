# Arsitektur

Halo adalah aplikasi Android satu modul (`:app`) dengan paket `me.yoganata.halo`. Stack: Kotlin, Jetpack Compose, Material 3 Expressive, DataStore, Coroutines/StateFlow, dan libsu untuk akses root opsional. Tidak ada Hilt, networking, analytics, atau layanan cloud.

## Susunan paket

```text
app/src/main/java/me/yoganata/halo/
├── HaloApplication.kt          Application; membuat AppContainer secara lazy
├── di/AppContainer.kt          dependency manual, provider lazy, applicationScope
├── domain/
│   ├── action/                 ActionPolicy, RootCommandPolicy, model aksi
│   ├── bloom/                  BloomActionPolicy, BloomGeometry, BloomModels
│   ├── boot/                   BootStartPolicy
│   ├── bubble/                 BubbleGeometry
│   ├── device/                 DeviceSupportPolicy
│   ├── gesture/                BubbleGestureMachine (state machine murni)
│   ├── model/                  BubbleModels, BubbleStatus, VolumeLevel, LaunchableApp
│   ├── onboarding/             OnboardingPolicy
│   ├── volume/                 AudioHardeningPolicy, kontrak VolumeController
│   └── repository/             kontrak Settings/BubbleStatus/Recording
├── data/
│   ├── settings/               DataStoreSettingsRepository, HaloDataStore
│   ├── volume/                 AndroidVolumeController
│   ├── action/                 AndroidTorchController
│   ├── apps/                   AndroidAppCatalog
│   ├── media/                  AndroidMediaStore
│   ├── root/                   LibsuRootShell
│   ├── device/                 AndroidDeviceInfo
│   └── runtime/                status bubble dan rekaman di memori proses
├── service/
│   ├── VolumeBubbleService.kt  layanan foreground specialUse pemilik overlay
│   ├── OverlayBubbleHost.kt    window bubble dan gesture
│   ├── OverlayBloomHost.kt     window panel aksi dan rail volume
│   ├── HaloRecordingService.kt layanan rekaman layar/suara
│   ├── HaloAccessibilityService.kt aksi global opsional
│   ├── BootReceiver.kt         mulai saat boot
│   ├── HaloNotifier.kt         kanal dan notifikasi
│   └── action/ActionCoordinator.kt pelaksana aksi dan alur izin
└── ui/
    ├── MainActivity.kt, HaloHomeScreen.kt, CustomizeSection.kt
    ├── HaloViewModel.kt, HaloUiState.kt
    ├── AppShortcut.kt, AppIcon.kt
    ├── ui/theme/HaloTheme.kt
    ├── bubble/BubbleGlyph.kt
    ├── bloom/BloomOverlayContent.kt
    └── action/ActionProxyActivity.kt
```

`domain/` tidak mengimpor API Android sehingga seluruh kebijakan bisa diuji di JVM. `data/` membungkus API Android; `service/` mengorkestrasi layanan dan overlay; `ui/` berisi layar aplikasi, ikon, dan konten Compose overlay.

## Alur layanan bubble

1. `MainActivity` atau `BootReceiver` meminta `BubbleServiceController` menyalakan `VolumeBubbleService`.
2. Layanan membuat `HaloNotifier`, memastikan kanal notifikasi ada, dan mulai sebagai foreground `specialUse`.
3. `VolumeBubbleService` mengumpulkan `HaloSettings` dari DataStore. Saat daftar aksi atau posisi berubah, layanan mendorong perubahan ke `OverlayBubbleHost` tanpa restart.
4. `OverlayBubbleHost` memiliki window bubble di atas window bloom. `OverlayBloomHost` dikelola oleh host yang sama untuk panel aksi dan rail volume.
5. Gesture bubble dihitung oleh `BubbleGestureMachine` murni: tap, tahan 400 ms, drag, volume step, dan cancel. Efeknya diterjemahkan host menjadi perubahan window dan pemanggilan `BubbleAction.perform()`.
6. `ActionCoordinator` memilih backend aksi (aksesibilitas, root, atau API standar) dan membuka `ActionProxyActivity` transparan jika perlu izin atau persetujuan sistem.

## Window overlay dan Compose

- Overlay memakai `WindowManager` langsung dengan dua window: bloom di bawah, bubble di atas.
- Saat idle, window bloom hanya berukuran 1×1, `View.INVISIBLE`, non-fokusable, non-touchable, tanpa `ComposeView` dan tanpa surface. `OverlayBloomHost` membuat komposisi Compose saat bubble mulai disentuh (`warmUp()`) atau saat panel pertama kali dibuka, lalu melepasnya 5 detik setelah panel disembunyikan.
- Window bloom saat panel terbuka menjadi full-screen, fokusable dan touchable untuk menangkap tap di luar panel; tombol Back ditangani secara native. Saat rail volume terbuka, window dibatasi di sekitar rail dan tidak menangkap sentuhan.
- Path overlay tidak memakai `HaloTheme`, Material3 `Text`, atau Material3 `Icon`; teks dan ikon panel memakai `BasicText` dan foundation `Image`. Ini mengurangi beban layanan yang selalu berjalan.
- Bubble adalah lingkaran 50 dp bergaya Quick Ball dengan glyph vektor sendiri. Saat diam, bubble meredup setelah 1,5 detik dan menyingkir menjadi garis 48 dp di tepi setelah 3 detik. Saat merekam, bubble diganti garis lengkung merah di tepi layar; panel aksi terkunci, volume tetap bisa ditahan.

## State, data, dan izin

- Pengaturan persisten disimpan di DataStore: urutan aksi, target aplikasi, redup, posisi bubble, mode root, dan sakelar boot.
- Status bubble dan rekaman yang berumur pendek disimpan di repositori in-memory; `bubbleWasActive` yang persisten dipakai untuk mendeteksi layanan yang dihentikan sistem.
- `AndroidVolumeController` membagikan satu aliran receiver volume lintas UI dan layanan lewat `shareIn` di `applicationScope`; receiver terdaftar hanya saat ada kolektor.
- Resolusi ikon dan nama aplikasi untuk pintasan dibatasi dengan `LruCache` 4 entri dan hanya dilakukan saat aksi **Buka aplikasi** terpasang atau panel bloom terlihat.
- `ActionProxyActivity` adalah satu-satunya pintu untuk alur izin runtime, persetujuan MediaProjection, dan panduan aksesibilitas. Tiket sekali pakai berbasis UUID mencegah pembukaan alur ganda.
- Komponen yang diekspor: `MainActivity`, `BootReceiver` (hanya untuk `BOOT_COMPLETED`), dan `HaloAccessibilityService` (dilindungi `BIND_ACCESSIBILITY_SERVICE`). Layanan bubble, layanan rekaman, dan `ActionProxyActivity` tidak diekspor.

## Rekaman

`HaloRecordingService` adalah foreground service bertipe `microphone|mediaProjection`. Rekaman layar memakai `MediaProjection` dan `MediaRecorder` H.264 MP4; rekaman suara memakai AAC M4A. Output ditulis lewat `AndroidMediaStore` ke `Movies/Halo` atau `Music/Halo`. Layanan memakai `START_NOT_STICKY`; kegagalan membuang file sementara dan memunculkan notifikasi peringatan. Hanya satu sesi rekaman yang boleh aktif.

## Keputusan desain yang relevan

- **Tanpa brand assets:** geometri dan gaya Quick Ball diambil dari pengamatan dan dekompilasi untuk referensi desain, tetapi semua vektor dan warna Halo buatan sendiri; tidak ada bitmap atau kode Xiaomi yang ikut dibundel.
- **Tanpa jaringan:** tidak ada izin `INTERNET`, tidak ada analytics, dan tidak ada backup otomatis. Semua data tetap di perangkat.
- **Root opsional:** hanya tiga aksi yang memakai root, dengan daftar perintah tetap. Aksi lain selalu memakai API Android standar.
- **Mulai saat boot opsional:** memakai `BOOT_COMPLETED` dan hanya menyalakan layanan bila pengguna mengaktifkannya, izin overlay ada, dan perangkat didukung.
- **Notifikasi hemat:** Android 13 ke atas tidak pernah meminta izin notifikasi; notifikasi layanan dibuat non-ongoing agar bisa digeser di Android 13 ke atas.

Detail performa dan hasil pengujian ada di [verifikasi](verifikasi.md). Kembali ke [indeks dokumentasi](../README.md).
