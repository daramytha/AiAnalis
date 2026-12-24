# ForexAI Analyzer (Android Kotlin)

Aplikasi Android siap build dengan **antarmuka modern dark fintech**, terintegrasi dengan **Twelve Data API** dan **Gemini API**.

## Fitur Utama
1. **Analisa AI Gemini (4 Chat Terstruktur)**:
   - Chat 1: Struktur Tren Multi-Timeframe
   - Chat 2: Level Support & Resistance
   - Chat 3: Skenario Entry, Stop Loss & Take Profit
   - Chat 4: Manajemen Risiko & Ringkasan
   - Dilengkapi kolom tanya lanjutan langsung ke Gemini.
2. **Data & Ringkasan 3 Timeframe dari Twelve Data**:
   - **A. Time Frame 10 Menit (`10min`)**
   - **B. Time Frame 1 Jam (`1h`)**
   - **C. Time Frame 4 Jam (`4h`)**
3. **Lihat Chart Candlestick Twelve Data**:
   - Berpindah cepat antara chart `10min`, `1h`, dan `4h` dengan zoom & pan.
4. **Siap Build via GitHub Actions**:
   - Cukup upload isi ZIP ini ke repository GitHub Anda, buka tab **Actions**, dan unduh file `app-debug.apk`.

## Cara Pakai
1. Build APK melalui **GitHub Actions** (otomatis jalan saat push ke `main`/`master`).
2. Install APK, lalu buka tombol **API Key** di kanan atas.
3. Masukkan **Twelve Data API Key** dan **Gemini API Key** Anda.
4. Ketik pair (misalnya `EUR/USD` atau `XAU/USD`), lalu tekan **Analisa**.
