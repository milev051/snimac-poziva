# Odluke

## 2026-12-29

- Oznake govornika menjamo pri otvaranju prepisa da sačuvamo original i omogućimo primenu na postojeće prepise, kopiranje i deljenje.
- Prihvata se samo jedan zapis iz dnevnika poziva koji odgovara vremenu i trajanju snimka. Naziv fajla može dati vreme, ali se lično ime iz samog naziva ne koristi kao dokaz identiteta. Imenik po broju je opcioni izvor kad je ime u dnevniku prazno.
- Lokalni APK dobija kod 5 i verziju 1.5, neposredno iznad poslednjeg javnog izdanja i jednako sledećem broju workflow-a Izdanje.

- Svaka nova verzija Poziva ide na GitHub bez dodatne potvrde. Ovo zamenjuje raniju odluku o lokalnoj verziji 1.5 bez objave.
- Na vrhu je dugme po uzoru na Diktat. Automatsko preuzimanje i Androidova potvrda instalacije zamenjuju oktobarsku odluku o ažuriranju samo na dugme. Isti automatski pokušaj se pamti po izdanju da se potvrda ne bi stalno otvarala.
- Posle lokalne 1.5, kod verzije je broj pokretanja workflow-a plus jedan. Lokalni APK 1.5 već ima kod 5.
- Povratak u aplikaciju posle najmanje minuta od prethodne provere traži sveže izdanje, uz zadržan ručni pokušaj istog izdanja i privremenu zaštitu aktivnog ažuriranja.

## 2026-12-30

- Odluka (korisnik, 2026-12-29T23:17Z): u prepisu treba da piše ime umesto „Sagovornik“, a prepis treba da bude brži, kao u Diktatu.
- (agent) Kad dnevnik poziva ne da ime, koristi se ime ili broj iz naslova poziva. Menja odluku od 29.12. da se ime iz naziva ne koristi: naslov ga korisniku već prikazuje, pa je „Sagovornik“ ispod njega samo zbunjivao. Uvezen fajl se priznaje samo sa nazivom telefonskog snimača.
- (agent) Naš snimak se sa dnevnikom poredi uz zvonjavu do 2 minuta; ranije pravilo od 3 s razlike u trajanju nije moglo da uspe kod većine odlaznih poziva. I dalje mora da odgovara tačno jedan poziv.
- (agent) Prepis radi `gemini-transcribe-1`, a `gemini-flash-latest` ostaje rezerva. Soniox je izmeren kao jednako brz i tačan, pa nema razloga za još jedan ključ. Merenja: `docs/brzina-prepisa.md`.
- (agent) Zvuk se pre slanja sažima. Menja raniju odluku korisnika da Pozivi ostanu bez kompresije, jer je tada nije tražila brzina; tačnost je ista.
- (agent) Ko je „Ja“ odlučuje telefon: jači glas, pa smer poziva. Dodata stavka „Zameni govornike“ za slučaj da pogreši.
- (agent) Nezavršen, zapetljan ili odsečen prepis je greška, nikad gotov prepis.
- Poništavanje: vratiti commit 1.9.
