# Fati-X Vid

Editor video Android (Kotlin + Jetpack Compose + Media3) dengan tampilan bergaya CapCut.

## Fitur
- **Dashboard utama** (Dashboard.kt): layar pertama sebelum mengedit. Tombol **Buat Proyek**, **Edit Video** (mulai cepat dengan rasio asli), **Edit Foto** (belum tersedia, tampil "Segera hadir"), dan jalan pintas format populer (TikTok/Reels 9:16, YouTube 16:9, Instagram 1:1, Feed 4:5)
- **Pisah audio dari video**: menu Edit atau Audio, tombol *Pisah audio*. Suara klip terpilih masuk ke trek audio (bisa dipotong, dibagi, diatur volumenya, atau dihapus seperti audio biasa) dan klip videonya dibisukan; satu langkah undo. Syarat: kecepatan klip 1x dan trek audio belum terisi di posisi klip itu. Bila klip bukan yang pertama, jeda hening otomatis diisi agar audio tetap sejajar
- **Simpan & buka proyek** (ProjectStore.kt): beri **nama proyek** saat membuat (bisa diganti dengan mengetuk nama di editor), tekan **Simpan**, dan proyek muncul di **Proyek saya** pada dashboard (buka, ganti nama, hapus). Saat keluar dengan perubahan belum tersimpan muncul pilihan Simpan & keluar / Buang / Batal. Disimpan sebagai JSON di penyimpanan internal aplikasi; irama otomatis ikut disalin. Video/gambar/audio sumber tidak disalin: proyek hanya mengingat lokasinya, jadi media yang sudah dipindah atau dihapus dari galeri dilepas dari proyek saat dibuka
- **Proyek Baru** (ProjectSetup.kt): isi nama lalu pilih **rasio**, **frame rate** (24/25/30/50/60), **resolusi** (480p, 720p, 1080p, 2K, 4K) dan **warna latar** (12 warna siap pakai + warna kustom RGB) dengan pratinjau kanvas langsung. Warna latar tampil saat video diperkecil/digeser, di pratinjau dan hasil ekspor. fps diterapkan saat ekspor (hanya menurunkan, tidak bisa melebihi fps video sumber)
- Timeline multi-klip dengan thumbnail, kepala putar tetap, geser untuk mencari posisi
- Potong dengan menyeret pegangan di tepi klip, Bagi di posisi kepala putar
- **Kurva kecepatan** untuk video utama (Edit > Kurva): grafik kecepatan 0.1x - 10x sepanjang klip; ketuk untuk menambah titik, seret untuk mengubah, hapus titik, plus pola Montase, Pahlawan, Peluru, Lompat potong, Kilat masuk/keluar. Pratinjau mengikuti kurva saat diputar; ekspor memecah klip menjadi potongan berkecepatan tetap (SpeedCurve.kt, CurveUi.kt)
- Kecepatan 0.25x - 4x, volume klip, putar 90 derajat, cermin, duplikat, hapus
- Trek audio: tambah beberapa audio dari berkas, **Bagi** di posisi kepala putar, **potong** dengan menyeret pegangan di tepi potongan (pilih potongan dulu), hapus, atur volume per potongan. Potongan diputar berurutan dari detik 0 seperti trek video utama
- **Irama otomatis** (Audio > 🥁 Irama): menghasilkan musik latar langsung di perangkat tanpa berkas audio. Pilih gaya (**Pop, Hip-hop, Lo-fi, EDM, Dangdut**) dan **Tempo** (BPM), lalu tekan **Hasilkan**. Irama berisi drum, bass, akor, dan melodi dengan nada dasar, urutan akor, dan melodi yang diundi otomatis, dan mengisi sisa trek audio sampai akhir video (maks. 5 menit sekali hasil; tekan lagi untuk melanjutkan). Hasilnya potongan audio biasa: bisa dipratinjau, dibagi, dipangkas, diatur volumenya, dan ikut diekspor. Pilih potongan irama di timeline lalu tekan **Acak ulang** untuk menggantinya dengan variasi lain di posisi dan durasi yang sama. Disintesis sendiri (RhythmSynth.kt), jadi bebas hak cipta dan tidak menambah ukuran aplikasi
- **Chroma Key** untuk video utama dan overlay gambar/video (menu utama > Chroma Key; mengikuti overlay yang sedang dipilih, bila tidak ada maka video utama): tombol **Otomatis** (mendeteksi layar hijau/biru dominan di bingkai), preset **Hijau** dan **Biru**, **Pipet** (ketuk warna latar langsung di pratinjau), slider Kemiripan, Tepi halus, dan Kurangi pantulan (spill). Pada video utama, bagian yang dihapus tampil hitam (di bawah overlay lain). Video layar hijau/biru bisa juga diletakkan sebagai overlay di atas video latar. Pratinjau video langsung di Android 13+ (shader AGSL); di Android lebih lama tampil saat dijeda. Ekspor memakai rumus yang sama (Cb/Cr) pada semua versi (ChromaKey.kt)
- Trek teks: banyak teks dengan warna, ukuran, tebal, durasi; geser di pratinjau untuk memindahkan
- Trek overlay (gambar/video): potong di timeline (tarik tepi / Bagi ✂), geser kiri-kanan-atas-bawah, perbesar/perkecil, putar; lewat tombol di panel Posisi atau langsung di pratinjau (1 jari geser, 2 jari cubit + putar)
- Banyak layer overlay seperti CapCut: teks/gambar/video di jalur sendiri, seret atas-bawah untuk pindah layer, seret ke jalur kosong paling bawah untuk membuat layer baru; timeline bisa digulir vertikal
- Menu Sesuaikan di bilah bawah utama (gaya CapCut): Kecerahan, Kontras, Saturasi, Kecemerlangan, Pertajam, Kejernihan, Sorotan, Bayangan, Putih, Hitam, Suhu, Rona, Pudar, Vinyet + tab Pintar (preset). Ekspor memakai tabel warna 3D (SingleColorLut) dan shader khusus (Adjust.kt)
- Effect (menu Effect): timeline tetap terlihat di atas pemilih efek, jadi batang efek yang baru dibuat bisa langsung digeser (posisi) dan dipangkas (durasi). Default: **Layer baru** (batang di jalur overlay). Tujuan lain: **Video utama** (menempel di klip), **Layer overlay** (batang efek di jalur overlay timeline: geser, pangkas, bagi, duplikat, tumpuk; opsi "Ikut teks & overlay" membuat efek juga berlaku ke semua teks/gambar/video overlay), atau **Teks/Overlay** (efek menempel pada satu teks/overlay terpilih lewat tombol Efek di alat Teks/Overlay). Dirender sama di pratinjau dan ekspor
- Keyframe: tombol ◇/◆ di samping tombol putar (menggantikan tombol bagi; "Bagi" tetap ada di menu alat). Untuk klip video utama (geser/zoom/putar lewat gestur atau menu Edit > Posisi), teks, gambar, dan video overlay. Tekan ◇ untuk menyimpan keyframe di posisi kepala putar, geser kepala putar lalu ubah posisi/ukuran/putaran dan keyframe baru otomatis dibuat; tekan ◆ untuk menghapus. Interpolasi linear, penanda ◆ kuning di timeline, dirender sama di pratinjau dan ekspor
- Panel alat memakai slot tinggi tetap, jadi pratinjau tidak mengecil saat mengedit
- Filter gaya CapCut (menu Filter): 60+ filter dalam kategori Unggulan, Sinema, Potret, Pemandangan, Vintage, Hitam Putih, Natal, Tahun Baru; grid thumbnail 4 kolom dengan gambar contoh, pencarian, favorit (☆/🔖) dan slider intensitas. Pratinjau (ColorMatrix) dan ekspor (tabel warna 3D) memakai rumus yang sama (Filters.kt)
- Rasio proyek: Asli, 9:16, 16:9, 1:1, 4:5, 3:4
- Undo / Redo
- Ekspor MP4 480p/720p/1080p/2K/4K, 24-60 fps ke `Movies/Fati-X Vid`

## Build lewat GitHub
1. Upload seluruh isi folder ini ke repository GitHub (termasuk folder `.github`).
2. Tab **Actions** -> **Build Fati-X Vid APK** (otomatis jalan setiap push atau klik *Run workflow*).
3. Unduh APK dari **Artifacts** -> `Fati-X-Vid-debug-apk`.

Perangkat: Android 10 (API 29) ke atas.
