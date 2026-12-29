# TKOlymp

Mobilní aplikace pro TK Olymp — taneční klub. Postavena na **Kotlin Multiplatform** s **Compose Multiplatform** UI, cílí na Android a iOS z jediné sdílené codebase.

---

## Technologie

| Oblast | Technologie |
|---|---|
| Jazyk | Kotlin 2.5.0, Swift (iOS host, widgety, Siri) |
| UI | Compose Multiplatform 1.13.0 + Material 3; na iOS nativní ovládací prvky Apple |
| Síť | Ktor 3.6.3 (GraphQL přes OkHttp/Darwin) |
| Serializace | kotlinx-serialization 1.13.0 |
| Datum/čas | kotlinx-datetime 0.9.1 |
| Navigace | Jetpack Navigation Compose |
| Android widgety | Glance (App Widgets) + WorkManager |
| iOS widgety | WidgetKit + ActivityKit (Live Activities) |
| Telemetrie | Firebase (Android: Messaging, Analytics, Crashlytics; iOS: Analytics) |
| Build | Gradle 9.9.4, Android Gradle Plugin 9.5.3 |
| Android min / target / compile SDK | 31 / 37 / 37 |
| iOS | 18.2+ (iPhone i iPad) |

---

## GraphQL dotazy a schéma

API (`https://tkolymp.cz/graphql`) nemá verzování, proto jsou dotazy v samostatných souborech a hlídá je CI.

- **Dotazy:** `shared/src/commonMain/graphql/operations/<Operace>.graphql` (jeden soubor = jedna operace, název souboru = název operace). Gradle task `:shared:generateGraphQlOperations` z nich při buildu vygeneruje konstanty `GraphQlOperations.<Operace>` — v Kotlinu se nikde nepíšou dotazy jako řetězce.
- **Schéma:** `shared/src/commonMain/graphql/schema.graphql` (SDL z introspekce).
- **Nástroje:** `tools/graphql` (Node 22+, `graphql-inspector` + `graphql-js`).

```bash
# Aktualizace uloženého schématu z živého endpointu (curl) – pak zkontroluj `git diff` a commitni
tools/graphql/update-schema.sh

# Validace všech dotazů proti uloženému schématu + výpis použitých deprecated polí
tools/graphql/check.sh
FAIL_ON_DEPRECATED=1 tools/graphql/check.sh      # použití deprecated pole = chyba

# Porovnání živého schématu s uloženým (breaking / dangerous / safe, nové deprecated, dotazy vs. živé schéma)
tools/graphql/schema-drift.sh
```

CI (`.github/workflows`): `android.yml` běží při push/PR do `main` (kompilace, testy `shared`, lint zatím jen informativně). `graphql-validate.yml` běží při push/PR (validace + kompilace), `graphql-schema-drift.yml` denně v 05:17 UTC a selže při breaking změně schématu nebo když by dotazy aplikace nebyly platné proti živému schématu. Souhrn je v „Job summary“ běhu.
`tools/graphql/known-invalid.txt` obsahuje dotazy, které živé schéma už odmítá — CI je přeskakuje a ohlásí varováním; po opravě řádek smaž.

---

## Architektura

Projekt je rozdělen do čtyř Gradle modulů:

### `shared`
Sdílená business logika (Android + iOS) — platformově nezávislá, nikdy neimportuje Android/UI třídy. Obsahuje:
- **Services** — jedno rozhraní + jedna implementace na doménu, např. `AuthService`, `UserService`, `EventService`, `PeopleService`, `ClubService`, `AnnouncementService`, `NotificationService`, `PaymentsService`, `RegistrationService`, `CompetitionsService`, `PersonalEventsService`, `AchievementsService`, `CampScheduleService`, `FeedbackService`, `SystemCalendarService`
- **ViewModels** — jeden ViewModel na každou obrazovku (sdílený mezi Android a iOS), implementuje `ViewModelState`
- **Network** — `GraphQlClientImpl` (Ktor); Android engine je OkHttp s certificate pinningem na `tkolymp.cz`, iOS používá Darwin
- **`CacheService`** — in-memory LRU cache (max 200 položek, výchozí TTL 5 minut)
- **Storage** — `TokenStorage`, `UserStorage`, `OnboardingStorage`, `LanguageStorage`, `CalendarPreferenceStorage`, `OfflineDataStorage`, `NotificationStorage` (na Androidu přes knihovnu `ksafe`)
- **Offline sync** — `OfflineSyncManager` stahuje data při startu a po přihlášení
- **Error reporting** — `ErrorReporter` automaticky odesílá zachycené i fatální chyby jako bug report
- **`ServiceLocator`** — DI entry point (read-only fasáda nad `AppContainer`)

### `composeApp`
Compose UI vrstva pro Android i iOS (`iosArm64`/`iosSimulatorArm64`). Obrazovky jsou co nejtenčí, veškerá logika je v `shared`. Platformně specifický kód je v `androidMain`/`iosMain`.

**Hlavní záložky:** Přehled, Kalendář (s přepínačem na timeline), Nástěnka, Události, Ostatní.

**Funkce:**
- Onboarding, přihlášení, souhlas se zpracováním údajů, interaktivní tutoriál, přepínání mezi propojenými osobami
- Události: detail, registrace, rozpis, osobní události (vlastní trénink)
- Lidé, skupiny, tréninkové skupiny, páry, trenéři a lokace
- Žebříček, statistiky se sdílecí kartou, úspěchy
- Soutěže: plán soutěží, výsledky, taneční organizace a jejich akce, informace o tancích
- Platby včetně QR platby
- Rozpis soustředění z fotky (rozpoznání mřížky a textu)
- Čárový/QR kód (např. ČSTS ID) se zvýšením jasu displeje
- Oznámení a připomínky, narozeninová oznámení
- Nastavení, jazyk, profil, změna hesla, novinky ve verzích, upozornění na aktualizaci, zpětná vazba
- Offline režim se synchronizací dat
- Jazyky: čeština, slovenština, angličtina, němčina, slovinština, ukrajinština, vietnamština a „brainrot“

**Pro trenéry a správce (podle oprávnění):** zápis docházky, vytváření a úprava událostí včetně sérií, správa příspěvků na nástěnce (plánované zveřejnění, přílohy), přehled kolizí událostí.

**Widgety (Android i iOS):** nejbližší událost, moje události, narozeniny, další soutěž, nástroje.

**Pouze Android:** push notifikace (Firebase Cloud Messaging), Crashlytics, dlaždice kalendáře v rychlém nastavení.

**Pouze iOS:** widget na zamykací obrazovku, ovládací prvky v Ovládacím centru, Live Activities s průběhem tréninku, Siri zkratky.

### `androidApp`
Instalovatelný Android shell — `applicationId`, verze, podepisování, `BuildConfig` pole. Obsahuje pouze `TKOlympApplication` a závisí na `composeApp`, `shared` a `appRes`.

### `appRes`
Sdílené Android zdroje (ikony, `strings.xml`, manifest bity) používané modulem `androidApp`.

---

## Spuštění

### Android

```bash
./gradlew :androidApp:assembleDebug
```

APK se nachází v `androidApp/build/outputs/apk/debug/`.

Instalace na zařízení/emulátor:

```bash
adb install androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

### iOS

Vyžaduje macOS s Xcode.

1. Otevřete `iosApp/iosApp.xcodeproj` v Xcode.
2. Vyberte simulátor a spusťte `Run` (⌘R). Kotlin framework se sestaví automaticky v rámci buildu (`:composeApp:embedAndSignAppleFrameworkForXcode`).

### Testy

```bash
# Testy shared modulu (commonTest, spuštěné na JVM proti android targetu)
./gradlew :shared:testAndroidHostTest

# Testy na iOS simulátoru (macOS/Xcode, i bez Android SDK)
./gradlew :shared:iosSimulatorArm64Test

# Testy napříč všemi targety (android host + iOS simulátor; iOS větev vyžaduje macOS/Xcode)
./gradlew :shared:allTests

# Lint
./gradlew :androidApp:lintDebug
```

### Lokální konfigurace

`local.properties` (git-ignored) musí obsahovat:
```
api.base.url=https://tkolymp.cz/graphql
tenant.id=<club-tenant-id>
```

Pro podepsaný release build (`:androidApp:assembleRelease`/`bundleRelease`) je potřeba navíc:
```
release.keystore.path=/absolute/path/to/upload-keystore.jks
release.keystore.password=<keystore password>
release.key.alias=<key alias>
release.key.password=<key password>
```

---

## Struktura projektu

```
TKOlympApp/
├── androidApp/                  # Instalovatelný Android shell (BuildConfig, signing)
├── appRes/                      # Sdílené Android zdroje (ikony, strings.xml)
├── composeApp/                  # Compose UI (Android + iOS)
│   └── src/
│       ├── androidMain/kotlin/  # MainActivity, widgety, OCR, platformní implementace
│       ├── iosMain/kotlin/      # iOS entry point, nativní prvky Apple, platformní implementace
│       └── commonMain/kotlin/   # Obrazovky, navigace (AppContent.kt), téma, komponenty
├── shared/                      # Sdílená business logika (Android + iOS)
│   ├── src/commonMain/graphql/  # GraphQL schéma a dotazy
│   └── src/commonMain/kotlin/com/tkolymp/shared/
│       ├── auth/, user/         # Autentizace, uživatel
│       ├── event/, personalevents/, competitions/, registration/, campschedule/
│       ├── people/, club/, achievements/
│       ├── attendance/, management/  # Docházka a správa (trenéři)
│       ├── competitionplan/, competitivedata/, danceinfo/
│       ├── calendar/            # Kalendář + kolizní algoritmus
│       ├── announcements/, notification/, feedback/
│       ├── payments/, systemcalendar/, appearance/, device/, tutorial/
│       ├── changelog/, update/, widget/, files/, legal/, integrity/
│       ├── network/             # GraphQL klient (Ktor)
│       ├── storage/, cache/     # Lokální úložiště, in-memory cache
│       ├── sync/                # Offline sync (OfflineSyncManager)
│       ├── errorreporting/      # Automatické hlášení chyb
│       ├── language/            # Lokalizace (AppStrings, překlady)
│       ├── viewmodels/          # ViewModels (sdílené)
│       └── ServiceLocator.kt    # Dependency injection
├── iosApp/                      # iOS projekt v Xcode
│   ├── iosApp/                  # Swift host, Siri zkratky, Live Activities
│   ├── Shared/                  # Kód sdílený appkou a widgety
│   └── TKOlympWidgets/          # Widgety, ovládací prvky, Live Activity
├── tools/graphql/               # Validace a aktualizace GraphQL schématu
├── docs/                        # Pokyny a audity
└── gradle/
    └── libs.versions.toml       # Centrální správa závislostí
```

---

## Přidání závislosti

1. Přidejte verzi a alias do `gradle/libs.versions.toml`.
2. Odkazujte se na ni přes `libs.<alias>` v příslušném `build.gradle.kts`.

```toml
# gradle/libs.versions.toml
[versions]
myLib = "1.2.3"

[libraries]
my-lib = { module = "com.example:mylib", version.ref = "myLib" }
```

---

## Konvence

- Veškerá business logika patří do `shared/src/commonMain` — obrazovky jsou co nejtenčí.
- Nové služby zakládejte do příslušného subpackage v `com.tkolymp.shared.*` (rozhraní + implementace).
- Platformně specifický kód umístěte do `androidMain` / `iosMain`.
- Nikdy nepoužívejte hardcoded verze závislostí — pouze aliasy z `libs.versions.toml`.

Podrobnější pokyny pro AI asistenty (Claude Code) najdete v [`CLAUDE.md`](CLAUDE.md).
