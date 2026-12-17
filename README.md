# Fati-X Vid

Editor video Android (Kotlin + Jetpack Compose + Media3) dengan tampilan bergaya CapCut.

## Fitur
- Timeline multi-klip dengan thumbnail, kepala putar tetap, geser untuk mencari posisi
- Potong dengan menyeret pegangan di tepi klip, Bagi di posisi kepala putar
- Kecepatan 0.25x - 4x, volume klip, putar 90 derajat, cermin, duplikat, hapus
- Trek audio: tambah musik dari berkas, atur volume
- Trek teks: banyak teks dengan warna, ukuran, tebal, durasi; geser di pratinjau untuk memindahkan
- Trek overlay (gambar/video): potong di timeline (tarik tepi / Bagi ✂), geser kiri-kanan-atas-bawah, perbesar/perkecil, putar; lewat tombol di panel Posisi atau langsung di pratinjau (1 jari geser, 2 jari cubit + putar)
- Banyak layer overlay seperti CapCut: teks/gambar/video di jalur sendiri, seret atas-bawah untuk pindah layer, seret ke jalur kosong paling bawah untuk membuat layer baru; timeline bisa digulir vertikal
- Menu Sesuaikan di bilah bawah utama (gaya CapCut): Kecerahan, Kontras, Saturasi, Kecemerlangan, Pertajam, Kejernihan, Sorotan, Bayangan, Putih, Hitam, Suhu, Rona, Pudar, Vinyet + tab Pintar (preset). Ekspor memakai tabel warna 3D (SingleColorLut) dan shader khusus (Adjust.kt)
- Panel alat memakai slot tinggi tetap, jadi pratinjau tidak mengecil saat mengedit
- Filter (Hitam Putih, Hangat, Dingin, Pudar, Vivid, Sepia) dan penyesuaian kecerahan/kontras/saturasi
- Rasio proyek: Asli, 9:16, 16:9, 1:1, 4:5, 3:4
- Undo / Redo
- Ekspor MP4 480p/720p/1080p ke `Movies/Fati-X Vid`

## Build lewat GitHub
1. Upload seluruh isi folder ini ke repository GitHub (termasuk folder `.github`).
2. Tab **Actions** -> **Build Fati-X Vid APK** (otomatis jalan setiap push atau klik *Run workflow*).
3. Unduh APK dari **Artifacts** -> `Fati-X-Vid-debug-apk`.

Perangkat: Android 10 (API 29) ke atas.
