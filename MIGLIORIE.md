# Migliorie — Manga Downloader

> Voci ancora aperte. Le migliorie completate non vivono più qui: sono nel [CHANGELOG.md](CHANGELOG.md) per la parte che l'utente vede, e in `git log` per il resto — tenerne una seconda copia commentata significava solo mantenerla.
> Legenda stato verifica: ✅ = controllato sul codice reale · 🔎 = valutazione/da confermare prima di intervenire.
> Tag: **Impatto** Alto/Medio/Basso · **Sforzo** Basso/Medio/Alto.

---

## 🧭 Prossimi passi (rivisti il 2026-12-05, dopo la 1.17.6)

> Il codice è sano: i rischi veri oggi sono fuori dal codice (rilascio, fonti che cambiano, distribuzione). Ordine consigliato:

1. **Verifiche sul telefono** (🔐: login AniList e blocco del PIN) → **verifica sviluppatori** (qui sotto) → **MangaDex** (✨).

- [ ] **Verifica sviluppatori di Android** 🔎 — Impatto Alto · decisione, non codice
  - Dal 30 settembre 2026 in Brasile, Indonesia, Singapore e Thailandia, e nel resto del mondo nel 2027, sui telefoni certificati un APK di uno sviluppatore non registrato si installa solo col "percorso avanzato": avvisi, riavvio e 24 ore di attesa la prima volta. `adb` resta libero.
  - Per un'app distribuita come APK a molte persone è l'ostacolo più grande in arrivo. Registrarsi vuol dire legare la propria identità a un'app di scraping.
  - Cosa fare: decidere tra registrazione e istruzioni per il percorso avanzato (nel README e nella pagina di download). Va fatto prima di investire nella crescita.

- [ ] **Aggiornamento senza finestra di conferma (Android 12+)** 🔎 — Impatto Medio · Sforzo Medio
  - Dove: [AppUpdateManager.kt:308](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/update/AppUpdateManager.kt#L308) apre l'installer di sistema con un `Intent`.
  - Con una sessione `PackageInstaller`, `setRequireUserAction(USER_ACTION_NOT_REQUIRED)` e il permesso `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, un'app che aggiorna se stessa non chiede conferma (la documentazione Android elenca le condizioni: `targetSdk` recente, già a posto col 37). Nessuna libreria.
  - Più utenti sull'ultima versione vuol dire meno segnalazioni di fonti già riparate. Da provare sul telefono: il sistema può comunque chiedere conferma, e il caso va gestito.

---

## 🐞 Revisione del 2026-12-21: difetti e buchi trovati leggendo il codice

> Lista scritta senza guardare questo file e poi confrontata: qui ci sono solo le voci che mancavano. Trovate leggendo il codice, non riprodotte sul telefono. Ordine consigliato: dall'alto in basso.

- [ ] **Italiano e inglese con lo stesso titolo finiscono nella stessa cartella** ✅ — Impatto Medio · decisione
  - La cartella dipende solo dal titolo: il capitolo 1 inglese viene saltato perché "già presente". Serve una scelta (cartella per lingua?) e un modo per non spostare le librerie esistenti.

- [ ] **Il file di backup perde i "letto" dello streaming nella scheda** ✅ — Impatto Medio · Sforzo Basso
  - Le spunte della scheda vengono dalle chiavi `streaming_read*` di [LibraryRepository.kt:976](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/library/LibraryRepository.kt#L976), che [BackupManager.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/backup/BackupManager.kt) non esporta. Dopo un ripristino statistiche e cronologia tornano, le spunte no. Mancano anche i collegamenti tra fonti (`SeriesLinksStore`) e la modalità di lettura per serie.
  - Fix: campi additivi nel backup, come già fatto per gli scaffali.

- [ ] **I preferiti "Terminati" non si controllano mai più** 🔎 — Impatto Medio · Sforzo Basso
  - [FavoriteUpdatesStore.kt:59](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/store/FavoriteUpdatesStore.kt#L59) li salta per sempre. Se lo stato della fonte riguarda l'opera originale e la traduzione è ancora in corso, i capitoli nuovi non vengono notificati. Da confermare su qualche serie vera. Fix: controllarli una volta a settimana invece di mai.

- [ ] **Zone di tocco nel lettore a pagine** ✅ — Impatto Medio · Sforzo Basso
  - Il tocco mostra o nasconde i controlli ovunque. Con tocco a destra/sinistra per girare pagina (invertito in modalità manga, disattivabile) si legge con un dito.

- [ ] **Notifiche più utili** ✅ — Impatto Basso-Medio · Sforzo Basso
  - Quella di download ([DownloadWorker.kt:378](android-app/app/src/main/java/com/lorenzo/mangadownloader/DownloadWorker.kt#L378)) non ha barra di avanzamento né "Ferma", e il canale si chiama "Manga downloads", in inglese. A quella dei nuovi capitoli manca un'azione "Scarica".

- [ ] **Griglie fisse a 3 colonne** ✅ — Impatto Basso · Sforzo Basso
  - Ricerca, Preferiti e Scopri usano `GridCells.Fixed(3)`: su tablet e pieghevoli le copertine diventano enormi. Fix: `GridCells.Adaptive`, legato a "Dimensione delle card".

---

## 📚 Preferiti: stati di lettura e scaffali (analisi del 2026-12-13)

> Convivono lo **stato di lettura** (automatico o scelto a mano: In lettura, Da leggere, In pausa, Completato, Abbandonato) e gli **scaffali**, etichette libere ancora senza alcun effetto.
>
> Cosa fanno gli altri: le app di tracking (AniList/MAL, già in [AniListTracking.kt:20](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/anilist/AniListTracking.kt#L20)) usano 5-6 stati **esclusivi** (In lettura, Da leggere, In pausa, Completato, Abbandonato); Goodreads separa gli scaffali-stato esclusivi dagli scaffali liberi non esclusivi, e lo stato si aggiorna da solo quando leggi (Kindle → "Currently reading"); in Mihon le categorie **decidono cosa controllare negli aggiornamenti** e le serie "Completed" si saltano. P1 (stato automatico anche da streaming e capitoli cancellati) e P2 (stato forzabile a mano, 5 stati, filtri in una riga) fatti su `dev` il 2026-12-13. Restano P3 → P4 → P5; P6 rinviabile.

- [ ] **Stato perso dopo un cambio mirror con titolo diverso** ✅ — Impatto Basso-Medio · Sforzo Medio
  - [FavoritesOrganization.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/domain/series/FavoritesOrganization.kt) abbina la memoria di lettura al preferito solo per fonte+URL **corrente** o per titolo. Se leggi sul mirror B, che chiama la serie in un altro modo, e poi il preferito torna sul mirror A, quelle letture non contano: lo stato torna "Da leggere" e un "In pausa" non decade. Non è una regressione (prima era peggio).
  - Fix: passare anche gli `identityKey` di tutti i mirror della serie (`SeriesLinksStore`, campo `sources`) e contare i record che ci cadono. Trovato dalla revisione del 2026-12-13.

- [ ] **Conteggi delle chip globali** 🔎 — Impatto Basso · Sforzo Basso
  - Con uno scaffale attivo, "In lettura · 5" conta tutti i preferiti, ma il filtro si somma allo scaffale: toccandola si può finire su "Nessun preferito corrisponde". Fix: contare sulla lista già filtrata per scaffale.

- [ ] **P3 · "Letti" diventa "In pari" per le serie in corso** 🔎 — Impatto Medio · Sforzo Basso
  - Una serie in corso letta fino all'ultimo capitolo non è "Completata": è **in pari**. Quando esce un capitolo nuovo (già noto da `favoriteSeenStates`) torna "In lettura" con un badge "N nuovi". "Completato" resta per le serie concluse (`statusByKey` = COMPLETED) lette fino in fondo.

- [ ] **P4 · Scaffali automatici** 🔎 — Impatto Medio · Sforzo Basso-Medio
  - Scaffali calcolati, in sola lettura, mostrati solo se non vuoti, tutti da dati già presenti: **Nuovi capitoli** (capitoli usciti dopo l'ultimo letto), **Fermi da 30 giorni** ("In lettura" senza letture da un mese, con l'azione "Metti in pausa"), **Senza fonte** (badge "Nessuna fonte raggiungibile" di `FavoriteSourceHealthStore`).

- [ ] **P5 · Scaffali e stati che fanno qualcosa: notifiche** 🔎 — Impatto Medio · Sforzo Medio
  - Oggi le notifiche dei nuovi capitoli sono un interruttore unico (`setFavoriteNotificationsEnabled`, [MangaViewModel.kt:919](android-app/app/src/main/java/com/lorenzo/mangadownloader/app/MangaViewModel.kt#L919)). Proposta: per ogni scaffale un interruttore "Notifiche nuovi capitoli" (es. silenziare "Per dopo"), e per gli stati una regola fissa come Mihon: **Abbandonato** e **Completato** non notificano e il worker non li controlla (meno richieste alle fonti).

- [ ] **P6 · Stato sincronizzato con AniList** 🔎 — Impatto Basso-Medio · Sforzo Medio · rinviabile
  - Oggi l'app spinge su AniList solo In lettura/Completato a fine capitolo ([AniListController.kt:478](android-app/app/src/main/java/com/lorenzo/mangadownloader/app/AniListController.kt#L478)). Ora che lo stato si forza a mano, forzare In pausa/Abbandonato potrebbe aggiornare anche AniList, e collegando una serie si potrebbe importarne lo stato. Utile solo a chi ha l'account collegato.

- [ ] **Scartato per ora · Download automatico dei nuovi capitoli per scaffale** 🔎 — Sforzo Alto
  - Oggi il download automatico scarica solo i capitoli successivi mentre leggi ([ReaderController.kt:719](android-app/app/src/main/java/com/lorenzo/mangadownloader/app/ReaderController.kt#L719)); scaricare in background i nuovi capitoli di uno scaffale vorrebbe dire un worker nuovo, spazio e batteria. Da riconsiderare dopo P5.

---

## ⚙️ Impostazioni (analisi del 2026-11-30)

> Fatti su `dev` il 2026-11-30 (dopo il mockup): riepiloghi su una riga, Backup e ripristino, Gestisci memoria con "Libera", sincronizzazione AniList nascosta senza account, colori dinamici solo da Android 12, "Dimensione delle card", tab Home ripristinata dopo il tutorial, "Connetti" tonale, titoli dei numeri più corti, ricerca che porta alla voce. Luminosità e rotazione sono uscite dai Labs il 2026-12-13. Resta la decisione qui sotto.

- [ ] **Titolo grande allineato a sinistra** 🔎 🎨 — Impatto Basso · Sforzo Medio
  - Il mockup lo usa, ma la barra in alto è la stessa per tutte le schermate: si decide per tutta l'app, non solo per le Impostazioni.

---

## 🔐 Sicurezza e distribuzione larga

> Audit esterno verificato il 2026-10-26 sul branch `dev`. Restano i P2.

- [ ] **Da verificare sul telefono (fix del 2026-10-26)** ✅ — Impatto Alto · Sforzo Basso
  - Login AniList: il redirect deve riportare lo `state` passato in `authorizationUrl()` ([AniListTracking.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/anilist/AniListTracking.kt)). Se AniList non lo restituisce, il collegamento si rompe per tutti: va provato prima della release.
  - Blocco del PIN dopo un riavvio, filtro adulti su preferiti e download già presenti, fonti col nuovo User-Agent.

- [ ] **P2 · Canale aggiornamenti legato al repo GitHub** 🔎 — Impatto Medio · Sforzo Medio
  - Il feed (`update-stable.json` / `update-preview.json`, asset della release `update-feed`) e gli APK stanno nel repo. Un'app di scraping molto diffusa può ricevere una segnalazione DMCA: se il repo sparisce, le app installate restano senza aggiornamenti. Far puntare l'URL del feed ([AppUpdateManager.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/update/AppUpdateManager.kt) `updateFeedUrl`) a un dominio proprio lascia una via d'uscita.

---

## ✨ Feature (ordinate per resa con tanti utenti)

- [ ] **Novità in inglese** ✅ — Impatto Medio · decisione. L'app è tradotta, ma chi la usa in inglese legge in italiano la schermata "Novità" e le note dell'aggiornamento, che vengono da `CHANGELOG.md`; i messaggi di manutenzione di `sources.json` gli appaiono generici. Serve un secondo changelog in inglese (e un campo in più in `update-stable.json` e `sources.json`) da scrivere a ogni release.
- [ ] **MangaDex come fonte** — Impatto Alto (scan in italiano, API ufficiale) · Sforzo Medio (skill `add-manga-source`). Rispettare le regole dell'API: User-Agent identificabile e limiti di richiesta.
- [ ] **Esporta in Download / cartella scelta con SAF** — Medio/Medio. Oggi i `.cbz` stanno in `Android/data` e si perdono disinstallando l'app.
- [ ] **Download automatico dei nuovi capitoli dei preferiti** (solo Wi-Fi e in carica) — Medio/Medio, si appoggia a `FavoriteUpdatesWorker`.
- [ ] **Silenziare un preferito / scegliere la frequenza del controllo** — Basso/Basso.
- [ ] Rinviabili: incognito, deep link alle fonti, tasti volume nel reader, ritaglio dei bordi, seppia, scorrimento automatico, altri tracker (MAL, Kitsu), backup periodico.

---

## 🟡 Affidabilità & test mancanti

- [ ] **Alimentare il `CrashReporter`/log sugli errori di parsing** 🔎
  - Dove: le source lanciano `IllegalStateException("Nessun capitolo…")` senza dire *quale* selettore è fallito ([MangapillSource.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/sources/MangapillSource.kt)).
  - Perché: un log sul telefono dell'utente non lo vede nessuno; serve che l'informazione arrivi con la segnalazione.
  - Cosa fare: tenere gli ultimi errori delle fonti (fonte, URL, cosa non è stato trovato nella pagina) in un piccolo buffer e allegarli a "Segnala un problema". Impatto Medio · Sforzo Medio.

---

## ⚡ Prestazioni

> Analisi del 2026-12-22, letta sul codice e non misurata: i tempi sono stime. Avvio, liste, rete e download sono già a posto; il margine è nel lettore. La prima voce trovata (le pagine che tornavano alle rotelle a capitolo salvato in cache) è stata riprodotta e corretta lo stesso giorno. Ordine consigliato: dall'alto in basso.

- [ ] **Girare pagina ricalcola i preferiti sul main thread** ✅ — Impatto Medio (Alto col filtro adulti) · Sforzo Basso
  - Dove: `favoriteReadingInfoByKey` e `rememberAdultFilteredState` in [MainActivity.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/MainActivity.kt#L233) dipendono da `readingMemory`, che cambia a ogni pagina letta. Col filtro adulti attivo si rinormalizzano titolo e URL di ogni capitolo mai letto.
  - Stima: 5-12 ms a pagina con 150 preferiti; col filtro circa 100 ms con 3.000 capitoli letti, cioè uno scatto a ogni pagina. Il benchmark non lo vede, perché non carica né preferiti né memoria.
  - Fix: a lettore aperto usare la memoria congelata all'apertura (il lettore non la usa); nel filtro, calcolare le chiavi una volta per serie. Circa 15 righe.

- [ ] **Il capitolo scaricato successivo non è preparato** ✅ — Impatto Medio · Sforzo Basso-Medio
  - `extractReaderPages` ([LibraryRepository.kt](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/library/LibraryRepository.kt#L772)) estrae tutto il CBZ prima di mostrare la prima pagina: 0,1-0,3 s, fino a 1 s per i webtoon pesanti. Fix: estrarlo quando si è vicini alla fine. Serve un `Mutex`: due estrazioni dello stesso capitolo userebbero la stessa cartella `.tmp`.

- [ ] **Strisce webtoon forse sfocate** 🔎 — Impatto Medio · Sforzo Medio · prima riprodurre
  - Coil 3 riduce le immagini più alte di 4096 px invece di fallire, quindi il recupero a blocchi di `ReaderTallPage.kt` non parte. Vale in streaming fino al salvataggio in cache, e sempre per VyManga, dove le pagine non vengono spezzate. Fix: in `onSuccess`, se l'immagine è alta quanto il limite, usare `decodeTallReaderPageChunks`. Costa memoria.

- [ ] **Le prime pagine in streaming si scaricano due volte** ✅ — Impatto Basso-Medio · Sforzo Basso
  - Il salvataggio in cache parte insieme alla lettura e chiede le stesse pagine di Coil: 1-3 MB sprecati e prima pagina più lenta sul primo capitolo aperto con rete mobile. Fix: farlo partire 2-3 secondi dopo.

- [ ] **Un solo file SharedPreferences per impostazioni, preferiti e memoria di lettura** ✅ — Impatto Medio · Sforzo Medio
  - Dove: 16 store del ViewModel condividono `SettingsStore.PREFS_NAME`, compreso [ReadingMemoryStore](android-app/app/src/main/java/com/lorenzo/mangadownloader/data/store/ReadingMemoryStore.kt), che tiene un JSON con una voce per ogni capitolo mai letto, senza tetto. Ogni `apply()` (cambio di un'impostazione, preferito, feed) riscrive su disco l'intero file, memoria di lettura compresa.
  - Misura stimata il 2026-12-22: circa 770 KB ogni 1.000 capitoli letti in streaming. Le scritture sono in background e non si sentono; il costo è all'avvio, dove il file si legge e decodifica sul main thread (60-150 ms ogni 1.000 capitoli). Separare il file da solo non basta: va anche letto fuori dal main thread.
  - Cosa fare: spostare memoria e diario di lettura in un file proprio (o in DataStore), con migrazione una tantum.

---

## 🧹 Snellimento & architettura

> Audit strutturale del 2026-11-15 su `dev` (32.500 righe di codice in 128 file, 14.700 di test in 98 file).
> **Valore** = (Impatto + Rischio) × (6 − Sforzo), ognuno da 1 a 5: più alto, prima si fa.
> Il criterio che ordina tutto: un file grosso costa solo se **cambia spesso**. Per ogni file è indicato in quanti degli ultimi 60 commit è stato toccato.

| Valore | Voce | Impatto | Rischio | Sforzo |
| --- | --- | --- | --- | --- |
| 16 | Store creati a mano in tre posti | 2 | 2 | 2 |
| 12 | Controller "scheda manga" e "preferiti" dal ViewModel | 3 | 3 | 4 |

- [ ] **Rifare il giro `/perf` dopo lo spezzamento di `MainActivity`** ✅ — Impatto Basso · Sforzo Basso
  - Il 2026-11-15 `MangaDownloaderAppContent` è sceso da 923 a 357 righe (`MainActivity.kt` da 1230 a 618): schermate, tab, impostazioni, dialog, permessi notifiche, avvio download e backup stanno in `ui/app/`.
  - La metrica `rootCompose` del benchmark somma il tempo della sola radice (`Metrics.kt`): ora che il `when` delle schermate è un composable a parte, il numero non è più confrontabile col giro precedente. Serve un giro nuovo che faccia da riferimento.

- [ ] **Store creati a mano in tre posti** ✅ — Valore 16
  - Dove: [MangaViewModel.kt:153-170](android-app/app/src/main/java/com/lorenzo/mangadownloader/app/MangaViewModel.kt#L153) (15 store), [FavoriteUpdatesWorker.kt:72-136](android-app/app/src/main/java/com/lorenzo/mangadownloader/FavoriteUpdatesWorker.kt#L72) (12 store, più la stessa `FavoritesSeriesMigration` con gli stessi 6 argomenti), `ReadingWidget.kt` (3).
  - Cosa fare: una classe `AppStores(context)` con gli store come proprietà `lazy` e `migrateFavorites()`. Non è un framework DI (scartato, vedi 📦): è un solo file che toglie la duplicazione e rende impossibile dimenticare la migrazione in un nuovo punto d'ingresso.

- [ ] **Estrarre i controller "scheda manga" e "preferiti" dal ViewModel (2096 righe)** ✅ — Valore 12
  - Già estratti: `ReaderController` (1380 righe), `AniListController`, `HomeFeedController`, `AppUpdateController`, `ParentalControlController`, `TutorialController`. Il ViewModel era a 4300 righe.
  - Restano, per dimensione: **scheda e scelta della fonte** (`selectSeries`, `loadSourceOptions`, `switchSource`, `selectManga` da 161 righe, `showMangaInfo`, `toggleFavorite`) → **preferiti e scaffali** → **ricerca aggregata** (`runAggregatedSearch`). Impostazioni e stato UI stanno già in `AppSettings.kt` e `MangaUiState.kt`.
  - Il ViewModel è toccato in 10 degli ultimi 60 commit: conviene farlo quando si rimette mano alla scheda manga, non come lavoro a sé.
  - Insieme, schermata per schermata: sotto-stati al posto di `MangaUiState` intero e meno parametri sulle schermate (`SettingsScreen` ne ha 44). Da soli non valgono il diff.

---

## 📦 Librerie

> Versioni lette il 2026-11-30 dai metadati di Google Maven e Maven Central. Quel giorno: AGP 9.5.3, Gradle 9.9.3, Compose BOM 2026.11.01 (porta Material3 1.5.0 stabile, che ora prende la versione dal BOM, e chiede `compileSdk` 37.1), lifecycle 2.11.1. Tutto il resto era già all'ultima stabile, tranne Robolectric (qui sotto).

- [ ] **Robolectric 4.17 e 4.18 mandano in crash il processo dei test su Windows** ✅ — Impatto Basso · Sforzo Basso
  - Il 2026-10-26 sono state aggiornate le altre librerie: Kotlin 2.4.21, Gradle 9.8.2, Material3 `1.5.0-beta02`, OkHttp 5.5.1, `kotlinx-serialization-json` 1.12.0. Robolectric è rimasta alla 4.16.1, perché con la 4.17 il test executor si chiude con `0xC0000409` (crash nativo, non un test fallito); con la 4.16.1 passano 697 test su 697.
  - Causa (verificata il 2026-10-26): la 4.17 porta `nativeruntime-dist-compat` 1.0.19, che per la prima volta implementa in nativo `BitmapRegionDecoder` (la 1.0.18 della 4.16.1 non contiene `nativeDecodeRegion`). Sulla DLL Windows quel codice è rotto: `BitmapRegionDecoder.newInstance` lancia `UnsatisfiedLinkError` su `BitmapRegionDecoderNatives.nativeNewInstance`, e nel percorso reale manda in crash la JVM. Colpisce solo i 3 test di [TallPageNormalizerTest](android-app/app/src/test/java/com/lorenzo/mangadownloader/ui/reader/TallPageNormalizerTest.kt) che spezzano davvero l'immagine. A quella data non c'era nessuna issue upstream.
  - Scelta: si resta sulla 4.16.1. Sulla nostra configurazione la 4.17 non porta niente: gli SDK 36/37 richiedono Java 21, e i test girano con Java 17.
  - Riprovato il 2026-11-15 con la 4.18 e il 2026-11-30 con la 4.18.1 (`nativeruntime-dist-compat` 1.0.20): stesso crash `0xC0000409` su `TallPageNormalizerTest`.
  - Cosa fare: riprovare a ogni nuova versione. Per verificare basta lanciare `TallPageNormalizerTest` su Windows.

- [ ] **Sentry per i crash** 🔎 — Impatto Alto con molti utenti · Sforzo Medio · l'informativa privacy e il consenso ci sono (`PRIVACY.md`, da aggiornare se si adotta)
  - `io.sentry:sentry-android` 8.61.1 + plugin Gradle (carica la mappa R8).
  - Cosa porta: crash raggruppati e deduplicati, stack trace decodificati, breadcrumb, versione e dispositivo. I crash mandati via Worker su Trello invece aprono una card ciascuno: con molti utenti la board si riempie di doppioni.
  - Condizioni: invio solo con consenso, regione dati UE, niente titoli o percorsi nei dati extra. Controllare la quota del piano gratuito prima di scegliere.

- [ ] **Chucker** (`debugImplementation`, 4.3.1) — Impatto Basso · Sforzo Basso. Mostra sul telefono le richieste HTTP delle fonti quando un sito si rompe.

- [ ] **Test HTTP delle fonti** con MockWebServer3 5.5.0 (stessa versione di OkHttp): retry, Referer, 404, risposte troncate. Roborazzi 1.77.0 e Turbine 1.2.1 solo se servono davvero (regressioni di UI, test sui Flow).

- [ ] **`okhttp-dnsoverhttps`** (modulo ufficiale di OkHttp, stessa versione 5.5.1) 🔎 — Impatto Alto *se* i blocchi ci sono · Sforzo Basso
  - Oggi l'app usa il DNS dell'operatore (nessuna configurazione DNS in `SharedHttpClient`). In Italia i siti pirata vengono bloccati proprio a livello DNS su ordine AGCOM, e MangaWorld ha già avuto un procedimento (delibera 86/21/CSP). Mihon offre la stessa opzione.
  - Cosa fare: un'impostazione "DNS sicuro" (spento / Cloudflare / Google), circa 40 righe. Prima va verificato su una SIM italiana che una fonte sia davvero bloccata: senza blocco non serve.

- Confronto con Mihon (catalogo delle sue dipendenze letto il 2026-11-16): usa SQLDelight, un framework DI, Voyager, Apollo, RxJava, QuickJS e Firebase Crashlytics. Sono le stesse famiglie già scartate qui sotto, e servono a un'app con centinaia di estensioni di terzi. Per 8 fonti scritte in casa le scelte fatte restano giuste: a questa app non mancano librerie.

- Valutate e **scartate**, a oggi:
  - **`okhttp-brotli`**: una riga, ma fa risparmiare pochi KB sulle pagine HTML. Non si sente.
  - **QuickJS**: serve solo se una fonte nasconde gli URL delle immagini dietro JavaScript.
  - **Telephoto**: provata nel reader il 2026-09-23 e scartata. Serve solo nel reader a pagine, mentre `TallPageNormalizer`/`ReaderTallPage` restano indispensabili nel verticale.
  - **Tink / `security-crypto` / `datastore-tink`**: scartate (la voce sul backup in 🔐 a cui questa riga rimandava non è più nel file).
  - **Apollo Kotlin** per AniList: plugin, schema e codice generato per poche query scritte a mano. Il guadagno non giustifica il costo.
  - **kotlinx-collections-immutable**: lo strong skipping è attivo, e il costo misurato delle ricomposizioni è già stato giudicato non percepibile.
  - **Detekt 1.23.x** 🔎: è pensato per Kotlin più vecchi del 2.4. Se serve analisi statica, meglio `compose-lint-checks` come `lintChecks` di Android Lint.
  - **LeakCanary 3.0-alpha**, **ACRA**, **estensioni Mihon/Tachiyomi** (eseguirebbero codice di terzi e annullerebbero la verifica della firma).
  - **DataStore** per le prefs che crescono: la variante Preferences riscrive comunque l'intero file a ogni modifica, quindi non risolve il problema; separare i file basta.
  - **Room**: sarebbe lo strumento giusto *se* si spostassero posizioni/letto per capitolo e memoria di lettura in un DB. Costa plugin KSP e migrazione dei dati, per un guadagno che si sente solo con migliaia di capitoli.
  - **Hilt/Koin**: l'app crea a mano ~16 store e 2 repository condivisi; un framework DI aggiungerebbe codice generato e build più lente senza togliere complessità vera. Per dividere il ViewModel basta lo schema a controller già in uso. (Riconfermato il 2026-10-26.)
  - **Room / DataStore 1.3.0**: riconfermato. L'argomento dell'audit sul ripristino non atomico è vero, ma tutti gli store stanno in un unico file di prefs: un solo `Editor` per l'intero restore lo rende atomico senza database 🔎.
  - **Navigation Compose / Navigation 3 (1.2.0)**: la navigazione a flag regge (priorità centralizzata in `Screen.kt`, testata). Da riconsiderare solo se le schermate crescono ancora.
  - **`material-icons-extended`** (81 icone usate su migliaia): R8 elimina il resto in release, quindi l'APK non ne soffre; pesa solo sulle build debug. Passare ai drawable Material Symbols è pulizia, non prestazioni.
