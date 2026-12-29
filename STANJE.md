# Stanje
- 2026-12-30, 1.9: u prepisu stoji ime iz naslova i kad se dnevnik poziva ne poklopi, za stare i nove prepise, kopiranje i deljenje. Prepis radi `gemini-transcribe-1` sa sažetim zvukom: razgovor od oko 3 minuta za 6 do 10 s umesto preko minuta. Isti Gemini ključ, ništa novo ne treba uneti. JVM testovi 41/41.
- Sledeći korak na telefonu: ažurirati na 1.9, otvoriti stari prepis (ime), dodirnuti „Prepiši ponovo“ i u Dnevniku snimanja pročitati red „Prepis: …“ sa trajanjem. Nije provereno na telefonu: brzina sažimanja i da li je „Ja“ uvek pravi glas; ako nije, dug pritisak → Zameni govornike.
- 2026-12-29: lokalni APK 1.5 prikazuje ime ili broj uz pouzdano povezan prepis, uključujući kopiranje i deljenje. Izvorni prepis ostaje sačuvan. Kontakti su opciona dozvola, a ime se obrađuje lokalno.
- 2026-12-29: verzija 1.8 dodaje dugme za ažuriranje na vrhu, automatsko preuzimanje i Androidovu potvrdu kada se završe snimanje i prepis. Svako novo izdanje ide na GitHub.
- Objavljeno izdanje v1.8 (kod 8). GitHub Actions je završio objavu, svih 26 JVM testova prolazi. Preuzeti APK ima sertifikat izdanja 1.4. Verzije 1.4 i 1.5 prepoznaju v1.8 kao novije izdanje.
- Otvoreno na fizičkom telefonu: ažuriranje preko 1.4 i 1.5, red čekanja i povratak posle otkazivanja instalacije, uparivanje sa Samsungovim dnevnikom.
_2026-10-22_
- Od verzije 1.3 snimanje i obaveštenje kreću odmah. U podešavanjima se biraju zvuk telefona pa mikrofon, samo mikrofon ili ugrađeni snimač telefona.
- Verzija 1.4 snima preko AudioRecord-a u WAV-u uz pojačanje do 24× i meko sečenje vrhova. Posle 3 s tišine proba sledeći izvor zvuka.
- Verzija 1.2 dodala je Dnevnik snimanja i dugme kad ima novije verzije.
- Ranija provera na Samsungu čeka stvarni poziv i Dnevnik snimanja. Otvoreno je da li VOICE_CALL daje zvuk i da li pristupačnost hvata početak poziva.
