# CarDialer

Dialer per autoradio Android 2DIN con sistema autonomo (ATOTO S8 e altre unità FYT, autoradio con Android standard). Chiama tramite il telefono collegato in Bluetooth o con la SIM dell'autoradio.

[![Ko-fi](https://img.shields.io/badge/Ko--fi-Offrimi%20un%20caff%C3%A8-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/lorisilbagnino)

*English: a free, open-source (GPL-3.0) phone dialer for standalone Android head units (FYT/ATOTO and standard Android). [Screenshots](docs/screenshots/en) · [Download](https://github.com/lorisilbagnino/cardialer/releases/latest)*

## Installazione sull'autoradio

1. Dal browser dell'autoradio apri la pagina **Releases** del repository e scarica `CarDialer-<versione>.apk`.
2. Apri il file scaricato e consenti l'installazione da origini sconosciute se richiesto.
3. Al primo avvio concedi i permessi (rubrica, telefono, registro chiamate, notifiche).
4. Solo per chiamate con SIM o con il Bluetooth standard di Android: *Impostazioni › App telefono predefinita*.

Le release (dalla 0.3.1) sono build di release firmate con la chiave di CarDialer: gli aggiornamenti si installano sopra solo se firmati con la stessa chiave.

## Firma

La chiave non è nel repository. Per firmare con la chiave di CarDialer, in `local.properties`:

```
cardialer.signing.storeFile=/percorso/cardialer-release.jks
cardialer.signing.storePassword=…
cardialer.signing.keyAlias=cardialer
cardialer.signing.keyPassword=…
```

Senza queste righe si usa la firma di debug di Android (va bene per provare, ma non per aggiornare l'app installata in auto). Build da pubblicare: `./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.

## Aggiornamenti

- **Dall'app:** *Impostazioni › Aggiornamenti* controlla l'ultima release, scarica l'APK e lo installa (con conferma di Android). Il controllo avviene anche in automatico (all'avvio e ogni 6 ore con l'app sempre attiva) e un avviso discreto segnala la nuova versione.
- **Con [Obtainium](https://github.com/ImranR98/Obtainium):** aggiungi `https://github.com/lorisilbagnino/cardialer`, oppure usa il pulsante *Aggiorna con Obtainium* nelle impostazioni dell'app.

Ogni release contiene un solo APK (`CarDialer-<versione>.apk`), con tag `vX.Y.Z`.

Se Play Protect chiede di analizzare l'app: *More details › Install without scanning*.

## Segnalare un problema senza PC

Se l'app si chiude per un errore compare una schermata con il dettaglio:

- **Invia su GitHub** apre nel browser dell'autoradio una nuova issue già compilata (serve essere entrati in GitHub nel browser): basta *Submit new issue*;
- in alternativa si inquadra il **codice QR** con il telefono, oppure si usa *Condividi* / *Copia*.

Sulle autoradio FYT la schermata *Recenti* mostra lo stato del download di rubrica e registro dal telefono (pulsante *Aggiorna*). Se il registro scaricato sembra sbagliato (nessuna risposta dal modulo, tipi di chiamata sconosciuti, chiamate perse assenti o ferme a mesi prima) compare un avviso con **Invia diagnostica**: l'issue contiene solo conteggi e date per tipo di chiamata, senza nomi né numeri.

Le build di release sono offuscate: per leggere lo stack trace serve la mappa della versione (`app/build/outputs/mapping/release/mapping.txt`, da conservare per ogni release) e `retrace`.

## Primo controllo su autoradio FYT/ATOTO

In *Impostazioni › Canali di chiamata rilevati* deve comparire "Telefono Bluetooth (modulo FYT/ATOTO)". Poi apri *Diagnostica FYT*: per ogni prova (chiamata fatta, chiamata ricevuta, "Scarica rubrica") tocca *Svuota*, fai la prova e tocca *Invia su GitHub*. Serve a tarare il protocollo (`telephony/fyt/.../FytProtocol.kt`), ricavato in parte da log pubblici.

Per provare senza autoradio: `tools/fakefyt` è un finto servizio `com.syu.ms` da installare sull'emulatore; i valori si cambiano con `adb shell am broadcast -n com.syu.ms/.SetValue -a com.syu.ms.SET --ei m 2 --ei c 9 --ei v 4` (modulo, codice, valore; `--es s testo` per le stringhe). Come il modulo vero, il comando 26 scarica solo la rubrica e i comandi 35/36/37 le liste del registro (effettuate, ricevute, perse). Con `--es scenario stale` il download simulato contiene un registro lungo con le chiamate perse ferme a settembre, per provare l'avviso di diagnostica.

## Numeri sconosciuti

Per i numeri non in rubrica la schermata di chiamata mostra da dove arrivano, senza internet (tipo di linea e distretto, es. "Fisso · Brescia", o il paese per gli esteri, dai dati di [libphonenumber](https://github.com/google/libphonenumber)), e quante volte hanno già chiamato. La provenienza compare anche nei Recenti e nell'annuncio vocale.

Facoltativa e spenta di default: la ricerca su internet con Google Places (*Impostazioni › Numeri sconosciuti*). Trova le attività (negozi, uffici, aziende), non i privati; serve una propria chiave API di Places (progetto Google Cloud con fatturazione attiva, c'è una quota gratuita mensile). Il numero viene inviato a Google solo per le chiamate da numeri non in rubrica; un risultato vale solo se il telefono dell'attività coincide col numero. I risultati restano salvati sull'autoradio (90 giorni, 7 per i numeri non trovati).

## Autoradio supportate

| Famiglia | Stato |
|---|---|
| FYT (ATOTO, Joying, Dasaita e molte UIS7862/UIS8581 con app `com.syu.*`) | supportata (alcuni codici ancora da verificare) |
| Android standard con HFP client (anche molte Qualcomm e Android Automotive "aperte") | supportata |
| SIM dell'autoradio | supportata |
| Microntek MTCD/MTCE (PX5/PX6), TopWay TS10/TS18, goc, HCT, NWD, Teyes | riconosciute, non ancora supportate: si chiama col dialer di sistema |
| Sony, Alpine, Pioneer, Kenwood, JVC senza Android, unità solo CarPlay/Android Auto | non installano app |

Per aggiungere una famiglia servono i dati della sua parte telefono: in *Impostazioni › Autoradio* il pulsante **Invia diagnostica autoradio** apre una segnalazione con le app Bluetooth di sistema, i servizi che espongono e i metodi delle loro interfacce AIDL (con i codici di transazione quando disponibili). La diagnostica legge soltanto: non chiama nessun servizio dell'autoradio. Il testo completo è anche negli appunti, se la segnalazione viene tagliata.

## Schermate

| | | |
|---|---|---|
| ![Preferiti e frequenti](docs/screenshots/it/01-preferiti.png) | ![Recenti](docs/screenshots/it/02-recenti.png) | ![Contatti](docs/screenshots/it/03-contatti.png) |
| ![Numeri del contatto](docs/screenshots/it/04-contatto-numeri.png) | ![Tastierino](docs/screenshots/it/05-tastierino-suggerimenti.png) | ![Chiamata in arrivo](docs/screenshots/it/06-chiamata-in-arrivo.png) |
| ![Chiamata in corso](docs/screenshots/it/07-chiamata-in-corso.png) | ![Microfono](docs/screenshots/it/08-pannello-microfono.png) | ![Finestra flottante](docs/screenshots/it/09-finestra-flottante.png) |
| ![Chiamata vocale](docs/screenshots/it/10-chiamata-vocale.png) | ![Chiamate in arrivo](docs/screenshots/it/11-impostazioni-chiamate-in-arrivo.png) | ![Aggiornamenti e sostegno](docs/screenshots/it/12-impostazioni-aggiornamenti-sostegno.png) |

Schermate in inglese: [`docs/screenshots/en`](docs/screenshots/en).

## Sostieni il progetto

CarDialer è gratuita, open source (GPL-3.0) e senza pubblicità. Se ti è utile puoi offrirmi un caffè su **[Ko-fi](https://ko-fi.com/lorisilbagnino)**: aiuta a provarla su altre autoradio e a continuare a migliorarla. Il link è anche nell'app (*Impostazioni › Sostieni CarDialer*).

## Struttura

| Modulo | Contenuto |
|---|---|
| `app` | Interfaccia Compose, schermata di chiamata, impostazioni |
| `core:model` | Modelli e logica pura (formati dei numeri, unione contatti, ricerca, T9) |
| `core:data` | Impostazioni, database, `CallController` (scelta del canale e nuovi tentativi) |
| `telephony:api` | Interfacce dei canali di chiamata, rubrica e audio |
| `telephony:aosp` | Telecom (SIM, Bluetooth HFP), rubrica e registro di Android |
| `telephony:fyt` | Modulo Bluetooth delle autoradio FYT (`com.syu.ms`) |

## Sviluppo

- JDK 21 (impostato in `gradle.properties`), Android SDK 35.
- Build: `./gradlew :app:assembleDebug` · Test: `./gradlew :core:model:test :core:data:testDebugUnitTest :app:testDebugUnitTest`
- La build debug include un generatore di contatti e chiamate di prova (vedi `app/src/debug/AndroidManifest.xml`).

## Licenza

CarDialer è software libero, distribuito con licenza **GNU GPL v3.0 o successiva** (vedi [`LICENSE`](LICENSE)): puoi usarlo, studiarlo, modificarlo e ridistribuirlo, ma le versioni modificate che distribuisci devono restare open source con la stessa licenza.

Copyright © 2026 lorisilbagnino.

Il protocollo FYT è ricostruito anche grazie a [Pacjonek/fyt-dialer](https://github.com/Pacjonek/fyt-dialer) (Apache 2.0) e all'analisi di `com.syu.ms` in [uis8581a2h10/com.syu.ms](https://github.com/uis8581a2h10/com.syu.ms) (registro chiamate, sensibilità del microfono, stati del telefono).
