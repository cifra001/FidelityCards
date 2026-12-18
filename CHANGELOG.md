# Changelog

Tutte le modifiche rilevanti a FidelCard. Il formato segue [Keep a Changelog](https://keepachangelog.com/it/1.1.0/);
le versioni usano `versionName` (e `versionCode` tra parentesi) di `app/build.gradle.kts`.

## [1.6.3] – 2026-10-28 (versionCode 17)

### Modificato
- **Import CSV: l'opzione «Sostituisci solo i duplicati» è stata tolta e sostituita da «Aggiungi solo le nuove».**
  Le tre scelte della finestra sono ora:
  1. *Elimina tutte* le card presenti e importa quelle del file;
  2. *Aggiungi solo le nuove*: importa le sole card il cui titolo non è già presente e **non tocca** quelle esistenti. Il numero
     tra parentesi indica quante sono le card nuove. Le card del file con un titolo già presente vengono scartate e i loro file
     immagine, già scritti durante la lettura del CSV, vengono eliminati;
  3. *Mantieni tutte*: i duplicati diventano «Titolo 2», «Titolo 3», … (invariata).
  Il confronto dei titoli ignora maiuscole/minuscole e gli spazi ai bordi.
- Se con «Aggiungi solo le nuove» nel file non c'è nessuna card nuova, l'app lo dice («Nessuna card nuova: non è stato aggiunto nulla»)
  invece di mostrare «Importazione completata».
- Manuale aggiornato nelle 7 lingue (sezione backup).

### Rimosso
- `ImportMode.REPLACE_DUPLICATES` e la stringa `import_mode_replace_dup`.

## [1.6.2] – 2026-10-28 (versionCode 16)

### Modificato
- **«Offrimi un caffè» ora usa Google Play Billing al posto di PayPal.** Toccando la voce (o il banner) l'app si collega a
  Google Play, legge i tre prodotti con nome e prezzo già localizzati (nella valuta dell'utente) e li mostra in una lista:
  `caffe_1euro`, `colazione_3euro`, `pizza_10euro` (ordine dal più piccolo al più grande, definito in `AppConstants.COFFEE_PRODUCT_IDS`).
  Scelto l'importo si apre la schermata di acquisto di Google Play; a pagamento riuscito l'acquisto viene *consumato*
  (quindi lo stesso caffè si può offrire più volte) e compare un messaggio di ringraziamento.
- Aggiunta la **Play Billing Library 8.0.0** (`com.android.billingclient:billing`). Dal 31 agosto 2026 Google Play non accetta più
  aggiornamenti compilati con la versione 7 o precedenti. È stato scelto l'artefatto Java e non `billing-ktx`, perché le versioni
  recenti del `-ktx` sono compilate con Kotlin 2.x e il progetto usa Kotlin 1.9.22.
- Manuale aggiornato nelle 7 lingue (sezione sostegno: pagamento tramite Google Play).

### Aggiunto
- `billing/CoffeeBilling.kt`: connessione a Google Play con riconnessione automatica, lettura prodotti, avvio dell'acquisto,
  consumo degli acquisti, gestione dei pagamenti *in attesa* (nessun grazie finché Google non li conferma), recupero degli
  acquisti pagati ma mai consumati (app chiusa durante l'acquisto) e dell'errore «prodotto già posseduto».
- Messaggi in 7 lingue per caricamento, Google Play non disponibile / prodotti non attivi, ringraziamento, pagamento in attesa ed errore.

### Rimosso
- **PayPal**: `AppConstants.PAYPAL_URL` e `isPaypalConfigured()`, le stringhe `coffee_paypal_msg` e `coffee_open_paypal`, la risorsa `ic_paypal`.

### Da fare prima della pubblicazione (Play Console)
- Creare in *Monetizza → Prodotti → Prodotti una tantum* i tre prodotti con **esattamente** questi ID e lasciarli **Attivi**:
  `caffe_1euro`, `colazione_3euro`, `pizza_10euro`. Gli ID non si possono cambiare dopo la creazione. Il prezzo mostrato
  nell'app è sempre quello impostato in Play Console (l'«euro» nell'ID è solo un'etichetta).
- Caricare l'app firmata su Play Console, almeno in test interno: con una build locale o non pubblicata i prodotti non vengono restituiti
  e l'app mostra il messaggio «Google Play non è disponibile…». Per provare senza addebiti aggiungere il proprio account tra i *tester di licenza*.
- Sostituire l'id di esempio in `AppConstants.FEEDBACK_URL`.

## [1.6.1] – 2026-10-27 (versionCode 15)

### Aggiunto
- **Import CSV con scelta sulle carte già presenti.** Se nell'app ci sono già delle card, dopo aver scelto il file
  compare una finestra con tre opzioni (più Annulla):
  1. *Elimina tutte* le card presenti e importa quelle del file;
  2. *Sostituisci solo i duplicati*: vengono eliminate solo le card già presenti con lo stesso titolo
     (confronto senza distinzione tra maiuscole/minuscole e senza spazi ai bordi);
  3. *Mantieni tutte*: le card importate con un titolo già usato diventano «Titolo 2», «Titolo 3», … (salta i numeri già occupati).
  Se si annulla, i file immagine già decodificati dal CSV vengono rimossi. Se l'app non ha ancora card l'import è immediato.
  La logica è in `utils/ImportPlanner.kt`, senza dipendenze Android.
- `data/local/Migrations.kt`: punto unico in cui registrare le migrazioni Room (con esempio nel commento).
- Esportazione dello schema Room in `app/schemas/` (`room.schemaLocation`): al primo build viene generato `1.json`; va tenuto nel repository.
- Controllo dei link non ancora configurati: se `PAYPAL_URL` o `FEEDBACK_URL` contengono ancora il segnaposto
  (`TUOUSERNAME`, `EXAMPLE`) viene mostrato un messaggio invece di aprire una pagina inesistente.
- Richiesta (una sola volta) del permesso di lettura immagini per la miniatura della galleria nella schermata fotocamera.
- Ricerca del file aziende anche in `Documents/FidelityCards/fidelity_companies.json`, il percorso indicato nel manuale.

### Modificato
- **«Offrimi un caffè»** ora apre direttamente un'unica finestra PayPal (con icona), al posto del menu a due voci.
- Manuale aggiornato nelle 7 lingue: sezione sostegno senza crypto, sezione backup con le nuove opzioni di import,
  sezione aziende con l'avvertenza sull'accesso alla memoria su Android recenti.
- Room: rimosso `fallbackToDestructiveMigration()`. Un futuro cambio di schema senza migrazione ora genera un errore
  evidente in sviluppo invece di cancellare in silenzio le carte degli utenti. Nessun cambio di schema in questa versione:
  i dati esistenti restano intatti.
- Import CSV: `companyId` non viene più riportato dal file (era un id locale al dispositivo di origine e poteva puntare all'azienda sbagliata).
- Export CSV: Base64 senza a capo (`NO_WRAP`); i file vecchi restano importabili.
- Versione mostrata in «Manuale» e «Informazioni» letta da `BuildConfig.VERSION_NAME` (prima i valori di ripiego erano `1.4.3` e `1.4.2`).
- Tasto Indietro gestito con `OnBackPressedDispatcher` (l'API `onBackPressed` è deprecata).

### Corretto
- **Eliminando una card creata da un'azienda predefinita veniva cancellato anche il logo condiviso** in `images/companies/`.
  Ora i file in quella cartella non vengono mai rimossi insieme a una singola card.
- **L'export CSV poteva produrre un file vuoto o non aggiornato** con il filtro «solo preferiti» attivo, perché leggeva
  il LiveData (non osservato in quel caso). Ora legge direttamente dal database.
- Import delle aziende (manuale e automatico): i loghi dei duplicati venivano scritti su disco e mai usati; ora vengono eliminati.
  Inoltre non si creano duplicati nemmeno se lo stesso titolo compare due volte nel file.
- L'import CSV ripetuto non duplica più silenziosamente le card: la scelta è esplicita.

### Rimosso
- **Donazione in crypto** (Trust Wallet / USDC su Polygon): `AppConstants.CRYPTO_URL`, le stringhe `coffee_crypto*`/`coffee_open_crypto`
  in tutte le lingue, la risorsa `ic_crypto` e ogni riferimento nel manuale.
- Codice inutilizzato: `MainViewModel.importCompaniesFromUri` / `importResult` e `BarcodeUtils.cropToBarcode`.

### Da fare prima della pubblicazione
- Sostituire `TUOUSERNAME` in `AppConstants.PAYPAL_URL` e l'id di esempio in `AppConstants.FEEDBACK_URL`.
- Verificare che l'invito a donare sia ammesso dalle policy dello store su cui si pubblica.

## Versioni precedenti

La cronologia delle versioni fino alla 1.6.0 non è disponibile (il progetto non conteneva né repository Git né changelog).
Informazioni ricavate dal codice:
- **1.6.0** (versionCode 14): versione di partenza di questo changelog.
- **1.5.0**: i QR code nella card del retro vengono disegnati quadrati (commento in `BarcodeImageGenerator`).
- **1.4.2 / 1.4.3**: versioni esistenti, citate come valori di ripiego in `MainActivity`.
