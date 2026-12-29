# Brzina prepisa (30.12.2026)

Sintetički razgovor dva glasa na srpskom, 34 replike, 2:37 (prva dva reda: 2:52),
sagovornik 6 dB tiši. Merenje sa Maca; vremena su u sekundama. WER računa i
drugačije napisane brojeve („1.200“ naspram „hiljadu i dvesta“) kao grešku.

| način | poslato | slanje | čekanje | ukupno | WER | tačan govornik |
|---|---|---|---|---|---|---|
| do 1.8: opšti model, WAV | 7,3 MB | 6,4 | 66,4 | 72,8 | * | * |
| opšti model, Opus | 0,7 MB | 1,1 | 93,8 | 95,0 | * | * |
| Gemini Transcribe 1, WAV | 6,7 MB | 13,7 | 5,9 | 19,7 | 7,6 % | 100 % |
| Gemini Transcribe 1, FLAC | 3,7 MB | 2,2 | 8,1 | 10,3 | 7,6 % | 100 % |
| **Gemini Transcribe 1, m4a** | 0,9 MB | 1,1 i 1,7 | 6,0 i 8,5 | 7,1 i 10,3 | 7,6 % | 100 % |
| Gemini Transcribe 1, Opus | 0,6 MB | 0,8 | 6,1 | 6,9 | 7,6 % | 100 % |
| Soniox stt-async-v6, Opus | 0,5 MB | 4,7 | 3,9 | 8,7 | 7,0 % | 100 % |
| Transcribe 1, m4a, 1 Mb/s | 0,9 MB | 8,3 | 7,6 | 15,8 | 7,6 % | 100 % |
| Soniox, Opus, 1 Mb/s | 0,5 MB | 7,1 | 8,4 | 15,4 | 7,0 % | 100 % |

\* Prva dva reda su merena na lošijem test zvuku (glasovi su loše čitali
latinicu), pa tačnost nije uporediva. Ponovljena merenja opšteg modela vratila su
503 (preopterećen) i 429 (kvota). Nivo razmišljanja `minimal` taj model ne prima,
a `low` je dvaput vratio prazan prepis. WAV od 6,7 MB na 1 Mb/s traje oko 54 s
samo za slanje (računski, nije mereno).

Kod aplikacije sa pravim serverom, bez sažimanja na telefonu: 7,5 s za naš
snimak i 5,6 s za gotov m4a. Razgovor od 18,9 min: 89 s u dva dela, 98,3 %
reči, 99,1 % tačan govornik. Model se zaplete kad se isti zvuk ponavlja (vremena
skaču unazad); takav odgovor aplikacija odbija.
