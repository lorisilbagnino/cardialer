# CarDialer

Dialer per autoradio Android 2DIN con sistema autonomo (ATOTO S8 e altre unità FYT, autoradio con Android standard). Chiama tramite il telefono collegato in Bluetooth o con la SIM dell'autoradio.

## Installazione sull'autoradio

1. Dal browser dell'autoradio apri la pagina **Releases** del repository e scarica `CarDialer-<versione>.apk`.
2. Apri il file scaricato e consenti l'installazione da origini sconosciute se richiesto.
3. Al primo avvio concedi i permessi (rubrica, telefono, registro chiamate, notifiche).
4. Solo per chiamate con SIM o con il Bluetooth standard di Android: *Impostazioni › App telefono predefinita*.

Gli aggiornamenti vanno firmati con la stessa chiave: se cambia, disinstalla la versione precedente prima di installare la nuova.

## Primo controllo su autoradio FYT/ATOTO

In *Impostazioni › Canali di chiamata rilevati* deve comparire "Telefono Bluetooth (modulo FYT/ATOTO)". Poi apri *Diagnostica FYT*, fai e ricevi una chiamata, tocca "Scarica rubrica" e copia il registro: serve a tarare il protocollo (`telephony/fyt/.../FytProtocol.kt`), ricavato in parte da log pubblici.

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

Il protocollo FYT è ricostruito anche grazie a [Pacjonek/fyt-dialer](https://github.com/Pacjonek/fyt-dialer) (Apache 2.0).
