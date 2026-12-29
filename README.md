# Pozivi

> **English:** Android app that records phone calls and, on demand, transcribes
> them with Gemini (speaker-labelled, offline-queued). It also picks up the
> phone's own call recordings. Every push to `main` builds a signed APK on
> GitHub Actions; the app offers the update from GitHub Releases.

Snima telefonske pozive i prepisuje ih u tekst kad to izabereš.

## Kako dobija zvuk

| izvor | šta čuje | uslov |
|---|---|---|
| **Snimač telefona** (Samsung: Telefon → ⋮ → Podešavanja → Snimanje poziva) | oba smera, čisto | telefon ga ima; aplikacija sama nalazi snimke u `Recordings/Call` |
| **Sopstveno snimanje** (servis pristupačnosti) | tebe jasno, sagovornika samo na zvučniku | uključena Pristupačnost → Pozivi |
| **Uvoz** („Dodaj snimak“ ili Podeli → Pozivi) | šta god je na snimku | — |

U podešavanjima biraš **način snimanja**:

- **Zvuk poziva iz telefona, pa mikrofon** (podrazumevano): prvo `VOICE_CALL`
  (oba smera) i `VOICE_DOWNLINK` (sagovornik). Android ih zvanično daje samo
  sistemskim aplikacijama, pa na većini telefona ne rade ili daju tišinu;
  tada snimanje samo pređe na mikrofon.
- **Samo mikrofon**: mikrofon, mikrofon bez obrade, mikrofon kamere,
  mikrofon za razgovor.
- **Samo ugrađeno snimanje telefona**: aplikacija ne snima, nego pronalazi
  snimke telefonskog snimača. Dugme „Otvori podešavanja poziva u Telefonu“
  vodi do mesta gde se on uključuje.

Snimanje kreće odmah kad poziv počne (javljanje ili biranje broja). Izvor
koji 3 sekunde daje samo nule zamenjuje sledeći. Glasove razdvaja Gemini, a
ko je `Ja:`, a ko `Sagovornik:` odlučuje telefon (vidi Prepis).
Sve to se upisuje u karticu **Dnevnik snimanja** u aplikaciji.

Sopstveni snimak je WAV, 16 kHz mono (oko 2 MB po minutu), preko
`AudioRecord` sa sistemskim izjednačavanjem glasnoće gde postoji. Posle
poziva se pojača do 24× tako da glasni delovi budu blizu punog nivoa
(odlučuje 99,9. percentil, ne pojedinačni pucketi), a vrhovi se meko seku.

## Prepis

- Ne radi se tokom poziva. Dugme **Prepiši** na svakom pozivu; bez interneta
  prepis čeka u redu i kreće čim se veza vrati (WorkManager).
- Treba **Gemini API ključ** (besplatan: aistudio.google.com/apikey), upisuje se u
  aplikaciji.
- Prepis radi `gemini-transcribe-1`, model za gotove snimke: vraća vreme i glas
  za svaku reč. Naš WAV se pre slanja sažme u m4a (oko osam puta manje); m4a,
  mp3, ogg i flac do 6 MB idu kakvi jesu, ostalo se prvo pretvori.
- Snimak duži od 14,5 minuta ide u delovima sa preklopom od 40 s, jer model
  razdvaja glasove do 15 minuta; isti glas se u sledećem delu nalazi po rečima
  iz preklopa.
- „Ja“ je glas koji je na snimku jasno jači. Kad su podjednako jaki, odlučuje
  smer iz dnevnika poziva: prvi progovori onaj koji se javio. Ako ipak pogreši,
  dug pritisak na poziv → **Zameni govornike**.
- Rezerva je opšti model `gemini-flash-latest`, sporiji, kad prvi ne uspe.
- Odsečen prepis je greška i ponavlja se: nezavršen odgovor servera, vremena
  koja skaču unazad ili više od 30 s glasnog zvuka bez ijedne reči.
- Trajanje svakog prepisa piše u kartici **Dnevnik snimanja**. Merenja:
  `docs/brzina-prepisa.md`.
- U otvorenom prepisu, kopiji i pri deljenju, „Sagovornik“ postaje ime ili broj
  iz dnevnika poziva ako se sa snimkom poklapa tačno jedan zapis po vremenu i
  trajanju. Naš snimak kod odlaznog poziva traje i dok telefon zvoni, a kod
  dolaznog kreće tek javljanjem, pa se zvonjava računa posebno. Ako dnevnik ne
  da ime, koristi se ime ili broj iz naslova poziva; opšti naslovi („Poziv“,
  datum, naziv uvezenog fajla) nisu ime. Naslov i oznaka su uvek isti.
  Za ugrađeni snimač vreme se čita iz prepoznatljivog naziva fajla ili iz usklađenih vremena upisa i poslednje izmene. Kod uvezenih fajlova za
  povezivanje se koristi samo prepoznatljiv vremenski zapis snimača u nazivu.
- Dozvola **Kontakti (opciono)** omogućava da se ime pronađe u imeniku po
  broju otkrivenom u dnevniku poziva kad dnevnik nema ime. Bez nje se i dalje
  koristi ime iz dnevnika, naslova ili poznati broj. Ako nema ničeg od toga,
  ostaje „Sagovornik“. Oznake „Sagovornik 1“, „Sagovornik 2“ ostaju pri razgovoru sa više sagovornika.
- Ime iz dnevnika ili imenika obrađuje se na telefonu i ne šalje se Gemini-ju.
  Postojeći prepisi prikazuju ime čim se otvore, uz sačuvan original i bez ponovnog prepisivanja.

## Ažuriranje

Svaka nova verzija Poziva objavljuje se na GitHub-u bez dodatne potvrde.
Push na `main` koji menja `android/` ili workflow pokreće
`.github/workflows/izdanje.yml`: testove, potpisivanje stalnim ključem i
objavu APK-a. Posle lokalne 1.5 kod verzije je broj pokretanja workflow-a plus
jedan, jer je kod 5 upotrebljen za lokalni APK 1.5.

Dugme na vrhu pokazuje instaliranu verziju i stanje ažuriranja. Pozivi pri
otvaranju proveravaju GitHub. Kratak povratak iz podešavanja ili instalatera ne pokreće novu proveru. Kada je dozvoljena instalacija iz Poziva,
aplikacija sama preuzima novo izdanje i otvara Androidovu potvrdu. Ako
dozvola nedostaje, dugme otvara njena podešavanja. Ažuriranje čeka kraj poziva,
snimanja i prepisa. Posle otkazivanja ili greške isti pokušaj pokreće se
ponovnim dodirom na dugme.

Ključ za potpis je van repoa: `~/.config/snimac-poziva/` (lokalno) i tajne
`POTPIS_BASE64`, `POTPIS_LOZINKA` na GitHub-u. **Ako se ključ izgubi, telefon
neće primiti ažuriranje** dok se aplikacija ne obriše i instalira iznova.

## Prva instalacija

1. Na telefonu otvori github.com/milev051/snimac-poziva/releases i preuzmi APK.
2. Dozvoli instalaciju iz izvora kojim ga otvaraš.
3. U aplikaciji odobri dozvole. Za Pristupačnost na Androidu 13+ prvo:
   Podešavanja → Aplikacije → Pozivi → ⋮ → **Dozvoli ograničena podešavanja**.

## Build

```bash
cd android
./build.sh          # testovi + release APK
./build.sh install  # i instalacija preko adb
```

Za lokalni APK koji nasleđuje objavljeno izdanje zadaj `verzijaKod` i
`verzijaIme` preko Gradle svojstava. Kod mora biti veći od instaliranog, a
planirano javno izdanje mora imati još veći kod ako je sadržaj drugačiji.

Stalni potpis proveri poređenjem SHA-256 otiska sertifikata iz
`apksigner verify --print-certs` sa otiskom APK-a iz poslednjeg izdanja.

## Pravno

Snimanje razgovora bez znanja sagovornika može biti krivično delo (KZ Srbije,
čl. 143) a objavljivanje snimka posebno (čl. 145). Reci sagovorniku da snimaš.
