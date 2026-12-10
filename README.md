# Mining Tracker (Fabric 26.2)

Kliencki mod do **Minecraft Java Edition 26.2** (bez obfuskacji, oficjalne nazwy Mojang), który śledzi statystyki kopania i wyświetla je na HUD z predykcją **BPH (Blocks Per Hour)** odporną na przerwy AFK.

## Wymagania

- Minecraft `26.2`
- Java `25`
- Fabric Loader `0.20.1+`
- Fabric API `0.161.1+26.2+`
- YetAnotherConfigLib (YACL) `3.9.5+26.2-fabric`
- ModMenu `20.0.4` *(opcjonalnie, do ekranu konfiguracji)*

## Funkcje

- **Natychmiastowa detekcja lokalnego rozbicia bloku** (`MultiPlayerGameMode#destroyBlock`) – działa na serwerach RPG / SkyBlock z regenerującymi się złożami.
- **Filtr powietrza, cieczy i narzędzi** – ignoruje powietrze oraz ciecze; opcjonalny filtr narzędzi górniczych (`DataComponents.TOOL`, `#minecraft:pickaxes`, `#minecraft:shovels`, `#minecraft:axes`).
- **Predykcja BPH z detekcją AFK** – konfigurowalny próg bezczynności (`2s – 30s`), stały czas reakcji `250 ms` po dłuższej przerwie oraz `5 s` fazy warm-up (`Obliczanie...`).
- **Zoptymalizowany HUD** (`HudElementRegistry` + `GuiGraphicsExtractor`) – buforowanie obiektów `Component` (zero alokacji w pętli renderującej).
- **Atomowy zapis JSON** (`config/miningtracker/mining_stats.json`) – auto-save co 5 minut w tle, wymuszony zapis przy rozłączeniu i zamykaniu gry, automatyczna kopia `.bak` w razie uszkodzenia pliku.
- **Komendy klienckie:**
  - `/miningtracker reset session`
  - `/miningtracker reset total confirm`

## Budowanie

```bash
./gradlew build
```

Gotowy plik `.jar` znajdziesz w `build/libs/`.
