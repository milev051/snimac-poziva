# Hronologija projekta

## 2026-12-29

- **Šta:** Prikaz imena ili broja u otvorenom, kopiranom i podeljenom prepisu poziva, uz opcionu dozvolu za kontakte. Pripremljen lokalni APK 1.5. · **Modeli/alati:** Codex, Kotlin, Android CallLog i PhoneLookup, Gradle, JUnit i apksigner. · **Zašto / pouka:** Ime može da se prikaže i u postojećem prepisu, uz sačuvan original. Ako snimak odgovara više poziva, opšta oznaka sprečava dodelu pogrešnog imena.

- **Šta:** Dugme za ažuriranje premešteno na vrh, stara kartica uklonjena. Vraćeno automatsko preuzimanje uz Androidovu potvrdu. Dodato čekanje kraja poziva, snimanja i prepisa. · **Modeli/alati:** Codex, Kotlin, Gradle, JUnit, GitHub Actions. · **Zašto / pouka:** Ažuriranje je prepoznatljivo kao u Diktatu, ne prekida aktivan posao i omogućava prelazak sa lokalnog APK-a 1.5 na javni APK sa većim kodom.
- **Šta:** Dopunjena provera na povratku u aplikaciju, i posle otkazane instalacije. · **Modeli/alati:** Codex, Kotlin, JUnit i GitHub Actions. · **Zašto / pouka:** Korisnik može da vidi novije izdanje čak i kad Android sačuva isti proces aplikacije posle prethodnog pokušaja.
- **Šta:** Objavljen APK v1.8, kod 8, i preuzet sa GitHub-a radi provere. · **Modeli/alati:** GitHub Actions, Gradle, JUnit, apksigner i aapt2. · **Zašto / pouka:** Provera izdvojenog SHA-256 otiska sa Android Build Tools 34.0.0 pouzdano je potvrdila isti sertifikat kao u izdanju 1.4. Prošlo je 26 JVM testova, a odgovor javnog API-ja je prepoznat kao novije izdanje za verzije 1.4 i 1.5.
