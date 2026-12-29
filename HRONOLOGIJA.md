# Hronologija projekta

## 2026-12-29

- **Šta:** Prikaz imena ili broja u otvorenom, kopiranom i podeljenom prepisu poziva, uz opcionu dozvolu za kontakte. Pripremljen lokalni APK 1.5. · **Modeli/alati:** Codex, Kotlin, Android CallLog i PhoneLookup, Gradle, JUnit i apksigner. · **Zašto / pouka:** Ime može da se prikaže i u postojećem prepisu, uz sačuvan original. Ako snimak odgovara više poziva, opšta oznaka sprečava dodelu pogrešnog imena.

- **Šta:** Dugme za ažuriranje premešteno na vrh, stara kartica uklonjena. Vraćeno automatsko preuzimanje uz Androidovu potvrdu. Dodato čekanje kraja poziva, snimanja i prepisa. · **Modeli/alati:** Codex, Kotlin, Gradle, JUnit, GitHub Actions. · **Zašto / pouka:** Ažuriranje je prepoznatljivo kao u Diktatu, ne prekida aktivan posao i omogućava prelazak sa lokalnog APK-a 1.5 na javni APK sa većim kodom.
- **Šta:** Dopunjena provera na povratku u aplikaciju, i posle otkazane instalacije. · **Modeli/alati:** Codex, Kotlin, JUnit i GitHub Actions. · **Zašto / pouka:** Korisnik može da vidi novije izdanje čak i kad Android sačuva isti proces aplikacije posle prethodnog pokušaja.
- **Šta:** Objavljen APK v1.8, kod 8, i preuzet sa GitHub-a radi provere. · **Modeli/alati:** GitHub Actions, Gradle, JUnit, apksigner i aapt2. · **Zašto / pouka:** Provera izdvojenog SHA-256 otiska sa Android Build Tools 34.0.0 pouzdano je potvrdila isti sertifikat kao u izdanju 1.4. Prošlo je 26 JVM testova, a odgovor javnog API-ja je prepoznat kao novije izdanje za verzije 1.4 i 1.5.

## 2026-12-30

- **Šta:** 1.9, ime u prepisu. Ime iz naslova poziva koristi se kad se dnevnik poziva ne poklopi; poklapanje sada računa zvonjavu, a za uvezene snimke je popravljeno čitanje naziva fajla, koje nikad nije radilo. · **Modeli/alati:** Claude Opus 5.6, Kotlin, JUnit, Robolectric. · **Zašto / pouka:** naš snimak odlaznog poziva traje i dok telefon zvoni, a dnevnik beleži samo razgovor, pa granica od 3 s nije mogla da prođe. Raniji testovi su koristili jednaka trajanja.
- **Šta:** 1.9, brži prepis: `gemini-transcribe-1` umesto opšteg modela i zvuk sažet u m4a. Izmereno na sintetičkom razgovoru od 2:37: 7 do 10 s ukupno, 34 od 34 replike, tačan govornik u svim prepoznatim rečima. Opšti model je na istom takvom zadatku čekao 66 i 94 s, od toga najviše na „razmišljanje“ (5.516 i 11.895 tokena). Razgovor od 18,9 min: 89 s u dva dela, 98,3 % reči, 99,1 % tačan govornik. · **Modeli/alati:** Gemini Transcribe 1, Gemini 3.8 Flash, Soniox stt-async-v6, edge-tts za test glasove. · **Zašto / pouka:** sporost nije bila u slanju nego u modelu koji nije namenjen prepisu. Prva dva merenja opšteg modela rađena su na lošijem test zvuku; na ispravnom zvuku nije uspeo da odgovori (503, pa 429), pa tačnost dva modela nije poređena.
