# Mining Tracker (Fabric 26.2)

Kliencki mod do **Minecraft Java Edition 26.2** (bez obfuskacji, oficjalne nazwy Mojang), który śledzi statystyki kopania zarówno w zwykłym Minecraftcie, jak i w **Hypixel SkyBlock Custom Mining** (gemstony, mithril, titanium, hard stone, glacite, umber, tungsten oraz rudy), i wyświetla je na HUD z predykcją **BPH (Blocks Per Hour)** odporną na przerwy AFK.

## Wymagania

- Minecraft `26.2`
- Java `25`
- Fabric Loader `0.20.1+`
- Fabric API `0.161.1+26.2+`
- ModMenu `20.0.4` *(opcjonalnie)*

## Funkcje

- **Obsługa Hypixel SkyBlock Custom Mining:** nasłuchuje pakietów zmian bloków z serwera ([ClientPacketListenerMixin](src/main/java/com/example/miningtracker/mixin/ClientPacketListenerMixin.java)), dzięki czemu zlicza gemstony, mithril, titanium, hard stone, glacite, umber, tungsten, rudy i proci Mining Spread / Efficient Miner / Mole / Pickobulus mimo efektu Mining Fatigue 255.
- **Natychmiastowa detekcja lokalnego rozbicia:** ([MultiPlayerGameModeMixin](src/main/java/com/example/miningtracker/mixin/MultiPlayerGameModeMixin.java)) dla zwykłych bloków, farm i wysp prywatnych (z deduplikacją).
- **Nowoczesne menu GUI + Edytor HUD (styl IQ Mod):** ciemny panel z zakładkami (`Ogólne & HUD`, `Hypixel SkyBlock`, `Statystyki & Reset`), przełącznikami toggle, suwakami oraz interaktywnym edytorem HUD przeciąganym myszką (scroll = skala).
- **Predykcja BPH z detekcją AFK:** konfigurowalny próg bezczynności (`2s – 30s`), stały czas reakcji `250 ms` po dłuższej przerwie oraz `5 s` fazy warm-up (`Obliczanie...`).
- **Atomowy zapis JSON** (`config/miningtracker/mining_stats.json`): auto-save co 5 minut w tle, wymuszony zapis przy rozłączeniu i zamykaniu gry, automatyczna kopia `.bak` w razie uszkodzenia pliku.

## Komendy i skróty

- **Klawisz `K`** *(konfigurowalny w Sterowaniu)* lub **`/miningtracker`** / **`/mt`** — otwiera menu opcji.
- `/miningtracker hud` (lub `/mt hud`) — otwiera bezpośrednio edytor pozycji HUD.
- `/miningtracker toggle` (lub `/mt toggle`) — włącza / wyłącza HUD.
- `/miningtracker reset session` — zeruje statystyki bieżącej sesji.
- `/miningtracker reset total confirm` — zeruje całkowity licznik bloków.

## Budowanie

```bash
./gradlew build
```

Gotowy plik `.jar` znajdziesz w `build/libs/`.
