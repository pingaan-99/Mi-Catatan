MI NOTES - PROYEK ANDROID

FITUR VERSI 1.1:
- Tampilan terinspirasi aplikasi Catatan Xiaomi.
- Tema gelap/terang.
- Pencarian dan kategori Semua, Catatan, Tugas, Kutipan.
- Buat, edit, hapus catatan.
- Checklist tugas.
- Pengingat tanggal dan jam dengan notifikasi.
- Cadangkan/pulihkan file JSON. Pada pemilih file Android, pengguna dapat memilih Google Drive jika aplikasinya terpasang dan login.

PENTING TENTANG CADANGAN CLOUD:
Fitur awan pada versi ini adalah cadangkan/pulihkan manual melalui penyedia dokumen Android (misalnya Google Drive), bukan sinkronisasi otomatis dua arah. Sinkronisasi otomatis memerlukan akun dan konfigurasi backend tersendiri.

CARA MEMBUAT APK DARI HP ANDROID:
1. Ekstrak ZIP ini.
2. Buat akun / masuk ke GitHub melalui browser HP.
3. Buat repository baru bernama MI-Notes.
4. Upload seluruh isi folder proyek ini ke repository (bukan folder luarnya).
5. Buka tab Actions pada repository.
6. Jalankan workflow "Build MI Notes APK" dengan Run workflow.
7. Tunggu sampai proses selesai dengan tanda hijau.
8. Buka hasil workflow, masuk ke Artifacts, lalu unduh "MI-Notes-APK".
9. Ekstrak file ZIP artifact dan pasang app-debug.apk.
10. Izinkan pemasangan aplikasi dari browser/aplikasi File jika Android memintanya.

CATATAN:
- Ini adalah proyek sumber, bukan APK yang sudah jadi.
- Pengingat memerlukan izin notifikasi pada Android 13 ke atas.
- Pengingat menggunakan alarm sistem non-exact agar tidak memerlukan akses "Alarms & reminders"; waktu notifikasi dapat sedikit bergeser karena optimasi baterai.
- Catatan disimpan secara lokal di perangkat.
