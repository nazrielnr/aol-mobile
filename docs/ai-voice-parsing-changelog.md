# Changelog — AI Voice Parsing

## Ringkasan

Fitur catat-suara sebelumnya memakai parser regex berbasis keyword (`VoiceParser`). Sekarang transkrip suara diparse **AI (Gemini API)** lebih dulu, sehingga frasa natural, slang, dan angka lisan dipahami tanpa perlu keyword cocok. Parser regex lama tetap ada sebagai fallback otomatis — fitur suara tidak pernah mati walau offline / tanpa API key.

## Perubahan

**Baru**
- `app/src/main/java/com/aol/moneytracker/util/VoiceAiParser.kt`
  - Kirim transkrip ke `gemini-3.1-flash-lite` (Generate Content API), minta balasan JSON: `{title, amount, type, categoryId}`.
  - Mengonversi angka lisan: "dua puluh lima ribu" → 25000, "1.5 juta" → 1500000.
  - Validasi ketat: kategori harus salah satu id yang dikenal aplikasi (fallback `other_expense`/`other_income`), amount tidak boleh negatif, toleransi markdown fence.
  - Return `null` saat tidak ada key / offline / respons tak terbaca → pemanggil fallback ke `VoiceParser`.
- `app/src/test/java/com/aol/moneytracker/util/VoiceAiParserTest.kt` — 13 unit test untuk bagian pure (parsing respons, validasi, pembentukan prompt/request body).

**Diubah**
- `presentation/components/VoiceAssistantPopup.kt` — hasil speech-to-text sekarang dicoba parse AI dulu, lalu regex; sisanya alur konfirmasi bottom sheet tidak berubah.
- `app/build.gradle.kts` — `VOICE_AI_API_KEY` dibaca dari `local.properties` → `buildConfigField`; `testImplementation("org.json:json:20240303")` untuk test JVM.
- `AndroidManifest.xml` — tambah izin `INTERNET`.
- `gradlew` — perbaikan line ending CRLF (sebelumnya gagal jalan di shell POSIX).

**Setup** (tidak ikut commit)
- Isi `local.properties`: `VOICE_AI_API_KEY=<key gratis dari https://aistudio.google.com/apikey>`
- Model di-pin `gemini-3.1-flash-lite` karena `gemini-2.0-flash` sudah dipensiunkan dan `3.8/3.5-flash` sempat 503 saat pengujian.

## Verifikasi

- `./gradlew testDebugUnitTest` — 13/13 test VoiceAiParser lulus, seluruh test lama tetap hijau.
- `./gradlew assembleDebug` — BUILD SUCCESSFUL (APK debug 71 MB).
- Uji end-to-end dengan key asli: "traktir temen makan bakso dua puluh lima ribu" → `{"title":"Traktir bakso teman","amount":25000,"type":"EXPENSE","categoryId":"food"}` (HTTP 200).

## Catatan privasi

Hanya teks hasil speech-to-text yang dikirim ke Gemini. Transaksi, struk, dan data dompet tetap lokal di perangkat.
