package com.example.miningtracker.config;

import com.example.miningtracker.hud.HudEditorScreen;
import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.skyblock.BazaarPriceService;
import com.example.miningtracker.skyblock.MiningRouteManager;
import com.example.miningtracker.storage.SessionHistoryStorage;
import com.example.miningtracker.tracking.MiningTrackerManager;
import com.example.miningtracker.tracking.SkyblockMiningStats;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Sleek 6-tab dark-slate configuration GUI inspired by IQ Mod / modern Hypixel SkyBlock addons.
 */
public final class MiningTrackerGuiScreen extends Screen {
    private static final int BG_WINDOW = 0xEB0E1118;
    private static final int BG_SIDEBAR = 0xF50A0C12;
    private static final int BG_CARD = 0xFF151924;
    private static final int BG_CARD_HOVER = 0xFF1B2130;
    private static final int BORDER_SUBTLE = 0xFF263047;
    private static final int ACCENT_CYAN = 0xFF38BDF8;
    private static final int ACCENT_PURPLE = 0xFFA855F7;
    private static final int TEXT_PRIMARY = 0xFFF8FAFC;
    private static final int TEXT_MUTED = 0xFF94A3B8;
    private static final int TOGGLE_ON = 0xFF22C55E;
    private static final int TOGGLE_OFF = 0xFF334155;
    private static final int DANGER_RED = 0xFFEF4444;
    private static final int DANGER_RED_DARK = 0xFF7F1D1D;

    private static final int SIDEBAR_WIDTH = 152;
    private static final int HEADER_HEIGHT = 34;

    private final Screen parent;
    private final MiningTrackerConfig config;
    private final MiningTrackerManager manager;
    private final SkyblockMiningStats skyblockStats;

    private Tab activeTab = Tab.GENERAL;
    private double scrollOffset = 0.0;
    private int maxScroll = 0;
    private boolean confirmTotalReset = false;
    private String routeFeedback = "";

    private final List<OptionEntry> currentEntries = new ArrayList<>();
    private SliderEntry activeSlider = null;

    public MiningTrackerGuiScreen(Screen parent) {
        super(Component.literal("Mining Tracker"));
        this.parent = parent;
        this.config = MiningTrackerConfig.getInstance();
        this.manager = MiningTrackerManager.getInstance();
        this.skyblockStats = SkyblockMiningStats.getInstance();
        rebuildTabEntries();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Custom backdrop is drawn in extractRenderState
    }

    private int winW() {
        return Math.min(555, Math.max(380, this.width - 32));
    }

    private int winH() {
        return Math.min(360, Math.max(250, this.height - 32));
    }

    private int winX() {
        return (this.width - winW()) / 2;
    }

    private int winY() {
        return (this.height - winH()) / 2;
    }

    private void rebuildTabEntries() {
        currentEntries.clear();
        scrollOffset = 0.0;
        confirmTotalReset = false;

        switch (activeTab) {
            case GENERAL -> {
                currentEntries.add(new ToggleEntry(
                        "Włącz nakładkę HUD",
                        "Pokazuje lub ukrywa okienko statystyk na ekranie.",
                        config::isHudEnabled,
                        val -> {
                            config.setHudEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Kompaktowy styl HUD",
                        "Łączy Speed / Fortune / Pristine w jeden krótszy wiersz.",
                        config::isCompactHudStyle,
                        val -> {
                            config.setCompactHudStyle(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Statystyki tylko z narzędziem",
                        "Ukrywa statystyki SkyBlock na HUD gdy nie trzymasz kilofa/drilla.",
                        config::isShowStatsOnlyWithTool,
                        val -> {
                            config.setShowStatsOnlyWithTool(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new IntSliderEntry(
                        "Pozycja X",
                        "Poziome położenie HUD (lub użyj Edytora HUD).",
                        0, 1920,
                        config::getHudX,
                        config::setHudX,
                        v -> v + " px"
                ));
                currentEntries.add(new IntSliderEntry(
                        "Pozycja Y",
                        "Pionowe położenie HUD (lub użyj Edytora HUD).",
                        0, 1080,
                        config::getHudY,
                        config::setHudY,
                        v -> v + " px"
                ));
                currentEntries.add(new FloatSliderEntry(
                        "Skala HUD",
                        "Rozmiar tekstu i tła nakładki (0.50x - 2.00x).",
                        MiningTrackerConfig.MIN_HUD_SCALE, MiningTrackerConfig.MAX_HUD_SCALE, 0.05f,
                        config::getHudScale,
                        config::setHudScale,
                        v -> String.format(Locale.ROOT, "%.2fx", v)
                ));
                currentEntries.add(new ToggleEntry(
                        "Cień czcionki",
                        "Dodaje czytelny cień pod wyświetlanym tekstem.",
                        config::isTextShadow,
                        config::setTextShadow
                ));
                currentEntries.add(new ToggleEntry(
                        "Półprzezroczyste tło",
                        "Rysuje ciemny panel z niebieskim paskiem akcentu pod HUD.",
                        config::isDrawBackground,
                        config::setDrawBackground
                ));
                currentEntries.add(new ToggleEntry(
                        "Skrócony format liczb",
                        "Wyświetla np. 12.4k zamiast 12400 w licznikach Sesja i Łącznie.",
                        config::isCompactNumbers,
                        val -> {
                            config.setCompactNumbers(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
            }
            case HUD_LINES -> {
                currentEntries.add(toggleHudLine("Sesja (wykopane bloki)", "Liczba bloków wykopanych w bieżącej sesji.", config::isShowSession, config::setShowSession));
                currentEntries.add(toggleHudLine("Tempo (BPH)", "Predykcja bloków na godzinę z odfiltrowanym AFK.", config::isShowBph, config::setShowBph));
                currentEntries.add(toggleHudLine("Łącznie", "Całkowita zapisana liczba wykopanych bloków.", config::isShowTotal, config::setShowTotal));
                currentEntries.add(toggleHudLine("Mining Speed (⸕)", "Odczytuje aktualny Mining Speed z Tab List (/widgets).", config::isShowMiningSpeed, config::setShowMiningSpeed));
                currentEntries.add(toggleHudLine("Mining Fortune (☘)", "Odczytuje aktualny Mining Fortune z Tab List (/widgets).", config::isShowMiningFortune, config::setShowMiningFortune));
                currentEntries.add(toggleHudLine("Pristine (✧)", "Odczytuje aktualny Pristine z Tab List (/widgets).", config::isShowPristine, config::setShowPristine));
                currentEntries.add(toggleHudLine("Sub-Fortuny", "Ore / Gemstone / Block / Dwarven Metal Fortune.", config::isShowSubFortunes, config::setShowSubFortunes));
                currentEntries.add(toggleHudLine("Mining & Gemstone Spread", "Wartość Mining Spread oraz Gemstone Spread z Tab List.", config::isShowSpread, config::setShowSpread));
                currentEntries.add(toggleHudLine("Paliwo Drilla & BP", "Pozostałe paliwo drilla oraz Breaking Power z narzędzia.", config::isShowDrillInfo, config::setShowDrillInfo));
                currentEntries.add(toggleHudLine("Gemy w Sackach", "Łączna ilość gemstonów w Gemstone Sack (/sacks).", config::isShowSackGemstones, config::setShowSackGemstones));
                currentEntries.add(toggleHudLine("Zysk Coins/h & Proce Pristine", "Zarobek z Bazaar API i liczba proców Pristine.", config::isShowPristineCoins, config::setShowPristineCoins));
                currentEntries.add(toggleHudLine("Pickaxe Ability & Cooldown", "Aktywna zdolność kilofa oraz dokładne odliczanie.", config::isShowAbility, config::setShowAbility));
                currentEntries.add(toggleHudLine("Powdery (+zysk i /h)", "Mithril / Gemstone / Glacite Powder + przyrost/h.", config::isShowPowders, config::setShowPowders));
                currentEntries.add(toggleHudLine("Wiek Lobby (Dzień CH)", "Wyświetla aktualny dzień serwera w Crystal Hollows.", config::isShowLobbyDay, config::setShowLobbyDay));
                currentEntries.add(toggleHudLine("Licznik Mineshaftów (Glacite)", "Bloki wykopane od ostatniego Glacite Mineshaftu.", config::isShowMineshaftCounter, config::setShowMineshaftCounter));
                currentEntries.add(toggleHudLine("Status Trasy 3D", "Pokazuje nazwę aktywnego waypointa trasy (np. 3/18).", config::isShowRouteStatus, config::setShowRouteStatus));
                currentEntries.add(toggleHudLine("Powder Chests (CH)", "Liczba otwartych skrzynek w Crystal Hollows.", config::isShowPowderChests, config::setShowPowderChests));
                currentEntries.add(toggleHudLine("Zlecenia (Commissions)", "Aktywne zlecenia z Tab List (/widgets).", config::isShowCommissions, config::setShowCommissions));
                currentEntries.add(toggleHudLine("Eventy Lobby (2x Powder)", "Aktywny event lobby (2x Powder, Gone with the Wind).", config::isShowLobbyEvents, config::setShowLobbyEvents));
                currentEntries.add(toggleHudLine("Kierunek wiatru (GWTW)", "Wskaźnik czy patrzysz w stronę wiatru (+600 Speed).", config::isShowWindDirection, config::setShowWindDirection));
                currentEntries.add(toggleHudLine("Cold / Heat", "Poziom Cold (Glacite Tunnels) lub Heat (Magma Fields).", config::isShowHeatCold, config::setShowHeatCold));
                currentEntries.add(toggleHudLine("Timer zamarznięcia (Cold)", "Szacowany czas do osiągnięcia -100❄ w Glacite.", config::isShowColdFreezeTimer, config::setShowColdFreezeTimer));
                currentEntries.add(toggleHudLine("Mini-Mapa Crystal Hollows (2D)", "Czytelna mini-mapa z kwadrantami, waypointami i graczem.", config::isShowCrystalHollowsMap, config::setShowCrystalHollowsMap));
            }
            case ABILITY_ALERTS -> {
                currentEntries.add(new DynamicInfoBannerEntry(() -> String.format(
                        Locale.ROOT,
                        "Efektywny CD (Mining Speed Boost): %.1fs | Auto-kalibracja: %s",
                        skyblockStats.getEffectiveCooldownSeconds("Mining Speed Boost"),
                        config.isAutoCalibrateCooldown() ? "WŁ." : "WYŁ."
                )));
                currentEntries.add(new IntSliderEntry(
                        "Redukcja z Drilla (%)",
                        "Np. 10% z Perfectly-Cut Fuel Tank (odczytywane też z lore).",
                        0, 35,
                        config::getDrillAbilityCooldownPct,
                        config::setDrillAbilityCooldownPct,
                        pct -> "-" + pct + "%"
                ));
                currentEntries.add(new ToggleEntry(
                        "Sky Mall (-20% Ability Cooldown)",
                        "Uwzględnia buff -20% ze Sky Mall (wykrywany też z czatu).",
                        config::isSkyMallCooldownEnabled,
                        val -> {
                            config.setSkyMallCooldownEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Bal Pet (-10% Ability Cooldown)",
                        "Uwzględnia perk Chimney z Bal Peta (np. 10% + 20% + 10% = ~78s).",
                        config::isBalPetCooldownEnabled,
                        val -> {
                            config.setBalPetCooldownEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new IntSliderEntry(
                        "Dodatkowa korekta cooldownu (%)",
                        "Ręczna korekta innych źródeł redukcji cooldownu (-25% do +35%).",
                        -25, 35,
                        config::getExtraCooldownReductionPct,
                        config::setExtraCooldownReductionPct,
                        pct -> (pct >= 0 ? "-" : "+") + Math.abs(pct) + "%"
                ));
                currentEntries.add(new ToggleEntry(
                        "Addytywne łączenie cooldownów",
                        "OFF = multiplikatywne Hypixel (0.9×0.8×0.9), ON = sumowanie %.",
                        config::isAdditiveCooldownStacking,
                        val -> {
                            config.setAdditiveCooldownStacking(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Auto-kalibracja cooldownu z serwera",
                        "Automatycznie zapamiętuje dokładny czas z czatu/Tab Listy Hypixela.",
                        config::isAutoCalibrateCooldown,
                        config::setAutoCalibrateCooldown
                ));
                currentEntries.add(new IntSliderEntry(
                        "Bazowy cooldown Pickobulus",
                        "Bazowy czas odnowienia Pickobulus (40s - 60s zależnie od poziomu).",
                        40, 60,
                        config::getPickobulusBaseCooldownSec,
                        config::setPickobulusBaseCooldownSec,
                        sec -> sec + "s"
                ));
                currentEntries.add(new ToggleEntry(
                        "Dźwięk „Ability Ready!”",
                        "Odtwarza delikatny dźwięk w chwili odnowienia Pickaxe Ability.",
                        config::isAbilityReadySound,
                        config::setAbilityReadySound
                ));
                currentEntries.add(new IntSliderEntry(
                        "Alert niskiego paliwa Drilla (%)",
                        "Podświetla paliwo na czerwono poniżej wybranego progu.",
                        0, 50,
                        config::getLowFuelThresholdPct,
                        config::setLowFuelThresholdPct,
                        pct -> pct + "%"
                ));
                currentEntries.add(new IntSliderEntry(
                        "Alert wysokiego Cold (Glacite)",
                        "Podświetla Cold na czerwono oraz odtwarza dźwiękowy alarm ostrzegawczy.",
                        0, 95,
                        config::getHighColdThreshold,
                        config::setHighColdThreshold,
                        val -> "-" + val + "❄"
                ));
                currentEntries.add(new ToggleEntry(
                        "Alert Eventu 2x Powder",
                        "Odtwarza dźwięk i wyświetla baner gdy startuje 2x Powder.",
                        config::isEvent2xPowderAlert,
                        config::setEvent2xPowderAlert
                ));
                currentEntries.add(new ToggleEntry(
                        "Alerty rzadkich spawnów (Goblin/Scatha/Shaft)",
                        "Baner + dźwięk przy Golden Goblinie, Worm/Scatha, Grotto i Mineshaft.",
                        config::isRareSpawnAlerts,
                        config::setRareSpawnAlerts
                ));
            }
            case SKYBLOCK_PROFITS -> {
                currentEntries.add(new DynamicInfoBannerEntry(() ->
                        "Hypixel Bazaar API: " + BazaarPriceService.getInstance().getStatusText()
                ));
                currentEntries.add(new ToggleEntry(
                        "Automatyczne ceny z Bazaar API",
                        "Pobiera na żywo ceny wszystkich 12 gemstonów z publicznego API Hypixela.",
                        config::isUseBazaarPrices,
                        val -> {
                            config.setUseBazaarPrices(val);
                            if (val) BazaarPriceService.getInstance().refreshAsync();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Bazaar: używaj Sell Offer zamiast Instant Sell",
                        "OFF = cena natychmiastowej sprzedaży, ON = cena zlecenia sprzedaży.",
                        config::isBazaarUseSellOffer,
                        val -> {
                            config.setBazaarUseSellOffer(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Odśwież ceny Bazaar teraz",
                        "Natychmiast pobiera aktualne ceny z api.hypixel.net.",
                        () -> "Pobierz ceny",
                        () -> false,
                        () -> BazaarPriceService.getInstance().refreshAsync()
                ));
                currentEntries.add(new ToggleEntry(
                        "Śledzenie Pristine & Coins/h",
                        "Zlicza komunikaty PRISTINE! per typ gemstonu oraz zarobek na godzinę.",
                        config::isTrackPristineAndCoins,
                        config::setTrackPristineAndCoins
                ));
                currentEntries.add(new ToggleEntry(
                        "Zysk z Mining Sack (Mithril/Rudy/Glacite)",
                        "Uwzględnia zysk Bazaar ze wszystkich surowców wpadających do Mining Sack.",
                        config::isIncludeMiningSackProfit,
                        val -> {
                            config.setIncludeMiningSackProfit(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new IntSliderEntry(
                        "Cena zapasowa 1 Flawed Gem (Coins)",
                        "Używana gdy Bazaar API jest wyłączone/offline (domyślnie 240c NPC).",
                        100, 5_000,
                        config::getFlawedGemstonePrice,
                        config::setFlawedGemstonePrice,
                        c -> c + " c"
                ));
                currentEntries.add(new ToggleEntry(
                        "Tryb Hypixel SkyBlock (Custom Mining)",
                        "Śledzi pakiety serwera dla wszystkich rud, gemów, mithrilu i kamienia.",
                        config::isHypixelMode,
                        config::setHypixelMode
                ));
                currentEntries.add(new ToggleEntry(
                        "Licz Mining Spread / Efficient Miner",
                        "Zlicza dodatkowe bloki niszczone obok celu (Mole, Spread, Pickobulus).",
                        config::isCountMiningSpread,
                        config::setCountMiningSpread
                ));
                currentEntries.add(new IntSliderEntry(
                        "Próg bezczynności (AFK)",
                        "Przerwa między blokami powyżej tego progu nie zawyża BPH (dodaje 250ms).",
                        MiningTrackerConfig.MIN_IDLE_THRESHOLD_MS, MiningTrackerConfig.MAX_IDLE_THRESHOLD_MS,
                        config::getIdleThresholdMs,
                        config::setIdleThresholdMs,
                        ms -> String.format(Locale.ROOT, "%.1f s", ms / 1000.0)
                ));
                currentEntries.add(new ToggleEntry(
                        "Tylko narzędzia górnicze",
                        "Zlicza bloki tylko gdy trzymasz kilof/drill/łopatę/siekierę.",
                        config::isRequireMiningTool,
                        config::setRequireMiningTool
                ));
                currentEntries.add(new ToggleEntry(
                        "Licznik Powder Chestów (CH)",
                        "Zlicza otwarte skrzynki ze skarbami w Crystal Hollows.",
                        config::isTrackPowderChests,
                        config::setTrackPowderChests
                ));
                currentEntries.add(new ToggleEntry(
                        "Podświetlaj Powder Chesty (3D)",
                        "Rysuje złote obramowanie 3D wokół nieotwartych skrzynek w CH.",
                        config::isHighlightPowderChests,
                        config::setHighlightPowderChests
                ));
                currentEntries.add(new ToggleEntry(
                        "Ukryj spam Powder Chestów na czacie",
                        "Wycisza drobne komunikaty ze skrzynek (licznik nadal je zlicza!).",
                        config::isHideChestChatSpam,
                        config::setHideChestChatSpam
                ));
            }
            case ROUTES -> {
                MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                currentEntries.add(new DynamicInfoBannerEntry(() -> {
                    MiningRouteManager.RouteSnapshot rs = routeMgr.getSnapshot();
                    String base = "Profil: " + rs.activeRouteName() + " | Pkt: " + rs.waypoints().size() + " | Markery: " + rs.structureMarkers().size();
                    return routeFeedback.isEmpty() ? base : routeFeedback;
                }));
                currentEntries.add(new ButtonEntry(
                        "Przełącz profil trasy",
                        "Zmienia zapisany profil trasy (zapisuj profile przez /mt route save <nazwa>).",
                        routeMgr::getActiveRouteName,
                        () -> false,
                        () -> {
                            String next = routeMgr.cycleRoute();
                            routeFeedback = "Aktywny profil: " + next;
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Renderuj trasę 3D w świecie",
                        "Pokazuje boxy waypointów, etykiety i linie prowadzące (Coleweight).",
                        config::isRouteEnabled,
                        val -> {
                            config.setRouteEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Auto-przejście do kolejnego punktu",
                        "Automatycznie zaznacza następny waypoint po podejściu / Etherwarpie.",
                        config::isRouteAutoAdvance,
                        config::setRouteAutoAdvance
                ));
                currentEntries.add(new FloatSliderEntry(
                        "Promień zaliczenia waypointa",
                        "Odległość (w blokach), po której punkt trasy przechodzi dalej.",
                        1.5f, 8.0f, 0.5f,
                        config::getRouteAdvanceRadius,
                        config::setRouteAdvanceRadius,
                        r -> String.format(Locale.ROOT, "%.1f b", r)
                ));
                currentEntries.add(new ToggleEntry(
                        "Linia od gracza do aktywnego punktu",
                        "Rysuje zieloną linię od Ciebie do aktualnego waypointa trasy.",
                        config::isRoutePlayerLine,
                        config::setRoutePlayerLine
                ));
                currentEntries.add(new ButtonEntry(
                        "Importuj trasę ze schowka",
                        "Obsługuje JSON (Coleweight/SkyHanni), Base64 (Skytils) oraz listy XYZ.",
                        () -> "Importuj (Ctrl+V)",
                        () -> false,
                        () -> {
                            int count = routeMgr.importFromClipboard();
                            routeFeedback = count > 0
                                    ? "Zaimportowano " + count + " punktów trasy!"
                                    : "Schowek nie zawiera poprawnej trasy.";
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Eksportuj trasę do schowka",
                        "Kopiuje aktywną trasę jako Coleweight JSON do schowka (Ctrl+V).",
                        () -> "Eksportuj (Ctrl+C)",
                        () -> false,
                        () -> {
                            routeMgr.exportToClipboard();
                            routeFeedback = "Skopiowano trasę (" + routeMgr.getSnapshot().waypoints().size() + " pkt) do schowka!";
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Dodaj punkt pod stopami",
                        "Dodaje blok, na którym stoisz, na koniec bieżącej trasy.",
                        () -> "Dodaj punkt",
                        () -> false,
                        () -> {
                            routeMgr.addWaypointAtPlayer(Minecraft.getInstance().player, null);
                            routeFeedback = "Dodano punkt! Razem: " + routeMgr.getSnapshot().waypoints().size();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Poprzedni punkt trasy",
                        "Ręcznie cofa wskaźnik na poprzedni waypoint (lub /mt route prev).",
                        () -> "Poprzedni",
                        () -> false,
                        () -> {
                            routeMgr.prevWaypoint();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Następny punkt trasy",
                        "Ręcznie przełącza wskaźnik na kolejny waypoint (lub /mt route next).",
                        () -> "Następny",
                        () -> false,
                        () -> {
                            routeMgr.nextWaypoint();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ToggleEntry(
                        "Wykrywacz zwłok w Mineshaft (3D)",
                        "Oznacza Lapis/Umber/Tungsten/Vanguard Corpse i oznacza złupione.",
                        config::isMineshaftCorpseFinder,
                        config::setMineshaftCorpseFinder
                ));
                currentEntries.add(new ToggleEntry(
                        "Auto-znacznik wyjścia z Mineshafta",
                        "Zaznacza punkt wyjścia po wejściu do Mineshafta i czyści stary portal.",
                        config::isMineshaftAutoExitWaypoint,
                        config::setMineshaftAutoExitWaypoint
                ));
                currentEntries.add(new ToggleEntry(
                        "Solver Puzzler (Dwarven Mines)",
                        "Rozwiązuje strzałki [NPC] Puzzler i podświetla właściwy blok 3D.",
                        config::isPuzzlerSolver,
                        config::setPuzzlerSolver
                ));
                currentEntries.add(new ToggleEntry(
                        "Helper Fetchur & Fossil Muncher",
                        "Podpowiada dokładny przedmiot dla Fetchura oraz Fossil Munchera na czacie.",
                        config::isFetchurSolver,
                        config::setFetchurSolver
                ));
                currentEntries.add(new ToggleEntry(
                        "Solver Fossil Excavator (GUI)",
                        "Podświetla na zielono najlepsze pola do dłutowania w Fossil Excavatorze.",
                        config::isFossilExcavatorSolver,
                        config::setFossilExcavatorSolver
                ));
                currentEntries.add(new ButtonEntry(
                        "Wyczyść trasę i markery",
                        "Usuwa załadowaną trasę oraz znaczniki z Wishing Compassa (/mt compass).",
                        () -> "Wyczyść trasę",
                        () -> false,
                        () -> {
                            routeMgr.clearRoute();
                            routeMgr.clearStructureMarkers();
                            routeFeedback = "Wyczyszczono trasę i markery.";
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new DynamicInfoBannerEntry(() ->
                        "Wishing Compass: użyj kompasu, spójrz w ślad cząsteczek i wpisz /mt compass (2 razy z różnych miejsc)."
                ));
            }
            case STATS -> {
                currentEntries.add(new StatsOverviewEntry(manager, skyblockStats, config));
                currentEntries.add(new SessionHistoryEntry());
                currentEntries.add(new ButtonEntry(
                        "Resetuj kalibrację cooldownu",
                        "Czyści automatycznie zapamiętane czasy odnowienia z serwera.",
                        () -> "Resetuj CD",
                        () -> false,
                        () -> {
                            skyblockStats.resetCalibratedCooldowns();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Resetuj bieżącą sesję",
                        "Zapisuje sesję do historii i zeruje liczniki sesyjne oraz BPH.",
                        () -> "Resetuj sesję",
                        () -> false,
                        () -> {
                            manager.resetSession();
                            skyblockStats.resetSessionTracking();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                currentEntries.add(new ButtonEntry(
                        "Resetuj całkowity licznik",
                        "Zeruje wszystkie zapisane bloki w mining_stats.json (2 kliknięcia).",
                        () -> confirmTotalReset ? "POTWIERDŹ RESET!" : "Wyzeruj łącznie",
                        () -> confirmTotalReset,
                        () -> {
                            if (!confirmTotalReset) {
                                confirmTotalReset = true;
                            } else {
                                confirmTotalReset = false;
                                manager.resetTotalAndSave();
                                MiningHudOverlay.invalidateCache();
                            }
                        }
                ));
            }
        }
    }

    private ToggleEntry toggleHudLine(String name, String desc, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return new ToggleEntry(name, desc, getter, val -> {
            setter.accept(val);
            MiningHudOverlay.invalidateCache();
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x8806080D);

        int wx = winX();
        int wy = winY();
        int ww = winW();
        int wh = winH();

        graphics.fill(wx, wy, wx + ww, wy + wh, BG_WINDOW);
        graphics.fill(wx, wy, wx + SIDEBAR_WIDTH, wy + wh, BG_SIDEBAR);

        graphics.fill(wx, wy, wx + ww / 2, wy + 2, ACCENT_CYAN);
        graphics.fill(wx + ww / 2, wy, wx + ww, wy + 2, ACCENT_PURPLE);

        drawOutline(graphics, wx, wy, wx + ww, wy + wh, BORDER_SUBTLE);
        graphics.fill(wx + SIDEBAR_WIDTH, wy + 2, wx + SIDEBAR_WIDTH + 1, wy + wh - 1, BORDER_SUBTLE);

        graphics.text(this.font, "MINING", wx + 14, wy + 12, ACCENT_CYAN, true);
        graphics.text(this.font, "TRACKER", wx + 14 + this.font.width("MINING "), wy + 12, TEXT_PRIMARY, true);
        graphics.text(this.font, "26.2 • SKYBLOCK", wx + 14, wy + 24, TEXT_MUTED, false);

        int tabY = wy + 44;
        for (Tab tab : Tab.values()) {
            boolean selected = (tab == activeTab);
            boolean hovered = isInRect(mouseX, mouseY, wx + 8, tabY, SIDEBAR_WIDTH - 16, 23);

            if (selected) {
                graphics.fill(wx + 8, tabY, wx + SIDEBAR_WIDTH - 8, tabY + 23, 0xFF192236);
                graphics.fill(wx + 8, tabY + 3, wx + 11, tabY + 20, ACCENT_CYAN);
            } else if (hovered) {
                graphics.fill(wx + 8, tabY, wx + SIDEBAR_WIDTH - 8, tabY + 23, 0xFF121622);
            }

            int textColor = selected ? TEXT_PRIMARY : (hovered ? 0xFFE2E8F0 : TEXT_MUTED);
            graphics.text(this.font, tab.label, wx + 18, tabY + 7, textColor, false);
            tabY += 26;
        }

        int editorBtnX = wx + 10;
        int editorBtnY = wy + wh - 34;
        int editorBtnW = SIDEBAR_WIDTH - 20;
        int editorBtnH = 24;
        boolean editorHovered = isInRect(mouseX, mouseY, editorBtnX, editorBtnY, editorBtnW, editorBtnH);
        graphics.fill(editorBtnX, editorBtnY, editorBtnX + editorBtnW, editorBtnY + editorBtnH,
                editorHovered ? 0xFF0284C7 : 0xFF0E4A6F);
        drawOutline(graphics, editorBtnX, editorBtnY, editorBtnX + editorBtnW, editorBtnY + editorBtnH, ACCENT_CYAN);
        drawCenteredText(graphics, "Edytuj pozycję HUD", editorBtnX + editorBtnW / 2, editorBtnY + 8, TEXT_PRIMARY);

        int contentX = wx + SIDEBAR_WIDTH + 12;
        int contentW = ww - SIDEBAR_WIDTH - 24;
        graphics.text(this.font, activeTab.title, contentX, wy + 13, TEXT_PRIMARY, true);
        graphics.fill(wx + SIDEBAR_WIDTH + 1, wy + HEADER_HEIGHT, wx + ww - 1, wy + HEADER_HEIGHT + 1, BORDER_SUBTLE);

        int closeX = wx + ww - 24;
        int closeY = wy + 9;
        boolean closeHovered = isInRect(mouseX, mouseY, closeX, closeY, 16, 16);
        graphics.fill(closeX, closeY, closeX + 16, closeY + 16, closeHovered ? DANGER_RED : 0xFF1E2536);
        drawCenteredText(graphics, "x", closeX + 8, closeY + 4, TEXT_PRIMARY);

        int listTop = wy + HEADER_HEIGHT + 8;
        int listBottom = wy + wh - 10;
        int listHeight = listBottom - listTop;

        int totalContentHeight = 0;
        for (OptionEntry entry : currentEntries) {
            totalContentHeight += entry.height() + 6;
        }
        maxScroll = Math.max(0, totalContentHeight - listHeight);
        scrollOffset = Math.max(0.0, Math.min(maxScroll, scrollOffset));

        graphics.enableScissor(contentX - 2, listTop, wx + ww - 6, listBottom);
        int drawY = listTop - (int) scrollOffset;
        for (OptionEntry entry : currentEntries) {
            int h = entry.height();
            if (drawY + h >= listTop && drawY <= listBottom) {
                entry.render(graphics, this.font, contentX, drawY, contentW, mouseX, mouseY);
            }
            drawY += h + 6;
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int trackX = wx + ww - 6;
            int thumbH = Math.max(20, (int) ((listHeight / (double) totalContentHeight) * listHeight));
            int thumbY = listTop + (int) ((scrollOffset / maxScroll) * (listHeight - thumbH));
            graphics.fill(trackX, listTop, trackX + 2, listBottom, 0x33FFFFFF);
            graphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, ACCENT_CYAN);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }

        double mx = event.x();
        double my = event.y();
        int wx = winX();
        int wy = winY();
        int ww = winW();
        int wh = winH();

        if (isInRect(mx, my, wx + ww - 24, wy + 9, 16, 16)) {
            onClose();
            return true;
        }

        if (isInRect(mx, my, wx + 10, wy + wh - 34, SIDEBAR_WIDTH - 20, 24)) {
            config.save();
            MiningHudOverlay.invalidateCache();
            Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this));
            return true;
        }

        int tabY = wy + 44;
        for (Tab tab : Tab.values()) {
            if (isInRect(mx, my, wx + 8, tabY, SIDEBAR_WIDTH - 16, 23)) {
                if (activeTab != tab) {
                    activeTab = tab;
                    routeFeedback = "";
                    rebuildTabEntries();
                }
                return true;
            }
            tabY += 26;
        }

        int contentX = wx + SIDEBAR_WIDTH + 12;
        int contentW = ww - SIDEBAR_WIDTH - 24;
        int listTop = wy + HEADER_HEIGHT + 8;
        int listBottom = wy + wh - 10;

        if (my >= listTop && my <= listBottom && mx >= contentX && mx <= contentX + contentW) {
            int drawY = listTop - (int) scrollOffset;
            for (OptionEntry entry : currentEntries) {
                int h = entry.height();
                if (my >= drawY && my <= drawY + h) {
                    if (entry instanceof SliderEntry slider) {
                        activeSlider = slider;
                    }
                    if (entry.mouseClicked(contentX, drawY, contentW, mx, my)) {
                        return true;
                    }
                }
                drawY += h + 6;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (activeSlider != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int contentX = winX() + SIDEBAR_WIDTH + 12;
            int contentW = winW() - SIDEBAR_WIDTH - 24;
            activeSlider.updateFromMouse(contentX, contentW, event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && activeSlider != null) {
            activeSlider = null;
            config.save();
            MiningHudOverlay.invalidateCache();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (maxScroll > 0) {
            scrollOffset = Math.max(0.0, Math.min(maxScroll, scrollOffset - verticalAmount * 18.0));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        config.save();
        MiningHudOverlay.invalidateCache();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private void drawCenteredText(GuiGraphicsExtractor graphics, String text, int centerX, int y, int color) {
        int textW = this.font.width(text);
        graphics.text(this.font, text, centerX - textW / 2, y, color, false);
    }

    private static boolean isInRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void drawOutline(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int color) {
        graphics.fill(x1, y1, x2, y1 + 1, color);
        graphics.fill(x1, y2 - 1, x2, y2, color);
        graphics.fill(x1, y1, x1 + 1, y2, color);
        graphics.fill(x2 - 1, y1, x2, y2, color);
    }

    private enum Tab {
        GENERAL("Ogólne & HUD", "Wygląd, styl i pozycja nakładki HUD"),
        HUD_LINES("Linie HUD", "Wybierz statystyki widoczne na ekranie"),
        ABILITY_ALERTS("Ability & Alerty", "Redukcje cooldownów (Drill + Sky Mall + Bal) i alerty"),
        SKYBLOCK_PROFITS("SkyBlock & Zyski", "Bazaar API, Custom Mining, Pristine, Chests i AFK"),
        ROUTES("Trasy & Eksploracja", "Trasy 3D (Coleweight) oraz Wishing Compass"),
        STATS("Statystyki & Historia", "Podgląd na żywo, historia sesji i reset");

        final String label;
        final String title;

        Tab(String label, String title) {
            this.label = label;
            this.title = title;
        }
    }

    private interface OptionEntry {
        int height();

        void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY);

        boolean mouseClicked(int x, int y, int width, double mx, double my);
    }

    private interface SliderEntry extends OptionEntry {
        void updateFromMouse(int x, int width, double mx);
    }

    private final class ToggleEntry implements OptionEntry {
        private final String name;
        private final String description;
        private final Supplier<Boolean> getter;
        private final Consumer<Boolean> setter;

        ToggleEntry(String name, String description, Supplier<Boolean> getter, Consumer<Boolean> setter) {
            this.name = name;
            this.description = description;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public int height() {
            return 38;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height());
            graphics.fill(x, y, x + width, y + height(), hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height(), BORDER_SUBTLE);

            graphics.text(font, name, x + 10, y + 7, TEXT_PRIMARY, false);
            graphics.text(font, shorten(font, description, width - 64), x + 10, y + 20, TEXT_MUTED, false);

            boolean enabled = getter.get();
            int pillW = 34;
            int pillH = 16;
            int pillX = x + width - pillW - 10;
            int pillY = y + (height() - pillH) / 2;

            graphics.fill(pillX, pillY, pillX + pillW, pillY + pillH, enabled ? TOGGLE_ON : TOGGLE_OFF);
            drawOutline(graphics, pillX, pillY, pillX + pillW, pillY + pillH, enabled ? 0xFF4ADE80 : 0xFF475569);

            int knobX = enabled ? (pillX + pillW - 13) : (pillX + 3);
            graphics.fill(knobX, pillY + 3, knobX + 10, pillY + pillH - 3, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            setter.accept(!getter.get());
            config.save();
            return true;
        }
    }

    private final class IntSliderEntry implements SliderEntry {
        private final String name;
        private final String description;
        private final int min;
        private final int max;
        private final Supplier<Integer> getter;
        private final Consumer<Integer> setter;
        private final Function<Integer, String> formatter;

        IntSliderEntry(
                String name,
                String description,
                int min,
                int max,
                Supplier<Integer> getter,
                Consumer<Integer> setter,
                Function<Integer, String> formatter
        ) {
            this.name = name;
            this.description = description;
            this.min = min;
            this.max = max;
            this.getter = getter;
            this.setter = setter;
            this.formatter = formatter;
        }

        @Override
        public int height() {
            return 46;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height());
            graphics.fill(x, y, x + width, y + height(), hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height(), BORDER_SUBTLE);

            int val = getter.get();
            String valStr = formatter.apply(val);
            graphics.text(font, name, x + 10, y + 6, TEXT_PRIMARY, false);
            graphics.text(font, valStr, x + width - font.width(valStr) - 10, y + 6, ACCENT_CYAN, false);
            graphics.text(font, shorten(font, description, width - 20), x + 10, y + 18, TEXT_MUTED, false);

            int trackX = x + 10;
            int trackW = width - 20;
            int trackY = y + 33;
            graphics.fill(trackX, trackY, trackX + trackW, trackY + 4, 0xFF283247);

            double ratio = Math.max(0.0, Math.min(1.0, (val - min) / (double) (max - min)));
            int fillW = (int) Math.round(trackW * ratio);
            if (fillW > 0) {
                graphics.fill(trackX, trackY, trackX + fillW, trackY + 4, ACCENT_CYAN);
            }
            int knobX = trackX + Math.max(0, Math.min(trackW - 6, fillW - 3));
            graphics.fill(knobX, trackY - 2, knobX + 6, trackY + 6, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            updateFromMouse(x, width, mx);
            return true;
        }

        @Override
        public void updateFromMouse(int x, int width, double mx) {
            int trackX = x + 10;
            int trackW = width - 20;
            double ratio = Math.max(0.0, Math.min(1.0, (mx - trackX) / trackW));
            int value = (int) Math.round(min + ratio * (max - min));
            setter.accept(value);
        }
    }

    private final class FloatSliderEntry implements SliderEntry {
        private final String name;
        private final String description;
        private final float min;
        private final float max;
        private final float step;
        private final Supplier<Float> getter;
        private final Consumer<Float> setter;
        private final Function<Float, String> formatter;

        FloatSliderEntry(
                String name,
                String description,
                float min,
                float max,
                float step,
                Supplier<Float> getter,
                Consumer<Float> setter,
                Function<Float, String> formatter
        ) {
            this.name = name;
            this.description = description;
            this.min = min;
            this.max = max;
            this.step = step;
            this.getter = getter;
            this.setter = setter;
            this.formatter = formatter;
        }

        @Override
        public int height() {
            return 46;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height());
            graphics.fill(x, y, x + width, y + height(), hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height(), BORDER_SUBTLE);

            float val = getter.get();
            String valStr = formatter.apply(val);
            graphics.text(font, name, x + 10, y + 6, TEXT_PRIMARY, false);
            graphics.text(font, valStr, x + width - font.width(valStr) - 10, y + 6, ACCENT_CYAN, false);
            graphics.text(font, shorten(font, description, width - 20), x + 10, y + 18, TEXT_MUTED, false);

            int trackX = x + 10;
            int trackW = width - 20;
            int trackY = y + 33;
            graphics.fill(trackX, trackY, trackX + trackW, trackY + 4, 0xFF283247);

            double ratio = Math.max(0.0, Math.min(1.0, (val - min) / (double) (max - min)));
            int fillW = (int) Math.round(trackW * ratio);
            if (fillW > 0) {
                graphics.fill(trackX, trackY, trackX + fillW, trackY + 4, ACCENT_CYAN);
            }
            int knobX = trackX + Math.max(0, Math.min(trackW - 6, fillW - 3));
            graphics.fill(knobX, trackY - 2, knobX + 6, trackY + 6, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            updateFromMouse(x, width, mx);
            return true;
        }

        @Override
        public void updateFromMouse(int x, int width, double mx) {
            int trackX = x + 10;
            int trackW = width - 20;
            double ratio = Math.max(0.0, Math.min(1.0, (mx - trackX) / trackW));
            float raw = (float) (min + ratio * (max - min));
            float stepped = Math.round(raw / step) * step;
            setter.accept(Math.max(min, Math.min(max, stepped)));
        }
    }

    private final class ButtonEntry implements OptionEntry {
        private final String name;
        private final String description;
        private final Supplier<String> buttonLabel;
        private final Supplier<Boolean> isDanger;
        private final Runnable action;

        ButtonEntry(
                String name,
                String description,
                Supplier<String> buttonLabel,
                Supplier<Boolean> isDanger,
                Runnable action
        ) {
            this.name = name;
            this.description = description;
            this.buttonLabel = buttonLabel;
            this.isDanger = isDanger;
            this.action = action;
        }

        @Override
        public int height() {
            return 40;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            boolean danger = isDanger.get();
            graphics.fill(x, y, x + width, y + height(), BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height(), danger ? DANGER_RED : BORDER_SUBTLE);

            graphics.text(font, name, x + 10, y + 7, danger ? 0xFFFCA5A5 : TEXT_PRIMARY, false);
            graphics.text(font, shorten(font, description, width - 125), x + 10, y + 21, TEXT_MUTED, false);

            String label = buttonLabel.get();
            int btnW = Math.max(96, font.width(label) + 16);
            int btnH = 22;
            int btnX = x + width - btnW - 10;
            int btnY = y + (height() - btnH) / 2;
            boolean btnHover = isInRect(mouseX, mouseY, btnX, btnY, btnW, btnH);

            int bg = danger
                    ? (btnHover ? DANGER_RED : DANGER_RED_DARK)
                    : (btnHover ? 0xFF283550 : 0xFF1E273B);
            graphics.fill(btnX, btnY, btnX + btnW, btnY + btnH, bg);
            drawOutline(graphics, btnX, btnY, btnX + btnW, btnY + btnH, danger ? DANGER_RED : ACCENT_CYAN);
            drawCenteredText(graphics, label, btnX + btnW / 2, btnY + 7, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            action.run();
            return true;
        }
    }

    private static final class DynamicInfoBannerEntry implements OptionEntry {
        private final Supplier<String> messageSupplier;

        DynamicInfoBannerEntry(Supplier<String> messageSupplier) {
            this.messageSupplier = messageSupplier;
        }

        @Override
        public int height() {
            return 32;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            graphics.fill(x, y, x + width, y + height(), 0xFF102033);
            drawOutline(graphics, x, y, x + width, y + height(), 0xFF1D4ED8);
            graphics.text(font, shorten(font, messageSupplier.get(), width - 16), x + 8, y + 12, 0xFF93C5FD, false);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            return false;
        }
    }

    private static final class SessionHistoryEntry implements OptionEntry {
        private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT);

        @Override
        public int height() {
            List<SessionHistoryStorage.SessionRecord> recent = SessionHistoryStorage.getInstance().getRecent(5);
            return recent.isEmpty() ? 34 : 26 + recent.size() * 14;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            List<SessionHistoryStorage.SessionRecord> recent = SessionHistoryStorage.getInstance().getRecent(5);
            graphics.fill(x, y, x + width, y + height(), BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height(), BORDER_SUBTLE);

            graphics.text(font, "Ostatnie sesje (min. 25 bloków)", x + 8, y + 6, ACCENT_CYAN, false);
            if (recent.isEmpty()) {
                graphics.text(font, "Brak zapisanych sesji w historii.", x + 8, y + 19, TEXT_MUTED, false);
                return;
            }
            int rowY = y + 20;
            for (SessionHistoryStorage.SessionRecord r : recent) {
                String date = TIME_FMT.format(new Date(r.timestampMs));
                String area = (r.area == null || r.area.isEmpty()) ? "" : " [" + r.area + "]";
                String line = String.format(
                        Locale.ROOT,
                        "%s — %s blk | ~%s | %sc%s",
                        date,
                        MiningHudOverlay.formatCount(r.blocksMined, true),
                        MiningHudOverlay.formatBph(r.bph),
                        MiningHudOverlay.formatCount(r.coinsEarned, true),
                        area
                );
                graphics.text(font, shorten(font, line, width - 16), x + 8, rowY, 0xFFE2E8F0, false);
                rowY += 14;
            }
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            return false;
        }
    }

    private static final class StatsOverviewEntry implements OptionEntry {
        private final MiningTrackerManager manager;
        private final SkyblockMiningStats skyblockStats;
        private final MiningTrackerConfig config;

        StatsOverviewEntry(MiningTrackerManager manager, SkyblockMiningStats skyblockStats, MiningTrackerConfig config) {
            this.manager = manager;
            this.skyblockStats = skyblockStats;
            this.config = config;
        }

        @Override
        public int height() {
            return 240;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int mouseX, int mouseY) {
            MiningTrackerManager.Snapshot snap = manager.getSnapshot();
            SkyblockMiningStats.Snapshot sb = skyblockStats.getSnapshot();
            int thirdW = (width - 12) / 3;
            int halfW = (width - 6) / 2;

            // Row 1: Session, BPH, Total
            drawStatCard(graphics, font, x, y, thirdW, 33, "Sesja",
                    MiningHudOverlay.formatCount(snap.sessionBlocksMined(), config.isCompactNumbers()), TEXT_PRIMARY);
            drawStatCard(graphics, font, x + thirdW + 6, y, thirdW, 33, "Tempo BPH",
                    snap.warmupComplete() ? "~" + MiningHudOverlay.formatBph(snap.bph()) : "Obliczanie...", 0xFF4ADE80);
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y, width - (thirdW + 6) * 2, 33, "Łącznie",
                    MiningHudOverlay.formatCount(snap.totalBlocksMined(), config.isCompactNumbers()), 0xFFFBBF24);

            // Row 2: Mining Speed, Mining Fortune, Pristine
            drawStatCard(graphics, font, x, y + 39, thirdW, 33, "Mining Speed",
                    sb.miningSpeed() >= 0 ? "⸕" + MiningHudOverlay.formatStat(sb.miningSpeed(), false) : "—", 0xFFFACC15);
            drawStatCard(graphics, font, x + thirdW + 6, y + 39, thirdW, 33, "Mining Fortune",
                    sb.miningFortune() >= 0 ? "☘" + MiningHudOverlay.formatStat(sb.miningFortune(), false) : "—", 0xFFFB923C);
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 39, width - (thirdW + 6) * 2, 33, "Pristine",
                    sb.pristine() >= 0 ? "✧" + MiningHudOverlay.formatStat(sb.pristine(), true) : "—", 0xFFD946EF);

            // Row 3: Sack Gemstones, Pristine Procs, Coins/h
            String sackVal = snap.sackGemstonesRough() >= 0
                    ? MiningHudOverlay.formatCount(snap.sackGemstonesRough(), true)
                            + (snap.sessionSackGemstonesGained() > 0 ? " (+" + MiningHudOverlay.formatCount(snap.sessionSackGemstonesGained(), true) + ")" : "")
                    : "Otwórz /sacks";
            drawStatCard(graphics, font, x, y + 78, thirdW, 33, "Sack Gemy", sackVal, 0xFFF472B6);
            drawStatCard(graphics, font, x + thirdW + 6, y + 78, thirdW, 33, "Pristine Procs",
                    sb.sessionPristineProcs() + " (✧" + MiningHudOverlay.formatCount(sb.sessionPristineFlawedCount(), true) + ")", 0xFFE879F9);

            double coins = SkyblockMiningStats.computeSessionCoins(snap, sb, config);
            String coinsStr = MiningHudOverlay.formatCount(Math.round(coins), true) + "c";
            if (snap.warmupComplete() && snap.activeMiningTimeMs() > 0L && coins > 0) {
                double cph = (coins / (double) snap.activeMiningTimeMs()) * 3_600_000.0;
                coinsStr = "~" + MiningHudOverlay.formatCount(Math.round(cph), true) + "/h";
            }
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 78, width - (thirdW + 6) * 2, 33, "Szac. Zysk (Bazaar)", coinsStr, 0xFFFDE047);

            // Row 4: Ability Cooldown, Fuel / Spread, Chests / Mineshafts
            String abilityVal = !sb.abilityStatus().isEmpty()
                    ? sb.abilityStatus()
                    : String.format(Locale.ROOT, "CD %.1fs", sb.effectiveCooldownSec());
            String abilityTitle = !sb.abilityName().isEmpty() ? sb.abilityName() : "Ability CD";
            drawStatCard(graphics, font, x, y + 117, thirdW, 33, abilityTitle, abilityVal, 0xFFA78BFA);

            String fuelText = sb.fuelCurrent() >= 0 && sb.fuelMax() > 0
                    ? MiningHudOverlay.formatCount(sb.fuelCurrent(), true) + "/" + MiningHudOverlay.formatCount(sb.fuelMax(), true)
                    : (sb.miningSpread() >= 0 ? "▚" + MiningHudOverlay.formatStat(sb.miningSpread(), false) : "—");
            drawStatCard(graphics, font, x + thirdW + 6, y + 117, thirdW, 33,
                    sb.fuelCurrent() >= 0 ? "Paliwo Drilla" : "Mining Spread", fuelText, 0xFF86EFAC);

            long activeSec = snap.activeMiningTimeMs() / 1_000L;
            String thirdCardLabel = sb.areaName().toLowerCase(Locale.ROOT).contains("glacite")
                    ? "Mineshaft"
                    : (sb.sessionPowderChests() > 0 ? "Powder Chests" : "Aktywny czas");
            String thirdCardVal = sb.areaName().toLowerCase(Locale.ROOT).contains("glacite")
                    ? sb.blocksSinceMineshaft() + " blk (" + sb.sessionMineshaftsFound() + ")"
                    : (sb.sessionPowderChests() > 0 ? sb.sessionPowderChests() + " chestów"
                    : String.format(Locale.ROOT, "%dm %02ds", activeSec / 60L, activeSec % 60L));
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 117, width - (thirdW + 6) * 2, 33, thirdCardLabel, thirdCardVal, ACCENT_CYAN);

            // Row 5: Powders
            drawStatCard(graphics, font, x, y + 156, thirdW, 33, "Mithril Powder",
                    sb.mithrilPowder() >= 0 ? MiningHudOverlay.formatCount(sb.mithrilPowder(), true) : "—", 0xFF2DD4BF);
            drawStatCard(graphics, font, x + thirdW + 6, y + 156, thirdW, 33, "Gemstone Powder",
                    sb.gemstonePowder() >= 0 ? MiningHudOverlay.formatCount(sb.gemstonePowder(), true) : "—", 0xFFF472B6);
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 156, width - (thirdW + 6) * 2, 33, "Glacite Powder",
                    sb.glacitePowder() >= 0 ? MiningHudOverlay.formatCount(sb.glacitePowder(), true) : "—", 0xFF60A5FA);

            // Row 6: Commissions & Lobby/Day/Cold
            String commSummary = sb.activeCommissions().isEmpty()
                    ? "Brak danych (/widgets)"
                    : String.join(" | ", sb.activeCommissions());
            drawStatCard(graphics, font, x, y + 195, halfW, 33, "Zlecenia (Commissions)", commSummary, 0xFF93C5FD);

            String envSummary = !sb.lobbyEvent().isEmpty()
                    ? sb.lobbyEvent()
                    : (!Double.isNaN(sb.cold()) ? "Cold: " + MiningHudOverlay.formatStat(sb.cold(), false) + "❄"
                    : (sb.lobbyDay() >= 0 && sb.areaName().toLowerCase(Locale.ROOT).contains("hollows")
                    ? "CH Dzień " + sb.lobbyDay()
                    : (!Double.isNaN(sb.heat()) && sb.heat() > 0 ? "Heat: " + MiningHudOverlay.formatStat(sb.heat(), false) + "♨" : "Strefa: " + (sb.areaName().isEmpty() ? "—" : sb.areaName()))));
            drawStatCard(graphics, font, x + halfW + 6, y + 195, width - halfW - 6, 33, "Lobby / Temperatura", envSummary, 0xFFFDE047);
        }

        private void drawStatCard(GuiGraphicsExtractor graphics, Font font, int x, int y, int w, int h, String label, String value, int valueColor) {
            graphics.fill(x, y, x + w, y + h, BG_CARD);
            drawOutline(graphics, x, y, x + w, y + h, BORDER_SUBTLE);
            graphics.text(font, shorten(font, label, w - 10), x + 8, y + 5, TEXT_MUTED, false);
            graphics.text(font, shorten(font, value, w - 10), x + 8, y + 18, valueColor, true);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, double mx, double my) {
            return false;
        }
    }

    private static String shorten(Font font, String text, int maxWidth) {
        if (maxWidth <= 20 || font.width(text) <= maxWidth) {
            return text;
        }
        String suffix = "...";
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end) + suffix) > maxWidth) {
            end--;
        }
        return text.substring(0, end) + suffix;
    }
}
