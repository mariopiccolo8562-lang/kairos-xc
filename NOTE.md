# NOTE — App XC · rete e sicurezza (ramo `sicurezza`, verso la 3.5.0)

Lavoro SOLO in locale su questa copia (`/private/tmp/claude-501/s/927703171041/scratchpad/xc-src`). Nessun push, `versione.txt`
non toccato (3.4.59). Commit locali piccoli sul ramo `sicurezza`. Tutti i percorsi sotto sono relativi a
`app/src/main/java/com/kairos/xc/` salvo dove scritto.

## Stato
| Punto | Stato | Dove |
|---|---|---|
| A · niente chiaro | fatto | `res/xml/network_security_config.xml:8`, `AndroidManifest.xml:43`, `NetPolicy.kt` (nuovo), `Panel.kt` `Playlist.fixUrl` (→ `NetPolicy.fix`), `State.allowHttp` + `State.parse`, `Http.kt:23-27` (rifiuto http e redirect https→http), `Players.kt:93`, `PlayerActivity.kt` `Play.liveUrls/movieUrl/vod/resume` e `onPlayerError` (messaggio chiaro + un tentativo https), `VlcActivity.kt` `play()`, `Epg.kt:48` e `sourceUrls` |
| B · nome anonimo | fatto | `Ua.kt` (nuovo), `Http.kt` `UA` / `UA_PANEL` / parametro `ua`, `Panel.post` (solo lì `UA_PANEL`), `SpeedTest.kt:96`, `Remote.streamUa` vale anche per `Http.open`; `register` manda anche `ver` |
| C · segreto vero | fatto lato app | `Store.kt` `init/newIdentity/secret/rekey*`, `Rekey.kt` (nuovo), `Panel.rekey`, chiamata in `Pulse.refresh`; contratto in `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-REKEY.md` (il collega di Kairos Control implementa la rotta) |
| D · VPN fail-closed | fatto | `VpnGate.kt` (nuovo), `Vpn.kt` `awaitForced(): Boolean`, `restart/fallen/retryR`, `apply` (stato REALE a `DnsShield.sync`, `DnsShield.stop()` prima della WireGuard), `onStateChange DOWN → Vpns.fallen()`; chiamanti: `Sync.kt` `run()`+`markFailed` (riprova 20 s, `vpnWaiting`), `PlayerActivity.kt` `tune()`/`startVod()` (`vpnRetryR` 5 s), `LiveActivity.kt` anteprima, `Remote.kt` speed test, `HomeActivity.kt` `showSync`; `vpn.strict=false` = comportamento di prima |
| E · DNS cifrato | fatto | `PlayerActivity.onPlayerError` → `DnsShield.noteFail`; `DnsShield.report("on")` → `Sync.force(quiet)`; `Pulse.applyState` → `Portals.probe` su thread `net` fuori visione |
| F · aggiornamenti sicuri | fatto lato app | `UpdFeed.kt` `sha/hex/shaOk/mirrorsOk`, `Panel.updFeed`, `Updater.kt` `Upd.sha`, `sha256(File)`, `fetchOne`, `staged`, `ApkCheck.verify` (certificati non leggibili = errore), `Store.updSha`; `.github/workflows/build.yml` scrive `sha256` e `size`; contratto `CONTRATTO-FEED.md` |
| G · pannello spostabile | fatto | `PanelHosts.kt` (nuovo), `Panel.register` (`serverUrl` solo se `PanelHosts.allowed`), `app/build.gradle.kts` `KAIROS_PANEL_HOSTS` → `BuildConfig.PANEL_HOSTS` |
| Privacy nel codice | fatto | `app/build.gradle.kts:8-20`: default neutro `https://api.store-k.download` (dominio «per le app» del Worker, APP_HOSTS), `KAIROS_SERVER_URL_OLD` (riserva per le TV installate, `Panel.fallbacks`), nessun nome di persona; `README.md` link senza utente |
| README / CHANGELOG | fatto | `README.md` (VLC c'è, APK ~45 MB, aggiornamenti dal dominio dei download, variabili), `CHANGELOG.md` voce 3.5.0 |
| Prove JVM | 44 verdi | `NetPolicyTest`, `UaTest`, `PanelHostsTest`, `FeedShaTest`, `RekeyTest`, `VpnGateTest` (nuove) + `UpdFeedTest` |

## Come l'ho provato (su questo Mac non c'è Gradle)
- Java: `/Applications/Android Studio.app/Contents/jbr/Contents/Home` (OpenJDK 25). Nel repository NON c'è `gradlew`, sul Mac non c'è
  `gradle` né `~/.gradle`: `:app:testDebugUnitTest` e `:app:assembleDebug` NON sono stati eseguiti (avrebbero richiesto di
  scaricare Gradle e le librerie). L'APK NON è stato compilato.
- Fatto invece: compilazione con il `kotlinc` di Android Studio (2.4.0) dei file puri (`NetPolicy`, `Ua`, `PanelHosts`, `Rekey`,
  `VpnGate`, `UpdFeed`) e delle 7 classi di prova, ed esecuzione con un mini-runner JUnit 4 (`scratchpad/kt-prova/Runner.kt`):
  **44 prove verdi, 0 rosse**. Comando: vedi «Ripetere le prove» sotto.
- I file che toccano Android (`Panel`, `Store`, `Http`, `Vpn`, `Updater`, `PlayerActivity`, `Sync`, …) sono stati solo riletti con
  attenzione dopo ogni modifica: la compilazione vera la farà la CI (`gradle testReleaseUnitTest assembleRelease`).

### Ripetere le prove
```
cd /private/tmp/claude-501/s/927703171041/scratchpad
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; export PATH="$JAVA_HOME/bin:$PATH"
KC="/Applications/Android Studio.app/Contents/plugins/Kotlin/kotlinc"; JUNIT="/Applications/Android Studio.app/Contents/lib/junit4.jar"
SRC=xc-src/app/src/main/java/com/kairos/xc; TST=xc-src/app/src/test/java/com/kairos/xc
"$KC/bin/kotlinc" -cp "$JUNIT" -d kt-prova/out -jvm-target 17 $SRC/NetPolicy.kt $SRC/Ua.kt $SRC/PanelHosts.kt $SRC/Rekey.kt $SRC/VpnGate.kt $SRC/UpdFeed.kt \
  $TST/NetPolicyTest.kt $TST/UaTest.kt $TST/PanelHostsTest.kt $TST/FeedShaTest.kt $TST/RekeyTest.kt $TST/VpnGateTest.kt $TST/UpdFeedTest.kt kt-prova/Runner.kt
java -cp "kt-prova/out:$JUNIT:$KC/lib/kotlin-stdlib.jar" RunnerKt com.kairos.xc.NetPolicyTest com.kairos.xc.UaTest com.kairos.xc.PanelHostsTest \
  com.kairos.xc.FeedShaTest com.kairos.xc.RekeyTest com.kairos.xc.VpnGateTest com.kairos.xc.UpdFeedTest
```

## Decisioni prese (e perché)
- **allowHttp = solo messaggio chiaro.** Il file di sicurezza della rete si legge all'installazione: nessun «domain-config» a
  runtime. Con `allowHttp` l'indirizzo http resta e, dove il sistema blocca (Android 6+), il cliente legge la frase chiara; su
  Android 5.1 (Fire TV gen 1-2) il chiaro passa davvero perché lì il sistema non lo blocca (`NetPolicy.clearPossible`).
- **Upgrade automatico (proposta I)**: senza `allowHttp`, `http://host:8080` diventa `https://host` PRIMA di provare (non dopo
  un errore): così non si manda mai in rete niente in chiaro. La porta si toglie solo se è una porta tipica del chiaro
  (80, 8080, 8000, 8880, 2082, 2086, 25461); `:8443` resta.
- **UA verso il pannello resta `KairosXC/…`**: il pannello riconosce l'app dallo User-Agent (`worker.js` `appFrom`, riga 15316);
  `register` manda ora anche `ver`. Verso tutto il resto: browser generico o `o.ua`.
- **Default del pannello**: `https://api.store-k.download` è il dominio «per le app» già previsto dal Worker (`APP_HOSTS`,
  4 dicembre 2026). NON ho verificato che il DNS di quel nome sia già attivo: prima di compilare, impostare `KAIROS_SERVER_URL`
  con l'indirizzo vero e `KAIROS_SERVER_URL_OLD` con quello attuale (workers.dev), così le TV installate che non hanno mai
  ricevuto `serverUrl` ricadono su di lui (`Panel.fallbacks`). Allowlist G: `KAIROS_PANEL_HOSTS` + i domini di quelle due variabili.
- **Allowlist solo per i NUOVI serverUrl**: un indirizzo già salvato nelle preferenze (`Store.server`) resta valido come oggi,
  per non far cadere le TV se la variabile fosse incompleta.
- **VPN fail-closed anche all'avvio senza pannello**: la configurazione VPN non è in cache (scelta di sicurezza di prima), quindi
  con `force` e pannello irraggiungibile le TV restano su «Connessione protetta non disponibile · riprovo…» finché il pannello
  risponde. Prima partivano in chiaro. Il pannello può mettere `vpn.strict=false`.
- **DnsShield con VPN**: lo scudo DNS si spegne prima di accendere la WireGuard (un solo VpnService per volta) e riceve «VPN su»
  solo se lo stato reale è `on`/`connecting`.

## Limiti e rischi noti (da dire al titolare)
1. **Segreto nella cassaforte**: se il portachiavi Android perde la chiave (azzeramento del sistema), il segreto nuovo non si
   legge più, l'app ne genera un altro e il pannello risponde `locked` finché il titolare non scollega la TV. Con il segreto derivato
   non succedeva. Dettagli in `CONTRATTO-REKEY.md`.
2. **Dipendenze dal pannello**: senza la rotta `/api/player/rekey` le TV restano col segreto vecchio (funzionano, riprovano ogni
   giorno). Senza `sha256` nel feed gli aggiornamenti funzionano ma i «mirrors» non si ricordano più.
3. **Linee che non rispondono in https**: con «solo https» quelle liste non si caricano (errore di rete, non il messaggio del chiaro,
   perché l'app ha già cambiato l'indirizzo). Il titolare deve pubblicare `https://` (Caddy 443) prima del rollout, come deciso.
4. **epgitalia.tv in https**: non ho verificato che il sito risponda in https; se no, la guida di riserva n. 2 si salta (c'è la n. 1).
5. **VLC e redirect**: libVLC fa la rete da sé: i redirect https→http dentro VLC non li posso vietare; l'app gli dà solo indirizzi
   https e rifiuta quelli http (`VlcActivity.play`).
6. **Non compilato con Gradle** (vedi sopra): possibili errori di compilazione nei file Android non coperti dalle prove pure; la CI
   li mostrerebbe al primo push su un ramo di prova (mai su main).
7. `Updater`: un file degli aggiornamenti vecchio (senza `sha256`) passa ancora, per compatibilità; quando il feed avrà sempre
   l'impronta si può rendere obbligatoria (`UpdFeed.shaOk`: una riga).

## File contratto per i colleghi (fuori dal repository)
- `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-REKEY.md`
- `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-FEED.md`
- `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-STATO.md` (campi `allowHttp`, `vpn.strict`, opzione «solo https»)
