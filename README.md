**Čeština** · [English](README.en.md)

# GC Watch

Offline geocaching v hodinkách. Bod pošleš z telefonu jedním klepnutím a hodinky hned ukážou, kudy k němu: na offline mapě, nebo na kompasu s metry. Aplikace je pro Wear OS a má doprovodnou aplikaci pro telefon s Androidem.

Vyvíjená a zkoušená je na OnePlus Watch 2 (Wear OS 5) a OnePlus Nord 2T.

## Proč vznikla

Potřeboval jsem čtyři věci najednou: poslat bod z aplikace Geocaching tlačítkem **Navigovat**, okamžitě vidět směr, mít mapu offline a přepnout na kompas, který ukazuje metry.

| Aplikace | Offline mapa v hodinkách | Proč mi nestačí |
|---|---|---|
| [Google Mapy](https://play.google.com/store/apps/details?id=com.google.android.apps.maps) | jen mapa, pěší navigace ne | v cíli navigace skončí a bod zmizí, u keše ale hledání teprve začíná |
| [Mapy.com](https://play.google.com/store/apps/details?id=cz.seznam.mapy) | ano (nově) | hodinky jen v předplatném |
| [Locus Map](https://play.google.com/store/apps/details?id=menion.android.locus) | neověřeno | na mých hodinkách se sekal |
| [Komoot](https://play.google.com/store/apps/details?id=de.komoot.android) | ano (nově) | jen předem naplánované trasy, je to hlavně tracker |
| [c:geo Wear](https://github.com/cgeo/cgeo-wear) | ne | jen kompas, vývoj ukončen |
| [WristNav](https://play.google.com/store/apps/details?id=com.wristnav.app) | ano | předání bodu z Geocachingu v popisu nemá |
| [Geooh GO](https://play.google.com/store/apps/details?id=com.mobiltal.geoohGO) | neuvedeno | placená aplikace a k tomu předplatné |

Stav k 31. 12. 2026.

## Co umí

- **Cíl z telefonu:** odkaz `geo:` (Geocaching, c:geo) nebo **Sdílet → GC Watch** z Google Map, Mapy.com a dalších. Krátké odkazy potřebují internet. U míst z Mapy.com může jít jen o střed sdílené mapy, telefon na to upozorní.
- **Offline mapa** ze souborů Mapsforge (`.map`), se sedmi vzhledy.
- **Vzdušná čára → trasa pěšky → jen cíl**, přepíná se jedním tlačítkem. Trasu počítá telefon a při každém dalším zapnutí se přepočítá z aktuální polohy.
- **Kompas** se vzdáleností, přesností GPS a volitelnými světovými stranami.
- **Body zájmu:** 56 typů, klepnutím zjistíš, co to je a jak je to daleko, a můžeš tam navigovat.
- **Vrstevnice a turistické značky**, pokud je mapa obsahuje.
- **Aktualizace telefonu i hodinek** jedním tlačítkem z GitHub Releases.
- Čeština, angličtina a němčina.

## Vzhledy mapy

<table>
<tr><td align="center"><img src="docs/looks/classic.webp" width="180" alt="Klasický"><br>Klasický</td><td align="center"><img src="docs/looks/light.webp" width="180" alt="Světlý"><br>Světlý</td><td align="center"><img src="docs/looks/hiking.webp" width="180" alt="Turistický"><br>Turistický</td><td align="center"><img src="docs/looks/geocaching.webp" width="180" alt="Geocaching"><br>Geocaching</td></tr>
<tr><td align="center"><img src="docs/looks/dark.webp" width="180" alt="Tmavý"><br>Tmavý</td><td align="center"><img src="docs/looks/geocaching-dark.webp" width="180" alt="GC tmavý"><br>GC tmavý</td><td align="center"><img src="docs/looks/night.webp" width="180" alt="Noční"><br>Noční</td></tr>
</table>

Praha, pořád stejné nastavení, jen jiný vzhled. Turistický vychází z barev turistické mapy Mapy.com, Geocaching z mapy Trails na geocaching.com. Tmavý je na šero a šetří baterii, noční je červený kvůli očím přivyklým tmě. Mapová data © přispěvatelé [OpenStreetMap](https://www.openstreetmap.org/copyright).

## Instalace

1. Z [posledního vydání](https://github.com/Askew137/gc_watch/releases/latest) stáhni `mobile-release.apk` a `wear-release.apk`.
2. První soubor nainstaluj do telefonu, druhý do hodinek: přes `adb install`, nebo aplikací typu [Wear APK Install](https://play.google.com/store/apps/details?id=com.wearos.fileexplorer).
3. Na obou zařízeních povol GC Watch „Instalovat neznámé aplikace“. Další verze už telefon nabídne sám a hodinkám je pošle.

Na telefonu i v hodinkách měj stejnou verzi. Když se liší, telefon to pozná a nabídne sjednocení.

## Mapy a data pro trasy

| Soubor | K čemu | Odkud |
|---|---|---|
| `*.map` (Mapsforge) | mapa v hodinkách | [OpenAndroMaps](https://www.openandromaps.org) (i s vrstevnicemi a značkami, `.zip` je potřeba rozbalit) nebo [BBBike](https://extract.bbbike.org) |
| `*.rd5` (BRouter) | výpočet tras, jen v telefonu | stáhne aplikace sama z [brouter.de](https://brouter.de/brouter/segments4/) |

Mapu přidáš v telefonu v části **Mapy a navigace** a odtud ji pošleš do hodinek. Přes Wi-Fi je to rychlé, přes Bluetooth pomalé; přerušený přenos naváže tam, kde skončil.

- Data pro trasy se stahují na pozadí po dlaždicích 5° × 5°, jedna má kolem 100 MB. Na mobilních datech se aplikace nejdřív zeptá, a když má server výrazně novější data, nabídne aktualizaci.
- Mapy se v hodinkách vybírají samy podle polohy, nebo ručně. Mapa jedné země může sahat i za hranici: česká z OpenAndroMaps obsahuje kus Saska.
- Tužkou se mapa přejmenuje. Kopie na druhém zařízení se přejmenuje taky, nejpozději po připojení.

## Ovládání hodinek

| Kde | Co dělá |
|---|---|
| nahoře `+` a `−`, korunka | přiblížení |
| vlevo nahoře | čára → trasa → jen cíl |
| vlevo dole | kompas a zpět na mapu |
| vpravo nahoře | natočí mapu jednou podle směru, kterým stojíš |
| vpravo dole | vystředí mapu, sever nahoře |
| dole | menu |

- **Klepnutí na ikonu** ukáže, co to je, a nabídne navigaci. **Dlouhé podržení** vybere libovolný bod. **Klepnutí na cíl** nabídne jeho zrušení.
- **Aplikace se ukončuje v menu** na první záložce. Gesto zpět na mapě schválně nedělá nic, aby nepřekáželo při posouvání.
- **Body zájmu** mají v menu vlastní záložku. Výchozí výběr odpovídá mapě geocaching.com, navíc jdou zapnout třeba lavičky, přístřešky nebo parkoviště. Noční mapa body zájmu ani čísla domů nekreslí.
- **Přesnost GPS se znakem „≈“** je vlastní odhad z počtu, rozložení a síly signálu družic. OnePlus Watch 2 totiž aplikacím hlásí pořád 125 m.

## Jak vznikala

Kód psal Claude (většinou Sonnet 5.5, ke konci Opus 5.6) v Claude Code podle mých promptů a poznámek z terénu. Od 11. listopadu do 31. prosince 2026 vyšlo dvacet verzí. V listopadu šlo o to, aby aplikace vůbec fungovala, v prosinci o to, aby se dobře používala. Podrobnosti jsou v [historii vydání](https://github.com/Askew137/gc_watch/releases).

## Vývoj

Potřebuješ JDK 17 a Android SDK 35 (nebo Android Studio, které je umí stáhnout). Telefon musí mít Android 10 (API 29) nebo novější, hodinky Wear OS 3 (API 30) nebo novější.

```bash
git clone https://github.com/Askew137/gc_watch.git
cd gc_watch
./gradlew :mobile:assembleDebug :wear:assembleDebug   # sestavení
./gradlew testDebugUnitTest                           # testy
```

```
core/model/          sdílené datové třídy
core/communication/  zprávy a přenosy mezi telefonem a hodinkami
mobile/              aplikace pro telefon: příjem cílů, mapy, výpočet tras, aktualizace
wear/                aplikace pro hodinky
third_party/brouter/ výpočet tras (BRouter)
```

Použité knihovny: Kotlin, Jetpack Compose, [Mapsforge](https://github.com/mapsforge/mapsforge), [BRouter](https://github.com/abrensch/brouter) a Wearable Data Layer.

<details>
<summary><b>Vydání nové verze</b></summary>

1. V `gradle.properties` zvyš `gcwatch.versionName` a `gcwatch.versionCode` (platí pro telefon i hodinky).
2. Commit, push a počkej na zelené CI.
3. Vytvoř GitHub Release s tagem `v<versionName>`. CI k němu přiloží podepsané `mobile-release.apk` a `wear-release.apk` (secrets `GCWATCH_KEYSTORE_*`).

- Aktualizace funguje jen s APK podepsanými stejným klíčem a potvrzuje se na obou zařízeních. Play Protect může nabídnout sken, zvol „Install without scanning“.
- Když hodinky nemají nastavení „Instalovat neznámé aplikace“, jde to přes `adb shell appops set com.askew137.gcwatch REQUEST_INSTALL_PACKAGES allow`.
- APK jde do hodinek přes místní Wi-Fi, teprve potom přes Bluetooth. Když ho nedostanou, telefon se aktualizuje sám a hodinky se doženou tlačítkem pro sjednocení verzí.
- Nejistou verzi vydej nejdřív jako **pre-release**: aplikace čte `releases/latest`, takže ji nenabídne. Starší verzi Android bez odinstalace nenainstaluje, chyba se proto opravuje vždy vyšší verzí.
- Zkouška bez GitHubu: `-Pgcwatch.updateUrl=http://10.0.2.2:8000/latest.json` (debug build, JSON ve tvaru `releases/latest` z GitHub API).

</details>

## Licence

[GPL-3.0](LICENSE). Vložený BRouter má vlastní licenci MIT v `third_party/brouter`. Ikony v `wear/src/main/resources/assets/symbols/gcw` jsou upravené ze sady [Maki](https://github.com/mapbox/maki) (CC0).
