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
import net.minecraft.client.input.CharacterEvent;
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
 * Clean cheat-client style configuration GUI with a live global search bar and compact grid layout.
 */
public final class MiningTrackerGuiScreen extends Screen {
    private static final int BG_BACKDROP = 0x9404060A;
    private static final int BG_WINDOW = 0xEE0A0C12;
    private static final int BG_SIDEBAR = 0xF707080D;
    private static final int BG_CARD = 0xFF10141F;
    private static final int BG_CARD_HOVER = 0xFF161C2C;
    private static final int BG_SEARCH = 0xFF0D111B;
    private static final int BORDER_SUBTLE = 0xFF1E2638;
    private static final int BORDER_FOCUS = 0xFF38BDF8;
    private static final int ACCENT_CYAN = 0xFF38BDF8;
    private static final int ACCENT_VIOLET = 0xFFA855F7;
    private static final int TEXT_PRIMARY = 0xFFF8FAFC;
    private static final int TEXT_MUTED = 0xFF8A98B0;
    private static final int TOGGLE_ON = 0xFF22C55E;
    private static final int TOGGLE_OFF = 0xFF263145;
    private static final int DANGER_RED = 0xFFEF4444;
    private static final int DANGER_RED_DARK = 0xFF7F1D1D;

    private static final int SIDEBAR_WIDTH = 136;
    private static final int HEADER_HEIGHT = 36;
    private static final int CARD_GAP = 6;

    private final Screen parent;
    private final MiningTrackerConfig config;
    private final MiningTrackerManager manager;
    private final SkyblockMiningStats skyblockStats;

    private Tab activeTab = Tab.GENERAL;
    private String searchQuery = "";
    private boolean searchFocused = true;
    private double scrollOffset = 0.0;
    private int maxScroll = 0;
    private boolean confirmTotalReset = false;
    private String routeFeedback = "";

    private final List<OptionEntry> currentEntries = new ArrayList<>();
    private final List<PlacedEntry> placedEntries = new ArrayList<>();
    private SliderEntry activeSlider = null;
    private int activeSliderX = 0;
    private int activeSliderW = 100;

    public MiningTrackerGuiScreen(Screen parent) {
        super(Component.literal("Mining Tracker"));
        this.parent = parent;
        this.config = MiningTrackerConfig.getInstance();
        this.manager = MiningTrackerManager.getInstance();
        this.skyblockStats = SkyblockMiningStats.getInstance();
        rebuildEntries();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Custom obsidian backdrop is drawn in extractRenderState
    }

    private int winW() {
        return Math.min(620, Math.max(410, this.width - 28));
    }

    private int winH() {
        return Math.min(390, Math.max(260, this.height - 28));
    }

    private int winX() {
        return (this.width - winW()) / 2;
    }

    private int winY() {
        return (this.height - winH()) / 2;
    }

    private void rebuildEntries() {
        currentEntries.clear();
        scrollOffset = 0.0;
        confirmTotalReset = false;

        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            List<OptionEntry> all = new ArrayList<>();
            for (Tab tab : Tab.values()) {
                if (tab == Tab.STATS) {
                    continue;
                }
                collectEntriesForTab(tab, all);
            }
            collectStatsResetButtons(all);
            for (OptionEntry entry : all) {
                if (entry.matchesSearch(q)) {
                    currentEntries.add(entry);
                }
            }
            return;
        }

        collectEntriesForTab(activeTab, currentEntries);
    }

    private void collectEntriesForTab(Tab tab, List<OptionEntry> out) {
        switch (tab) {
            case GENERAL -> {
                out.add(new ToggleEntry(
                        "Enable HUD Overlay",
                        "Show or hide the mining overlay on screen.",
                        config::isHudEnabled,
                        val -> {
                            config.setHudEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Compact HUD Style",
                        "Combine Speed / Fortune / Pristine into one row.",
                        config::isCompactHudStyle,
                        val -> {
                            config.setCompactHudStyle(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Stats Only With Tool",
                        "Hide SkyBlock stats when not holding a pickaxe/drill.",
                        config::isShowStatsOnlyWithTool,
                        val -> {
                            config.setShowStatsOnlyWithTool(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Text Shadow",
                        "Render crisp drop shadows under HUD text.",
                        config::isTextShadow,
                        config::setTextShadow
                ));
                out.add(new ToggleEntry(
                        "Dark Panel Background",
                        "Draw translucent dark panel with cyan accent bar.",
                        config::isDrawBackground,
                        config::setDrawBackground
                ));
                out.add(new ToggleEntry(
                        "Compact Numbers",
                        "Display 12.4k instead of 12400 on Session & Total.",
                        config::isCompactNumbers,
                        val -> {
                            config.setCompactNumbers(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new IntSliderEntry(
                        "HUD Position X",
                        "Horizontal HUD position in pixels (or use HUD Editor).",
                        0, 1920,
                        config::getHudX,
                        config::setHudX,
                        v -> v + " px"
                ));
                out.add(new IntSliderEntry(
                        "HUD Position Y",
                        "Vertical HUD position in pixels (or use HUD Editor).",
                        0, 1080,
                        config::getHudY,
                        config::setHudY,
                        v -> v + " px"
                ));
                out.add(new FloatSliderEntry(
                        "HUD Scale",
                        "Scale of Stats HUD panel and text.",
                        MiningTrackerConfig.MIN_HUD_SCALE, MiningTrackerConfig.MAX_HUD_SCALE, 0.05f,
                        config::getHudScale,
                        config::setHudScale,
                        v -> String.format(Locale.ROOT, "%.2fx", v)
                ));
            }
            case HUD_LINES -> {
                out.add(toggleHudLine("Session Blocks", "Blocks mined in the active session.", config::isShowSession, config::setShowSession));
                out.add(toggleHudLine("Rate (BPH)", "AFK-filtered blocks per hour prediction.", config::isShowBph, config::setShowBph));
                out.add(toggleHudLine("Total Blocks", "Persistent lifetime blocks mined.", config::isShowTotal, config::setShowTotal));
                out.add(toggleHudLine("Mining Speed", "Live Mining Speed from Tab List (/widgets).", config::isShowMiningSpeed, config::setShowMiningSpeed));
                out.add(toggleHudLine("Mining Fortune", "Live Mining Fortune from Tab List (/widgets).", config::isShowMiningFortune, config::setShowMiningFortune));
                out.add(toggleHudLine("Pristine", "Live Pristine from Tab List (/widgets).", config::isShowPristine, config::setShowPristine));
                out.add(toggleHudLine("Sub-Fortunes", "Ore / Gemstone / Block / Dwarven Metal Fortune.", config::isShowSubFortunes, config::setShowSubFortunes));
                out.add(toggleHudLine("Mining & Gem Spread", "Mining Spread & Gemstone Spread from Tab List.", config::isShowSpread, config::setShowSpread));
                out.add(toggleHudLine("Drill Fuel & BP", "Remaining drill fuel and Breaking Power.", config::isShowDrillInfo, config::setShowDrillInfo));
                out.add(toggleHudLine("Gemstone Sack Total", "Rough gemstone equivalent stored in /sacks.", config::isShowSackGemstones, config::setShowSackGemstones));
                out.add(toggleHudLine("Profit Coins/h & Pristine", "Bazaar earnings/h and Pristine proc counter.", config::isShowPristineCoins, config::setShowPristineCoins));
                out.add(toggleHudLine("Pickaxe Ability & CD", "Active ability name and countdown timer.", config::isShowAbility, config::setShowAbility));
                out.add(toggleHudLine("Powders (+Gains & /h)", "Mithril / Gemstone / Glacite Powder + rate/h.", config::isShowPowders, config::setShowPowders));
                out.add(toggleHudLine("Crystal Hollows Day", "Current server age in Crystal Hollows.", config::isShowLobbyDay, config::setShowLobbyDay));
                out.add(toggleHudLine("Mineshaft Counter", "Blocks mined since last Glacite Mineshaft.", config::isShowMineshaftCounter, config::setShowMineshaftCounter));
                out.add(toggleHudLine("3D Route Status", "Active waypoint name and index (e.g. 3/18).", config::isShowRouteStatus, config::setShowRouteStatus));
                out.add(toggleHudLine("Powder Chests", "Chests uncovered in Crystal Hollows.", config::isShowPowderChests, config::setShowPowderChests));
                out.add(toggleHudLine("Commissions", "Active commissions parsed from Tab List.", config::isShowCommissions, config::setShowCommissions));
                out.add(toggleHudLine("Lobby Events (2x Powder)", "Active lobby mining events (2x Powder, Wind).", config::isShowLobbyEvents, config::setShowLobbyEvents));
                out.add(toggleHudLine("Wind Compass (GWTW)", "Shows if facing Gone with the Wind (+600 Speed).", config::isShowWindDirection, config::setShowWindDirection));
                out.add(toggleHudLine("Cold / Heat", "Glacite Cold level or Magma Fields Heat.", config::isShowHeatCold, config::setShowHeatCold));
                out.add(toggleHudLine("Cold Freeze Timer", "Estimated countdown to -100 Cold.", config::isShowColdFreezeTimer, config::setShowColdFreezeTimer));
            }
            case CH_MAP -> {
                MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                out.add(new DynamicInfoBannerEntry(() -> {
                    int found = routeMgr.getSnapshot().structureMarkers().size();
                    return "CH Radar Map | Discovered Structures: " + found + " | Drag independently in HUD Editor";
                }));
                out.add(new ToggleEntry(
                        "Enable CH Radar Map",
                        "Show the independent Crystal Hollows radar mini-map.",
                        config::isShowCrystalHollowsMap,
                        config::setShowCrystalHollowsMap
                ));
                out.add(new ToggleEntry(
                        "Structure Finder (8 Chunks)",
                        "Auto-detect Grotto, Divan, Temple, Queen, Corleone & Bal.",
                        config::isMapShowStructureFinder,
                        config::setMapShowStructureFinder
                ));
                out.add(new ToggleEntry(
                        "Show Biome Quadrants",
                        "Draw Jungle, Mithril, Goblin, Precursor & Nucleus zones.",
                        config::isMapShowQuadrants,
                        config::setMapShowQuadrants
                ));
                out.add(new ToggleEntry(
                        "Show Structure Names",
                        "Display compact structure labels directly on the map.",
                        config::isMapShowStructureNames,
                        config::setMapShowStructureNames
                ));
                out.add(new ToggleEntry(
                        "Show Route Waypoints",
                        "Plot loaded mining route waypoints onto the CH radar.",
                        config::isMapShowRouteWaypoints,
                        config::setMapShowRouteWaypoints
                ));
                out.add(new ToggleEntry(
                        "Show Coords & Magma Tag",
                        "Show X Y Z footer bar and Magma warning below map.",
                        config::isMapShowCoords,
                        config::setMapShowCoords
                ));
                out.add(new ToggleEntry(
                        "Show Structure Checklist",
                        "Show Polar-style Divan/Temple/City/King/Queen/Bal bar.",
                        config::isMapShowChecklist,
                        config::setMapShowChecklist
                ));
                out.add(new ToggleEntry(
                        "Render Structures in 3D",
                        "Draw 3D world boxes for auto-scanned CH structures.",
                        config::isMapRenderStructures3d,
                        config::setMapRenderStructures3d
                ));
                out.add(new ButtonEntry(
                        "Rescan Loaded Chunks",
                        "Re-scan chunks within radius for Crystal Hollows structures.",
                        () -> "Rescan",
                        () -> false,
                        skyblockStats::rescanCrystalHollowsChunks
                ));
                out.add(new ButtonEntry(
                        "Clear Map Structures",
                        "Clear discovered structure pins on map and rescan.",
                        () -> "Clear Pins",
                        () -> false,
                        () -> {
                            routeMgr.clearStructureMarkers();
                            skyblockStats.rescanCrystalHollowsChunks();
                        }
                ));
                out.add(new IntSliderEntry(
                        "Structure Scan Radius",
                        "Loaded chunk scan radius around player (up to 8 chunks).",
                        2, 8,
                        config::getMapScanRadiusChunks,
                        config::setMapScanRadiusChunks,
                        c -> c + " chunks (" + (c * 16) + "b)"
                ));
                out.add(new IntSliderEntry(
                        "Map Size (px)",
                        "Base square size of the CH radar before scaling.",
                        64, 180,
                        config::getMapSizePx,
                        config::setMapSizePx,
                        px -> px + " px"
                ));
                out.add(new FloatSliderEntry(
                        "Map Scale",
                        "Independent scale multiplier of the CH radar map.",
                        MiningTrackerConfig.MIN_HUD_SCALE, MiningTrackerConfig.MAX_HUD_SCALE, 0.05f,
                        config::getMapScale,
                        config::setMapScale,
                        v -> String.format(Locale.ROOT, "%.2fx", v)
                ));
                out.add(new IntSliderEntry(
                        "Map Background Opacity",
                        "Transparency of the CH radar backdrop.",
                        0, 100,
                        config::getMapBgOpacityPct,
                        config::setMapBgOpacityPct,
                        pct -> pct + "%"
                ));
                out.add(new IntSliderEntry(
                        "Map Position X",
                        "Horizontal screen position (or drag in Edit HUD Pos).",
                        0, 1920,
                        config::getMapX,
                        config::setMapX,
                        v -> v + " px"
                ));
                out.add(new IntSliderEntry(
                        "Map Position Y",
                        "Vertical screen position (or drag in Edit HUD Pos).",
                        0, 1080,
                        config::getMapY,
                        config::setMapY,
                        v -> v + " px"
                ));
            }
            case ABILITY_ALERTS -> {
                out.add(new DynamicInfoBannerEntry(() -> String.format(
                        Locale.ROOT,
                        "Effective CD (Speed Boost): %.1fs | Auto-Calibrate: %s",
                        skyblockStats.getEffectiveCooldownSeconds("Mining Speed Boost"),
                        config.isAutoCalibrateCooldown() ? "ON" : "OFF"
                )));
                out.add(new ToggleEntry(
                        "Sky Mall (-20% CD)",
                        "Apply Sky Mall -20% Pickaxe Ability Cooldown.",
                        config::isSkyMallCooldownEnabled,
                        val -> {
                            config.setSkyMallCooldownEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Bal Pet (-10% CD)",
                        "Apply Bal Pet Chimney cooldown reduction.",
                        config::isBalPetCooldownEnabled,
                        val -> {
                            config.setBalPetCooldownEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Additive Cooldown Stack",
                        "OFF = multiplicative (0.9*0.8*0.9), ON = additive.",
                        config::isAdditiveCooldownStacking,
                        val -> {
                            config.setAdditiveCooldownStacking(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Auto-Calibrate CD",
                        "Learn exact server cooldowns from chat & Tab List.",
                        config::isAutoCalibrateCooldown,
                        config::setAutoCalibrateCooldown
                ));
                out.add(new ToggleEntry(
                        "Ability Ready Sound",
                        "Play subtle chime when Pickaxe Ability comes off CD.",
                        config::isAbilityReadySound,
                        config::setAbilityReadySound
                ));
                out.add(new ToggleEntry(
                        "2x Powder Event Alert",
                        "Show banner and chime when 2x Powder starts.",
                        config::isEvent2xPowderAlert,
                        config::setEvent2xPowderAlert
                ));
                out.add(new ToggleEntry(
                        "Rare Spawn Alerts",
                        "Alert on Golden Goblin, Worm/Scatha, Grotto & Shaft.",
                        config::isRareSpawnAlerts,
                        config::setRareSpawnAlerts
                ));
                out.add(new IntSliderEntry(
                        "Drill Cooldown Reduction (%)",
                        "Fuel tank CDR (e.g. 10% Perfectly-Cut, also read from lore).",
                        0, 35,
                        config::getDrillAbilityCooldownPct,
                        config::setDrillAbilityCooldownPct,
                        pct -> "-" + pct + "%"
                ));
                out.add(new IntSliderEntry(
                        "Extra Cooldown Offset (%)",
                        "Manual cooldown adjustment (-25% to +35%).",
                        -25, 35,
                        config::getExtraCooldownReductionPct,
                        config::setExtraCooldownReductionPct,
                        pct -> (pct >= 0 ? "-" : "+") + Math.abs(pct) + "%"
                ));
                out.add(new IntSliderEntry(
                        "Pickobulus Base CD (s)",
                        "Base Pickobulus cooldown (40s - 60s by level).",
                        40, 60,
                        config::getPickobulusBaseCooldownSec,
                        config::setPickobulusBaseCooldownSec,
                        sec -> sec + "s"
                ));
                out.add(new IntSliderEntry(
                        "Low Drill Fuel Alert (%)",
                        "Highlight fuel red below selected percentage.",
                        0, 50,
                        config::getLowFuelThresholdPct,
                        config::setLowFuelThresholdPct,
                        pct -> pct + "%"
                ));
                out.add(new IntSliderEntry(
                        "High Cold Alarm (Glacite)",
                        "Red HUD highlight + audio warning at Cold threshold.",
                        0, 95,
                        config::getHighColdThreshold,
                        config::setHighColdThreshold,
                        val -> "-" + val + "❄"
                ));
            }
            case SKYBLOCK_PROFITS -> {
                out.add(new DynamicInfoBannerEntry(() ->
                        "Hypixel Bazaar API: " + BazaarPriceService.getInstance().getStatusText()
                ));
                out.add(new ToggleEntry(
                        "Live Bazaar API Prices",
                        "Fetch live gemstone & mining prices from Hypixel API.",
                        config::isUseBazaarPrices,
                        val -> {
                            config.setUseBazaarPrices(val);
                            if (val) BazaarPriceService.getInstance().refreshAsync();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Use Sell Offer Price",
                        "OFF = Instant Sell price, ON = Sell Offer price.",
                        config::isBazaarUseSellOffer,
                        val -> {
                            config.setBazaarUseSellOffer(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Track Pristine & Coins/h",
                        "Track per-gem PRISTINE! drops and Coins/h.",
                        config::isTrackPristineAndCoins,
                        config::setTrackPristineAndCoins
                ));
                out.add(new ToggleEntry(
                        "Include Mining Sack Profit",
                        "Add Umber, Tungsten, Glacite & Mithril to Coins/h.",
                        config::isIncludeMiningSackProfit,
                        val -> {
                            config.setIncludeMiningSackProfit(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Hypixel Custom Mining",
                        "Track server packets for gems, mithril, ores & stone.",
                        config::isHypixelMode,
                        config::setHypixelMode
                ));
                out.add(new ToggleEntry(
                        "Count Mining Spread",
                        "Count extra blocks from Mole, Spread & Pickobulus.",
                        config::isCountMiningSpread,
                        config::setCountMiningSpread
                ));
                out.add(new ToggleEntry(
                        "Mining Tools Only",
                        "Count blocks only when holding a mining tool.",
                        config::isRequireMiningTool,
                        config::setRequireMiningTool
                ));
                out.add(new ToggleEntry(
                        "Track Powder Chests",
                        "Count treasure chests uncovered in Crystal Hollows.",
                        config::isTrackPowderChests,
                        config::setTrackPowderChests
                ));
                out.add(new ToggleEntry(
                        "3D Powder Chest Glow",
                        "Render gold 3D box around unopened CH chests.",
                        config::isHighlightPowderChests,
                        config::setHighlightPowderChests
                ));
                out.add(new ToggleEntry(
                        "Hide Chest Chat Spam",
                        "Mute minor chest loot messages (still counts them!).",
                        config::isHideChestChatSpam,
                        config::setHideChestChatSpam
                ));
                out.add(new ButtonEntry(
                        "Refresh Bazaar Prices",
                        "Fetch latest prices from api.hypixel.net immediately.",
                        () -> "Fetch Now",
                        () -> false,
                        () -> BazaarPriceService.getInstance().refreshAsync()
                ));
                out.add(new IntSliderEntry(
                        "Fallback Flawed Gem Price",
                        "Used if Bazaar API is disabled or offline.",
                        100, 5_000,
                        config::getFlawedGemstonePrice,
                        config::setFlawedGemstonePrice,
                        c -> c + " c"
                ));
                out.add(new IntSliderEntry(
                        "AFK Idle Threshold",
                        "Gaps above this count as 250ms reaction in BPH.",
                        MiningTrackerConfig.MIN_IDLE_THRESHOLD_MS, MiningTrackerConfig.MAX_IDLE_THRESHOLD_MS,
                        config::getIdleThresholdMs,
                        config::setIdleThresholdMs,
                        ms -> String.format(Locale.ROOT, "%.1f s", ms / 1000.0)
                ));
            }
            case ROUTES -> {
                MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                out.add(new DynamicInfoBannerEntry(() -> {
                    MiningRouteManager.RouteSnapshot rs = routeMgr.getSnapshot();
                    String base = "Profile: " + rs.activeRouteName() + " | Waypoints: " + rs.waypoints().size()
                            + " | Markers: " + rs.structureMarkers().size();
                    return routeFeedback.isEmpty() ? base : routeFeedback;
                }));
                out.add(new ToggleEntry(
                        "Render 3D Routes",
                        "Show Coleweight waypoint boxes, labels and guide lines.",
                        config::isRouteEnabled,
                        val -> {
                            config.setRouteEnabled(val);
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ToggleEntry(
                        "Auto-Advance Waypoint",
                        "Advance to next waypoint automatically on arrival.",
                        config::isRouteAutoAdvance,
                        config::setRouteAutoAdvance
                ));
                out.add(new ToggleEntry(
                        "Line From Player",
                        "Draw green 3D line from player to active waypoint.",
                        config::isRoutePlayerLine,
                        config::setRoutePlayerLine
                ));
                out.add(new ToggleEntry(
                        "Corpse Finder (Mineshaft)",
                        "Highlight Lapis/Umber/Tungsten/Vanguard Corpses in 3D.",
                        config::isMineshaftCorpseFinder,
                        config::setMineshaftCorpseFinder
                ));
                out.add(new ToggleEntry(
                        "Mineshaft Exit Marker",
                        "Mark Mineshaft exit spawn and clear old portal.",
                        config::isMineshaftAutoExitWaypoint,
                        config::setMineshaftAutoExitWaypoint
                ));
                out.add(new ToggleEntry(
                        "Puzzler Solver (Dwarven)",
                        "Highlight the correct [NPC] Puzzler block in 3D.",
                        config::isPuzzlerSolver,
                        config::setPuzzlerSolver
                ));
                out.add(new ToggleEntry(
                        "Fetchur & Muncher Helper",
                        "Print exact Fetchur / Fossil Muncher answer in chat.",
                        config::isFetchurSolver,
                        config::setFetchurSolver
                ));
                out.add(new ToggleEntry(
                        "Fossil Excavator Solver",
                        "Highlight best probability tiles inside Excavator GUI.",
                        config::isFossilExcavatorSolver,
                        config::setFossilExcavatorSolver
                ));
                out.add(new ButtonEntry(
                        "Switch Route Profile",
                        "Cycle saved route profiles (/mt route save <name>).",
                        routeMgr::getActiveRouteName,
                        () -> false,
                        () -> {
                            String next = routeMgr.cycleRoute();
                            routeFeedback = "Active profile: " + next;
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ButtonEntry(
                        "Import Route (Clipboard)",
                        "Supports Coleweight JSON, Skytils, Base64 & XYZ lines.",
                        () -> "Import",
                        () -> false,
                        () -> {
                            int count = routeMgr.importFromClipboard();
                            routeFeedback = count > 0
                                    ? "Imported " + count + " waypoints!"
                                    : "Clipboard does not contain a valid route.";
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ButtonEntry(
                        "Export Route (Clipboard)",
                        "Copy active route as Coleweight JSON to clipboard.",
                        () -> "Export",
                        () -> false,
                        () -> {
                            routeMgr.exportToClipboard();
                            routeFeedback = "Copied route (" + routeMgr.getSnapshot().waypoints().size() + " pts) to clipboard!";
                        }
                ));
                out.add(new ButtonEntry(
                        "Add Waypoint Here",
                        "Append the block under your feet to active route.",
                        () -> "Add Point",
                        () -> false,
                        () -> {
                            routeMgr.addWaypointAtPlayer(Minecraft.getInstance().player, null);
                            routeFeedback = "Added waypoint! Total: " + routeMgr.getSnapshot().waypoints().size();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ButtonEntry(
                        "Previous Waypoint",
                        "Step route index backward (or /mt route prev).",
                        () -> "Prev",
                        () -> false,
                        () -> {
                            routeMgr.prevWaypoint();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ButtonEntry(
                        "Next Waypoint",
                        "Step route index forward (or /mt route next).",
                        () -> "Next",
                        () -> false,
                        () -> {
                            routeMgr.nextWaypoint();
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new ButtonEntry(
                        "Clear Route & Markers",
                        "Delete current route points and Wishing Compass pins.",
                        () -> "Clear All",
                        () -> false,
                        () -> {
                            routeMgr.clearRoute();
                            routeMgr.clearStructureMarkers();
                            routeFeedback = "Cleared route and markers.";
                            MiningHudOverlay.invalidateCache();
                        }
                ));
                out.add(new FloatSliderEntry(
                        "Waypoint Advance Radius",
                        "Distance in blocks before advancing to next point.",
                        1.5f, 8.0f, 0.5f,
                        config::getRouteAdvanceRadius,
                        config::setRouteAdvanceRadius,
                        r -> String.format(Locale.ROOT, "%.1f b", r)
                ));
            }
            case STATS -> {
                out.add(new StatsOverviewEntry(manager, skyblockStats, config));
                out.add(new SessionHistoryEntry());
                collectStatsResetButtons(out);
            }
        }
    }

    private void collectStatsResetButtons(List<OptionEntry> out) {
        out.add(new ButtonEntry(
                "Reset Cooldown Calibration",
                "Clear server-calibrated Pickaxe Ability cooldowns.",
                () -> "Reset CD",
                () -> false,
                () -> {
                    skyblockStats.resetCalibratedCooldowns();
                    MiningHudOverlay.invalidateCache();
                }
        ));
        out.add(new ButtonEntry(
                "Reset Current Session",
                "Archive session to history and zero session counters.",
                () -> "Reset Session",
                () -> false,
                () -> {
                    manager.resetSession();
                    skyblockStats.resetSessionTracking();
                    MiningHudOverlay.invalidateCache();
                }
        ));
        out.add(new ButtonEntry(
                "Reset Lifetime Total",
                "Zero total blocks stored in mining_stats.json (2 clicks).",
                () -> confirmTotalReset ? "CONFIRM!" : "Reset Total",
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

    private ToggleEntry toggleHudLine(String name, String desc, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return new ToggleEntry(name, desc, getter, val -> {
            setter.accept(val);
            MiningHudOverlay.invalidateCache();
        });
    }

    private void computeLayout(int contentX, int contentW, int listTop) {
        placedEntries.clear();
        int curY = listTop;
        int halfW = (contentW - CARD_GAP) / 2;
        int i = 0;

        while (i < currentEntries.size()) {
            OptionEntry e = currentEntries.get(i);
            if (!e.isHalfWidth()) {
                int h = e.height();
                placedEntries.add(new PlacedEntry(e, contentX, curY, contentW, h));
                curY += h + CARD_GAP;
                i++;
            } else {
                OptionEntry next = (i + 1 < currentEntries.size() && currentEntries.get(i + 1).isHalfWidth())
                        ? currentEntries.get(i + 1)
                        : null;
                if (next != null) {
                    int h = Math.max(e.height(), next.height());
                    placedEntries.add(new PlacedEntry(e, contentX, curY, halfW, h));
                    placedEntries.add(new PlacedEntry(next, contentX + halfW + CARD_GAP, curY, contentW - halfW - CARD_GAP, h));
                    curY += h + CARD_GAP;
                    i += 2;
                } else {
                    int h = e.height();
                    placedEntries.add(new PlacedEntry(e, contentX, curY, contentW, h));
                    curY += h + CARD_GAP;
                    i++;
                }
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, BG_BACKDROP);

        int wx = winX();
        int wy = winY();
        int ww = winW();
        int wh = winH();

        // Main client shell
        graphics.fill(wx, wy, wx + ww, wy + wh, BG_WINDOW);
        graphics.fill(wx, wy, wx + SIDEBAR_WIDTH, wy + wh, BG_SIDEBAR);

        // Top neon gradient strip
        graphics.fill(wx, wy, wx + ww / 2, wy + 2, ACCENT_CYAN);
        graphics.fill(wx + ww / 2, wy, wx + ww, wy + 2, ACCENT_VIOLET);

        drawOutline(graphics, wx, wy, wx + ww, wy + wh, BORDER_SUBTLE);
        graphics.fill(wx + SIDEBAR_WIDTH, wy + 2, wx + SIDEBAR_WIDTH + 1, wy + wh - 1, BORDER_SUBTLE);

        // Client branding
        graphics.text(this.font, "MINING", wx + 12, wy + 10, ACCENT_CYAN, true);
        graphics.text(this.font, "TRACKER", wx + 12 + this.font.width("MINING "), wy + 10, TEXT_PRIMARY, true);
        graphics.text(this.font, "26.2 CLIENT", wx + 12, wy + 22, TEXT_MUTED, false);

        // Sidebar tabs
        boolean searching = !searchQuery.trim().isEmpty();
        int tabY = wy + 42;
        for (Tab tab : Tab.values()) {
            boolean selected = !searching && (tab == activeTab);
            boolean hovered = isInRect(mouseX, mouseY, wx + 6, tabY, SIDEBAR_WIDTH - 12, 22);

            if (selected) {
                graphics.fill(wx + 6, tabY, wx + SIDEBAR_WIDTH - 6, tabY + 22, 0xFF151E30);
                graphics.fill(wx + 6, tabY + 3, wx + 8, tabY + 19, ACCENT_CYAN);
            } else if (hovered) {
                graphics.fill(wx + 6, tabY, wx + SIDEBAR_WIDTH - 6, tabY + 22, 0xFF101522);
            }

            int textColor = selected ? TEXT_PRIMARY : (hovered ? 0xFFE2E8F0 : TEXT_MUTED);
            graphics.text(this.font, tab.label, wx + 14, tabY + 7, textColor, false);
            tabY += 25;
        }

        // Bottom HUD Editor button in sidebar
        int editorBtnX = wx + 8;
        int editorBtnY = wy + wh - 30;
        int editorBtnW = SIDEBAR_WIDTH - 16;
        int editorBtnH = 22;
        boolean editorHovered = isInRect(mouseX, mouseY, editorBtnX, editorBtnY, editorBtnW, editorBtnH);
        graphics.fill(editorBtnX, editorBtnY, editorBtnX + editorBtnW, editorBtnY + editorBtnH,
                editorHovered ? 0xFF0284C7 : 0xFF0C3B59);
        drawOutline(graphics, editorBtnX, editorBtnY, editorBtnX + editorBtnW, editorBtnY + editorBtnH, ACCENT_CYAN);
        drawCenteredText(graphics, "Edit HUD Pos", editorBtnX + editorBtnW / 2, editorBtnY + 7, TEXT_PRIMARY);

        // Header: Tab title + Search Bar + Close button
        int contentX = wx + SIDEBAR_WIDTH + 10;
        int contentW = ww - SIDEBAR_WIDTH - 20;
        String headerTitle = searching
                ? "Search: \"" + searchQuery + "\" (" + currentEntries.size() + ")"
                : activeTab.title;
        graphics.text(this.font, shorten(this.font, headerTitle, contentW - 196), contentX, wy + 13, TEXT_PRIMARY, true);

        // Search box
        int searchW = 156;
        int searchH = 18;
        int searchX = wx + ww - 28 - searchW;
        int searchY = wy + 9;
        graphics.fill(searchX, searchY, searchX + searchW, searchY + searchH, BG_SEARCH);
        drawOutline(graphics, searchX, searchY, searchX + searchW, searchY + searchH,
                searchFocused ? BORDER_FOCUS : BORDER_SUBTLE);

        String displaySearch = searchQuery.isEmpty()
                ? "Search settings..."
                : searchQuery + ((searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L) ? "_" : "");
        int searchTextColor = searchQuery.isEmpty() ? 0xFF5A657A : TEXT_PRIMARY;
        graphics.text(this.font, shorten(this.font, displaySearch, searchW - 22), searchX + 6, searchY + 5, searchTextColor, false);

        if (!searchQuery.isEmpty()) {
            int clrX = searchX + searchW - 14;
            graphics.text(this.font, "x", clrX + 3, searchY + 5, 0xFF94A3B8, false);
        }

        // Close button
        int closeX = wx + ww - 22;
        int closeY = wy + 9;
        boolean closeHovered = isInRect(mouseX, mouseY, closeX, closeY, 16, 16);
        graphics.fill(closeX, closeY, closeX + 16, closeY + 16, closeHovered ? DANGER_RED : 0xFF171E2C);
        drawCenteredText(graphics, "x", closeX + 8, closeY + 4, TEXT_PRIMARY);

        graphics.fill(wx + SIDEBAR_WIDTH + 1, wy + HEADER_HEIGHT, wx + ww - 1, wy + HEADER_HEIGHT + 1, BORDER_SUBTLE);

        // Scrollable grid area
        int listTop = wy + HEADER_HEIGHT + 8;
        int listBottom = wy + wh - 10;
        int listHeight = listBottom - listTop;

        computeLayout(contentX, contentW, listTop);
        int totalContentHeight = 0;
        if (!placedEntries.isEmpty()) {
            PlacedEntry last = placedEntries.getLast();
            totalContentHeight = (last.y + last.h) - listTop;
        }
        maxScroll = Math.max(0, totalContentHeight - listHeight);
        scrollOffset = Math.max(0.0, Math.min(maxScroll, scrollOffset));

        graphics.enableScissor(contentX - 2, listTop, wx + ww - 6, listBottom);
        if (placedEntries.isEmpty()) {
            graphics.text(this.font, "No settings match \"" + searchQuery + "\".", contentX + 4, listTop + 8, TEXT_MUTED, false);
        } else {
            int offset = (int) scrollOffset;
            for (PlacedEntry pe : placedEntries) {
                int drawY = pe.y - offset;
                if (drawY + pe.h >= listTop && drawY <= listBottom) {
                    pe.entry.render(graphics, this.font, pe.x, drawY, pe.w, pe.h, mouseX, mouseY);
                }
            }
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int trackX = wx + ww - 5;
            int thumbH = Math.max(20, (int) ((listHeight / (double) totalContentHeight) * listHeight));
            int thumbY = listTop + (int) ((scrollOffset / maxScroll) * (listHeight - thumbH));
            graphics.fill(trackX, listTop, trackX + 2, listBottom, 0x26FFFFFF);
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

        // Close button
        if (isInRect(mx, my, wx + ww - 22, wy + 9, 16, 16)) {
            onClose();
            return true;
        }

        // Search box click + clear icon
        int searchW = 156;
        int searchH = 18;
        int searchX = wx + ww - 28 - searchW;
        int searchY = wy + 9;
        if (isInRect(mx, my, searchX, searchY, searchW, searchH)) {
            searchFocused = true;
            if (!searchQuery.isEmpty() && mx >= searchX + searchW - 16) {
                searchQuery = "";
                rebuildEntries();
            }
            return true;
        }
        searchFocused = false;

        // HUD Editor button
        if (isInRect(mx, my, wx + 8, wy + wh - 30, SIDEBAR_WIDTH - 16, 22)) {
            config.save();
            MiningHudOverlay.invalidateCache();
            Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this));
            return true;
        }

        // Sidebar tabs
        int tabY = wy + 42;
        for (Tab tab : Tab.values()) {
            if (isInRect(mx, my, wx + 6, tabY, SIDEBAR_WIDTH - 12, 22)) {
                activeTab = tab;
                searchQuery = "";
                routeFeedback = "";
                rebuildEntries();
                return true;
            }
            tabY += 25;
        }

        int contentX = wx + SIDEBAR_WIDTH + 10;
        int contentW = ww - SIDEBAR_WIDTH - 20;
        int listTop = wy + HEADER_HEIGHT + 8;
        int listBottom = wy + wh - 10;

        if (my >= listTop && my <= listBottom && mx >= contentX && mx <= contentX + contentW) {
            computeLayout(contentX, contentW, listTop);
            int offset = (int) scrollOffset;
            for (PlacedEntry pe : placedEntries) {
                int drawY = pe.y - offset;
                if (mx >= pe.x && mx <= pe.x + pe.w && my >= drawY && my <= drawY + pe.h) {
                    if (pe.entry instanceof SliderEntry slider) {
                        activeSlider = slider;
                        activeSliderX = pe.x;
                        activeSliderW = pe.w;
                    }
                    if (pe.entry.mouseClicked(pe.x, drawY, pe.w, pe.h, mx, my)) {
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (activeSlider != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            activeSlider.updateFromMouse(activeSliderX, activeSliderW, event.x());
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
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            if (!searchQuery.isEmpty()) {
                searchQuery = "";
                rebuildEntries();
                return true;
            }
            onClose();
            return true;
        }
        if (searchFocused && (key == InputConstants.KEY_BACKSPACE || key == InputConstants.KEY_DELETE)) {
            if (!searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                rebuildEntries();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (searchFocused) {
            int cp = event.codepoint();
            if (!Character.isISOControl(cp) && searchQuery.length() < 32) {
                searchQuery += event.codepointAsString();
                rebuildEntries();
                return true;
            }
        }
        return super.charTyped(event);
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
        GENERAL("General", "HUD appearance, scale & screen placement"),
        HUD_LINES("HUD Lines", "Toggle individual metrics displayed on HUD"),
        CH_MAP("CH Map", "Crystal Hollows radar customization & 8-chunk structure finder"),
        ABILITY_ALERTS("Ability & Alerts", "Cooldown stacking (Drill + Sky Mall + Bal) & alerts"),
        SKYBLOCK_PROFITS("SkyBlock & Profit", "Bazaar API, Custom Mining, Chests & AFK filter"),
        ROUTES("Routes & Solvers", "3D routes, Mineshaft Corpses, Puzzler & Excavator"),
        STATS("Stats & History", "Live overview, session log & data resets");

        final String label;
        final String title;

        Tab(String label, String title) {
            this.label = label;
            this.title = title;
        }
    }

    private record PlacedEntry(OptionEntry entry, int x, int y, int w, int h) {
    }

    private interface OptionEntry {
        int height();

        default boolean isHalfWidth() {
            return false;
        }

        default boolean matchesSearch(String query) {
            return false;
        }

        void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY);

        boolean mouseClicked(int x, int y, int width, int height, double mx, double my);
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
        public boolean isHalfWidth() {
            return true;
        }

        @Override
        public boolean matchesSearch(String query) {
            return name.toLowerCase(Locale.ROOT).contains(query)
                    || description.toLowerCase(Locale.ROOT).contains(query);
        }

        @Override
        public int height() {
            return 34;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height);
            boolean enabled = getter.get();
            graphics.fill(x, y, x + width, y + height, hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height, hovered ? 0xFF2B3954 : BORDER_SUBTLE);
            if (enabled) {
                graphics.fill(x, y + 4, x + 2, y + height - 4, TOGGLE_ON);
            }

            graphics.text(font, shorten(font, name, width - 46), x + 8, y + 6, TEXT_PRIMARY, false);
            graphics.text(font, shorten(font, description, width - 46), x + 8, y + 18, TEXT_MUTED, false);

            int pillW = 28;
            int pillH = 14;
            int pillX = x + width - pillW - 7;
            int pillY = y + (height - pillH) / 2;

            graphics.fill(pillX, pillY, pillX + pillW, pillY + pillH, enabled ? TOGGLE_ON : TOGGLE_OFF);
            drawOutline(graphics, pillX, pillY, pillX + pillW, pillY + pillH, enabled ? 0xFF4ADE80 : 0xFF3E4C66);

            int knobX = enabled ? (pillX + pillW - 11) : (pillX + 2);
            graphics.fill(knobX, pillY + 2, knobX + 9, pillY + pillH - 2, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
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
        public boolean matchesSearch(String query) {
            return name.toLowerCase(Locale.ROOT).contains(query)
                    || description.toLowerCase(Locale.ROOT).contains(query);
        }

        @Override
        public int height() {
            return 42;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height);
            graphics.fill(x, y, x + width, y + height, hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height, BORDER_SUBTLE);

            int val = getter.get();
            String valStr = formatter.apply(val);
            graphics.text(font, name, x + 9, y + 6, TEXT_PRIMARY, false);
            graphics.text(font, valStr, x + width - font.width(valStr) - 9, y + 6, ACCENT_CYAN, false);
            graphics.text(font, shorten(font, description, width - 18), x + 9, y + 17, TEXT_MUTED, false);

            int trackX = x + 9;
            int trackW = width - 18;
            int trackY = y + 31;
            graphics.fill(trackX, trackY, trackX + trackW, trackY + 3, 0xFF222B3E);

            double ratio = Math.max(0.0, Math.min(1.0, (val - min) / (double) (max - min)));
            int fillW = (int) Math.round(trackW * ratio);
            if (fillW > 0) {
                graphics.fill(trackX, trackY, trackX + fillW, trackY + 3, ACCENT_CYAN);
            }
            int knobX = trackX + Math.max(0, Math.min(trackW - 5, fillW - 2));
            graphics.fill(knobX, trackY - 2, knobX + 5, trackY + 5, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
            updateFromMouse(x, width, mx);
            return true;
        }

        @Override
        public void updateFromMouse(int x, int width, double mx) {
            int trackX = x + 9;
            int trackW = width - 18;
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
        public boolean matchesSearch(String query) {
            return name.toLowerCase(Locale.ROOT).contains(query)
                    || description.toLowerCase(Locale.ROOT).contains(query);
        }

        @Override
        public int height() {
            return 42;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height);
            graphics.fill(x, y, x + width, y + height, hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height, BORDER_SUBTLE);

            float val = getter.get();
            String valStr = formatter.apply(val);
            graphics.text(font, name, x + 9, y + 6, TEXT_PRIMARY, false);
            graphics.text(font, valStr, x + width - font.width(valStr) - 9, y + 6, ACCENT_CYAN, false);
            graphics.text(font, shorten(font, description, width - 18), x + 9, y + 17, TEXT_MUTED, false);

            int trackX = x + 9;
            int trackW = width - 18;
            int trackY = y + 31;
            graphics.fill(trackX, trackY, trackX + trackW, trackY + 3, 0xFF222B3E);

            double ratio = Math.max(0.0, Math.min(1.0, (val - min) / (double) (max - min)));
            int fillW = (int) Math.round(trackW * ratio);
            if (fillW > 0) {
                graphics.fill(trackX, trackY, trackX + fillW, trackY + 3, ACCENT_CYAN);
            }
            int knobX = trackX + Math.max(0, Math.min(trackW - 5, fillW - 2));
            graphics.fill(knobX, trackY - 2, knobX + 5, trackY + 5, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
            updateFromMouse(x, width, mx);
            return true;
        }

        @Override
        public void updateFromMouse(int x, int width, double mx) {
            int trackX = x + 9;
            int trackW = width - 18;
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
        public boolean isHalfWidth() {
            return true;
        }

        @Override
        public boolean matchesSearch(String query) {
            return name.toLowerCase(Locale.ROOT).contains(query)
                    || description.toLowerCase(Locale.ROOT).contains(query);
        }

        @Override
        public int height() {
            return 34;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            boolean danger = isDanger.get();
            boolean hovered = isInRect(mouseX, mouseY, x, y, width, height);
            graphics.fill(x, y, x + width, y + height, hovered ? BG_CARD_HOVER : BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height, danger ? DANGER_RED : BORDER_SUBTLE);

            String label = buttonLabel.get();
            int btnW = Math.max(58, Math.min(92, font.width(label) + 14));
            int btnH = 20;
            int btnX = x + width - btnW - 7;
            int btnY = y + (height - btnH) / 2;
            boolean btnHover = isInRect(mouseX, mouseY, btnX, btnY, btnW, btnH);

            graphics.text(font, shorten(font, name, width - btnW - 18), x + 8, y + 6, danger ? 0xFFFCA5A5 : TEXT_PRIMARY, false);
            graphics.text(font, shorten(font, description, width - btnW - 18), x + 8, y + 18, TEXT_MUTED, false);

            int bg = danger
                    ? (btnHover ? DANGER_RED : DANGER_RED_DARK)
                    : (btnHover ? 0xFF25324B : 0xFF172033);
            graphics.fill(btnX, btnY, btnX + btnW, btnY + btnH, bg);
            drawOutline(graphics, btnX, btnY, btnX + btnW, btnY + btnH, danger ? DANGER_RED : ACCENT_CYAN);
            drawCenteredText(graphics, shorten(font, label, btnW - 6), btnX + btnW / 2, btnY + 6, TEXT_PRIMARY);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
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
            return 26;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            graphics.fill(x, y, x + width, y + height, 0xFF0D1B2D);
            drawOutline(graphics, x, y, x + width, y + height, 0xFF1D4ED8);
            graphics.text(font, shorten(font, messageSupplier.get(), width - 16), x + 8, y + 9, 0xFF93C5FD, false);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
            return false;
        }
    }

    private static final class SessionHistoryEntry implements OptionEntry {
        private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT);

        @Override
        public int height() {
            List<SessionHistoryStorage.SessionRecord> recent = SessionHistoryStorage.getInstance().getRecent(5);
            return recent.isEmpty() ? 32 : 24 + recent.size() * 14;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            List<SessionHistoryStorage.SessionRecord> recent = SessionHistoryStorage.getInstance().getRecent(5);
            graphics.fill(x, y, x + width, y + height, BG_CARD);
            drawOutline(graphics, x, y, x + width, y + height, BORDER_SUBTLE);

            graphics.text(font, "Recent Sessions (min. 25 blocks)", x + 8, y + 6, ACCENT_CYAN, false);
            if (recent.isEmpty()) {
                graphics.text(font, "No archived sessions yet.", x + 8, y + 18, TEXT_MUTED, false);
                return;
            }
            int rowY = y + 19;
            for (SessionHistoryStorage.SessionRecord r : recent) {
                String date = TIME_FMT.format(new Date(r.timestampMs));
                String area = (r.area == null || r.area.isEmpty()) ? "" : " [" + r.area + "]";
                String line = String.format(
                        Locale.ROOT,
                        "%s - %s blk | ~%s | %sc%s",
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
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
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
            return 234;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
            MiningTrackerManager.Snapshot snap = manager.getSnapshot();
            SkyblockMiningStats.Snapshot sb = skyblockStats.getSnapshot();
            int thirdW = (width - 12) / 3;
            int halfW = (width - 6) / 2;

            drawStatCard(graphics, font, x, y, thirdW, 33, "Session",
                    MiningHudOverlay.formatCount(snap.sessionBlocksMined(), config.isCompactNumbers()), TEXT_PRIMARY);
            drawStatCard(graphics, font, x + thirdW + 6, y, thirdW, 33, "Rate (BPH)",
                    snap.warmupComplete() ? "~" + MiningHudOverlay.formatBph(snap.bph()) : "Calculating...", 0xFF4ADE80);
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y, width - (thirdW + 6) * 2, 33, "Total",
                    MiningHudOverlay.formatCount(snap.totalBlocksMined(), config.isCompactNumbers()), 0xFFFBBF24);

            drawStatCard(graphics, font, x, y + 39, thirdW, 33, "Mining Speed",
                    sb.miningSpeed() >= 0 ? "⸕" + MiningHudOverlay.formatStat(sb.miningSpeed(), false) : "—", 0xFFFACC15);
            drawStatCard(graphics, font, x + thirdW + 6, y + 39, thirdW, 33, "Mining Fortune",
                    sb.miningFortune() >= 0 ? "☘" + MiningHudOverlay.formatStat(sb.miningFortune(), false) : "—", 0xFFFB923C);
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 39, width - (thirdW + 6) * 2, 33, "Pristine",
                    sb.pristine() >= 0 ? "✧" + MiningHudOverlay.formatStat(sb.pristine(), true) : "—", 0xFFD946EF);

            String sackVal = snap.sackGemstonesRough() >= 0
                    ? MiningHudOverlay.formatCount(snap.sackGemstonesRough(), true)
                            + (snap.sessionSackGemstonesGained() > 0 ? " (+" + MiningHudOverlay.formatCount(snap.sessionSackGemstonesGained(), true) + ")" : "")
                    : "Open /sacks";
            drawStatCard(graphics, font, x, y + 78, thirdW, 33, "Sack Gems", sackVal, 0xFFF472B6);
            drawStatCard(graphics, font, x + thirdW + 6, y + 78, thirdW, 33, "Pristine Procs",
                    sb.sessionPristineProcs() + " (✧" + MiningHudOverlay.formatCount(sb.sessionPristineFlawedCount(), true) + ")", 0xFFE879F9);

            double coins = SkyblockMiningStats.computeSessionCoins(snap, sb, config);
            String coinsStr = MiningHudOverlay.formatCount(Math.round(coins), true) + "c";
            if (snap.warmupComplete() && snap.activeMiningTimeMs() > 0L && coins > 0) {
                double cph = (coins / (double) snap.activeMiningTimeMs()) * 3_600_000.0;
                coinsStr = "~" + MiningHudOverlay.formatCount(Math.round(cph), true) + "/h";
            }
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 78, width - (thirdW + 6) * 2, 33, "Est. Profit (BZ)", coinsStr, 0xFFFDE047);

            String abilityVal = !sb.abilityStatus().isEmpty()
                    ? sb.abilityStatus()
                    : String.format(Locale.ROOT, "CD %.1fs", sb.effectiveCooldownSec());
            String abilityTitle = !sb.abilityName().isEmpty() ? sb.abilityName() : "Ability CD";
            drawStatCard(graphics, font, x, y + 117, thirdW, 33, abilityTitle, abilityVal, 0xFFA78BFA);

            String fuelText = sb.fuelCurrent() >= 0 && sb.fuelMax() > 0
                    ? MiningHudOverlay.formatCount(sb.fuelCurrent(), true) + "/" + MiningHudOverlay.formatCount(sb.fuelMax(), true)
                    : (sb.miningSpread() >= 0 ? "▚" + MiningHudOverlay.formatStat(sb.miningSpread(), false) : "—");
            drawStatCard(graphics, font, x + thirdW + 6, y + 117, thirdW, 33,
                    sb.fuelCurrent() >= 0 ? "Drill Fuel" : "Mining Spread", fuelText, 0xFF86EFAC);

            long activeSec = snap.activeMiningTimeMs() / 1_000L;
            String thirdCardLabel = sb.areaName().toLowerCase(Locale.ROOT).contains("glacite")
                    ? "Mineshaft"
                    : (sb.sessionPowderChests() > 0 ? "Powder Chests" : "Active Time");
            String thirdCardVal = sb.areaName().toLowerCase(Locale.ROOT).contains("glacite")
                    ? sb.blocksSinceMineshaft() + " blk (" + sb.sessionMineshaftsFound() + ")"
                    : (sb.sessionPowderChests() > 0 ? sb.sessionPowderChests() + " chests"
                    : String.format(Locale.ROOT, "%dm %02ds", activeSec / 60L, activeSec % 60L));
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 117, width - (thirdW + 6) * 2, 33, thirdCardLabel, thirdCardVal, ACCENT_CYAN);

            drawStatCard(graphics, font, x, y + 156, thirdW, 33, "Mithril Powder",
                    sb.mithrilPowder() >= 0 ? MiningHudOverlay.formatCount(sb.mithrilPowder(), true) : "—", 0xFF2DD4BF);
            drawStatCard(graphics, font, x + thirdW + 6, y + 156, thirdW, 33, "Gemstone Powder",
                    sb.gemstonePowder() >= 0 ? MiningHudOverlay.formatCount(sb.gemstonePowder(), true) : "—", 0xFFF472B6);
            drawStatCard(graphics, font, x + (thirdW + 6) * 2, y + 156, width - (thirdW + 6) * 2, 33, "Glacite Powder",
                    sb.glacitePowder() >= 0 ? MiningHudOverlay.formatCount(sb.glacitePowder(), true) : "—", 0xFF60A5FA);

            String commSummary = sb.activeCommissions().isEmpty()
                    ? "No data (/widgets)"
                    : String.join(" | ", sb.activeCommissions());
            drawStatCard(graphics, font, x, y + 195, halfW, 33, "Commissions", commSummary, 0xFF93C5FD);

            String envSummary = !sb.lobbyEvent().isEmpty()
                    ? sb.lobbyEvent()
                    : (!Double.isNaN(sb.cold()) ? "Cold: " + (Math.round(Math.abs(sb.cold())) == 0 ? "0" : "-" + Math.round(Math.abs(sb.cold()))) + "❄"
                    : (sb.lobbyDay() >= 0 && sb.areaName().toLowerCase(Locale.ROOT).contains("hollows")
                    ? "CH Day " + sb.lobbyDay()
                    : (!Double.isNaN(sb.heat()) && sb.heat() > 0 ? "Heat: " + MiningHudOverlay.formatStat(sb.heat(), false) + "♨"
                    : "Area: " + (sb.areaName().isEmpty() ? "—" : sb.areaName()))));
            drawStatCard(graphics, font, x + halfW + 6, y + 195, width - halfW - 6, 33, "Lobby / Thermal", envSummary, 0xFFFDE047);
        }

        private void drawStatCard(GuiGraphicsExtractor graphics, Font font, int x, int y, int w, int h, String label, String value, int valueColor) {
            graphics.fill(x, y, x + w, y + h, BG_CARD);
            drawOutline(graphics, x, y, x + w, y + h, BORDER_SUBTLE);
            graphics.text(font, shorten(font, label, w - 10), x + 8, y + 5, TEXT_MUTED, false);
            graphics.text(font, shorten(font, value, w - 10), x + 8, y + 18, valueColor, true);
        }

        @Override
        public boolean mouseClicked(int x, int y, int width, int height, double mx, double my) {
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
