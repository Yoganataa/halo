# Panduan dokumentasi

Aturan ini dipakai untuk menulis dokumentasi Halo dan merangkum riset dari sumber primer.

## README dan navigasi

- README adalah halaman landing: apa itu Halo, fitur utama, cara mengunduh dan mulai, privasi, serta tautan ke dokumentasi. Detail panjang masuk ke `docs/`.
- GitHub menyarankan README memuat tujuan proyek, alasan berguna, cara mulai, bantuan, dan pengelola; konten README dipotong setelah 500 KiB.
- `docs/README.md` adalah indeks tunggal. Halaman dikelompokkan berdasarkan kebutuhan: memakai, referensi, pengembangan, dan galeri.
- Satu halaman punya satu fokus. Panduan menjawab "bagaimana cara", referensi menjawab "apa itu", dan penjelasan menjawab "mengapa". Pemisahan ini mengikuti model [Diátaxis](https://diataxis.fr/).

## Aturan Markdown

- Satu H1 di awal halaman; heading berikutnya naik satu level dan memakai sentence case.
- Tautan internal memakai jalur relatif terhadap file saat ini. Teks tautan harus deskriptif, bukan "klik di sini".
- Setiap gambar wajib memiliki alt text yang menjelaskan isi gambar. Jangan menaruh informasi penting hanya di gambar.
- Code fence memakai bahasa (`bash`, `kotlin`, `text`) dan diapit baris kosong.
- Tabel hanya untuk data yang memang tabular, dengan header dan jumlah kolom yang konsisten.
- Kalimat pendek dan paragraf ringkas; istilah perintah, file, opsi, dan tipe memakai inline code.

Aturan ini berasal dari [GitHub About READMEs](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/about-readmes), [GitHub basic formatting](https://docs.github.com/en/get-started/writing-on-github/getting-started-with-writing-and-formatting-on-github/basic-writing-and-formatting-syntax), [Google developer documentation style guide](https://developers.google.com/style), [CommonMark fenced code blocks](https://spec.commonmark.org/0.31.2/#fenced-code-blocks), [GFM tables](https://github.github.com/gfm/#tables-extension-), dan [markdownlint rules](https://github.com/DavidAnson/markdownlint/blob/main/doc/Rules.md).

## Tangkapan layar

Tangkapan layar dokumentasi hanya diambil dari BrowserStack agar ukuran, status bar, dan perangkat konsisten. Sumber gambar ada di `docs/assets/screenshots/` dalam format WebP, dan daftarnya ada di [galeri](../galeri.md).

## Git dan rahasia

Aturan ignore, signing, dan pembersihan riwayat Git ada di [build dan rilis](build-dan-rilis.md#kebersihan-repo-git). Prinsipnya: rotasi kredensial lebih dulu, jangan commit artefak build atau kunci, dan periksa `git diff --cached` sebelum commit.

Kembali ke [indeks dokumentasi](../README.md).
