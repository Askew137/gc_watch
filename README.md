# GC Watch 🧭

Offline geocaching navigátor pro **OnePlus Watch 2** (Wear OS 4) s companion aplikací pro Android.

## Funkce
- 🗺️ Offline vektorové mapy (Mapsforge `.map` soubory)
- 📍 Přímý přístup k L1+L5 GPS hardware hodinek (bypass Bluetooth tellhering)
- 🧭 Duální rozhraní: **Mapa** ↔ **Kompas/Radar**
- 🎯 Cíl z odkazu `geo:` (c:geo apod.): na mapě značka a vzdušná čára; jedním tlačítkem přepínáš vzdušná čára → trasa → jen cíl (trasu pěšky spočítá telefon z dat BRouteru a pošle ji hodinkám automaticky po příchodu cíle)
- 📤 **Sdílet → GC Watch** z Google Map, Mapy.com (mapy.cz) a dalších: telefon z textu nebo odkazu vyčte souřadnice a pošle je do hodinek jako cíl (krátké odkazy vyžadují internet; u míst z Mapy.com může jít jen o střed sdílené mapy, telefon na to upozorní)
- 🌙 Night Red mód pro zachování tmavého vidění
- 🔄 Synchronizace nastavení mezi hodinkami a telefonem
- ⬆️ Aktualizace jedním tlačítkem: telefon při otevření zjistí nový GitHub Release, stáhne obě APK, pošle hodinkovou na hodinky a nainstaluje se; potvrzuje se na hodinkách i telefonu (viz „Vydání nové verze“)

## Požadavky

| | Verze |
|---|---|
| Android Studio | Ladybug nebo novější |
| JDK | 17 (Temurin doporučen) |
| Android SDK | API 35 |
| Wear OS | 3+ (API 30+) |
| Kotlin | 2.0.21 |

## Rychlý start

```bash
# 1. Klonuj repozitář
git clone https://github.com/Askew137/gc_watch.git
cd gc_watch

# 2. Otevři v Android Studio (automaticky nastaví Gradle wrapper)
# NEBO inicializuj wrapper ručně (vyžaduje Gradle 8.9+ na PATH):
gradle wrapper --gradle-version=8.9

# 3. Build
./gradlew :mobile:assembleDebug :wear:assembleDebug
```

## Stažení map

Vrstevnice a turistické značky se zapínají v hodinkách každé zvlášť (Menu → Mapy, výchozí stav vypnuto) a potřebují mapu, která je obsahuje, tedy z OpenAndroMaps (stažený `.zip` je potřeba rozbalit a přidat soubor `.map`). V Menu → Vzhled se vybírá vzhled mapy: klasický, světlý, turistický (barvami podle turistické mapy Mapy.com), Geocaching (podle mapy Trails z geocaching.com: článkované cestičky, tečkované podchody, šedé ikony), tmavý (na šero, šetří baterku), GC tmavý (Geocaching na tmavém podkladu) nebo noční (červený).

V Menu → Mapy se mapy buď vybírají samy podle polohy, nebo se zaškrtávají ručně; v seznamu je vidět, které se na zobrazeném místě používají. Mapa jedné země může sahat i za hranici: česká z OpenAndroMaps obsahuje i kus Saska. Tužkou se mapa přejmenuje, v hodinkách i v telefonu; druhá kopie se přejmenuje sama, nejpozději až se telefon s hodinkami spojí.

Ve Vzhledu se zapínají i čísla domů (výchozí stav vypnuto). **Body zájmu** mají v Menu vlastní záložku: 56 typů ve čtyřech sekcích (jídlo a obchody, služby, výlety a kultura, doprava), každý se zaškrtává zvlášť. Výchozí je to, pro co má ikonu mapa geocaching.com; navíc jdou zapnout třeba lavičky, přístřešky, parkoviště nebo závory. Tlačítko úplně dole vrátí výchozí výběr. Semafory se nekreslí nikdy, noční mapa nekreslí body zájmu ani čísla domů.

- **Klepnutí na ikonu** ukáže, co to je a jak je to daleko; tlačítkem na kartě se tam dá navigovat.
- **Dlouhé podržení** kdekoli na mapě vybere vlastní bod se stejnou kartou.
- **Klepnutí na cíl** nabídne jeho zrušení. Kartu zavře gesto zpět nebo klepnutí jinam.

Aplikace se ukončuje v Menu na první záložce (ikona vypnutí); gesto zpět na mapě schválně nedělá nic, aby nepřekáželo při posouvání.

Kompas ukazuje pod vzdáleností přesnost GPS. Některé hodinky (OnePlus Watch 2) ji aplikacím neříkají a hlásí pořád 125 m; tam ji aplikace odhaduje sama z počtu, rozložení a síly signálu družic a označuje ji „≈“.

O trasu si hodinky řeknou telefonu hned po zvolení cíle, takže je připravená, než ji tlačítkem vlevo nahoře zobrazíš.

Aplikace na telefonu obsahuje průvodce. Potřebuješ soubor s mapou (a pro trasy navigační data):

| Soubor | Použití | Zdroj |
|--------|---------|-------|
| `*.map` (Mapsforge) | Offline mapa na hodinkách | [OpenAndroMaps.org](https://www.openandromaps.org) nebo [BBBike.org](https://extract.bbbike.org) |
| `*.rd5` (BRouter) | Navigační data pro trasy, jen v telefonu (po dlaždicích 5°×5°, ~100 MB) | stáhne aplikace sama z [brouter.de](https://brouter.de/brouter/segments4/) |

Dlaždice se stahují ve frontě na pozadí (i se zavřenou aplikací), na mobilních datech se aplikace nejdřív zeptá a u dlaždic starších o víc než 30 dní oproti serveru nabídne aktualizaci. Trasy k mapě zůstanou v seznamu i po jejím odebrání z telefonu.

## Struktura projektu

```
├── core/
│   ├── model/          – Sdílené datové třídy (Waypoint, AppConfig, ...)
│   └── communication/  – Protobuf serializace, MessagePaths konstanty
├── mobile/             – Android companion app (geo: intent, mapy, routing)
└── wear/               – Standalone Wear OS aplikace
```

## Licence
MIT

Ikony v `wear/src/main/resources/assets/symbols/gcw` jsou upravené ze sady [Maki](https://github.com/mapbox/maki) (CC0).

## Vydání nové verze

1. V `gradle.properties` zvyšte `gcwatch.versionName` a `gcwatch.versionCode` (platí pro telefon i hodinky).
2. Commit, push, počkejte na zelené CI.
3. GitHub Release s tagem `v<versionName>` (např. `v1.0.1`): CI přiloží podepsané `mobile-release.apk` a `wear-release.apk` (secrets `GCWATCH_KEYSTORE_*`).

Aplikace na telefonu pak nabídne **Update phone + watch**. Podmínky:
- jednorázově povolit GC Watch „Instalovat neznámé aplikace“ na telefonu i na hodinkách (na hodinkách tam vede tlačítko „Povolit instalaci“ ve výzvě k aktualizaci; když hodinky takové nastavení nemají, jde to přes `adb shell appops set com.askew137.gcwatch REQUEST_INSTALL_PACKAGES allow`),
- hodinky musí být připojené; instalaci potvrzujete na obou zařízeních (Android to vyžaduje; Play Protect může nabídnout sken – vyberte „Install without scanning“),
- aktualizace funguje jen s APK podepsanými stejným klíčem.

APK jde do hodinek přes místní Wi-Fi jako mapa: telefon nejdřív probudí aplikaci v hodinkách, nabídku podle potřeby opakuje a teprve potom zkusí pomalé Bluetooth. Když to hodinky nedostanou, telefon se aktualizuje sám a hodinky se doženou tlačítkem pro sjednocení verzí.

**Soulad verzí:** telefon se při otevření zeptá hodinek na verzi. Liší-li se (nebo hodinky neodpoví), ukáže upozornění s tlačítkem „Bring both to the same version“, které stáhne release té novější verze a aktualizuje jen ten zařízení, které je pozadu. Zprávy mezi telefonem a hodinkami se totiž při změně formátu u jiné verze nemusí dát přečíst.

**Pojistka proti špatné verzi:** release nejdřív vydejte jako **pre-release** (volba „Set as a pre-release“). Updater používá `releases/latest`, který pre-release neodvrací, takže o něm aplikace neví. Nainstalujte ho ručně na svá zařízení, vyzkoušejte, a teprve potom ho v GitHubu přepněte na „latest“. Android nedovoluje vrátit starší verzi bez odinstalace, takže opravou špatné verze je vždy vyšší verze.

Test bez GitHubu: `-Pgcwatch.updateUrl=http://10.0.2.2:8000/latest.json` (debug build, JSON ve tvaru GitHub API `releases/latest`).
