package com.example.miningtracker.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Persistent client configuration stored at {@code config/miningtracker/config.json}.
 */
public final class MiningTrackerConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("miningtracker");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("miningtracker")
            .resolve("config.json");

    public static final int MIN_IDLE_THRESHOLD_MS = 2_000;
    public static final int MAX_IDLE_THRESHOLD_MS = 30_000;
    public static final float MIN_HUD_SCALE = 0.5f;
    public static final float MAX_HUD_SCALE = 2.0f;

    private static MiningTrackerConfig instance;

    // General & HUD appearance
    private boolean hudEnabled = true;
    private int hudX = 10;
    private int hudY = 10;
    private float hudScale = 1.0f;
    private boolean textShadow = true;
    private boolean drawBackground = true;
    private boolean compactNumbers = false;
    private boolean compactHudStyle = false;
    private boolean showStatsOnlyWithTool = false;

    // Mining & AFK tracking
    private int idleThresholdMs = 5_000;
    private boolean requireMiningTool = false;
    private boolean hypixelMode = true;
    private boolean countMiningSpread = true;

    // Ability cooldown modifiers & alerts
    private int drillAbilityCooldownPct = 10;
    private boolean skyMallCooldownEnabled = true;
    private boolean balPetCooldownEnabled = false;
    private int extraCooldownReductionPct = 0;
    private boolean additiveCooldownStacking = false;
    private boolean autoCalibrateCooldown = true;
    private int pickobulusBaseCooldownSec = 50;
    private boolean abilityReadySound = true;
    private int lowFuelThresholdPct = 15;
    private int highColdThreshold = 75;
    private boolean event2xPowderAlert = true;
    private boolean rareSpawnAlerts = true;

    // Profits, Bazaar, Pristine & Chests
    private boolean trackPristineAndCoins = true;
    private boolean useBazaarPrices = true;
    private boolean bazaarUseSellOffer = false;
    private int flawedGemstonePrice = 240;
    private boolean trackPowderChests = true;
    private boolean hideChestChatSpam = false;

    // 3D Mining Routes
    private boolean routeEnabled = true;
    private boolean routeAutoAdvance = true;
    private float routeAdvanceRadius = 3.5f;
    private boolean routePlayerLine = true;

    // HUD line visibility toggles
    private boolean showSession = true;
    private boolean showBph = true;
    private boolean showTotal = true;
    private boolean showMiningSpeed = true;
    private boolean showMiningFortune = true;
    private boolean showPristine = true;
    private boolean showSubFortunes = true;
    private boolean showSpread = true;
    private boolean showDrillInfo = true;
    private boolean showPowders = true;
    private boolean showSackGemstones = true;
    private boolean showPristineCoins = true;
    private boolean showAbility = true;
    private boolean showCommissions = true;
    private boolean showLobbyEvents = true;
    private boolean showLobbyDay = true;
    private boolean showPowderChests = false;
    private boolean showHeatCold = true;
    private boolean showColdFreezeTimer = true;
    private boolean showWindDirection = true;
    private boolean showMineshaftCounter = true;
    private boolean showRouteStatus = true;

    // Crystal Hollows Mini-Map & 8-Chunk Structure Finder
    private boolean showCrystalHollowsMap = true;
    private int mapX = 220;
    private int mapY = 10;
    private float mapScale = 1.0f;
    private int mapSizePx = 112;
    private int mapBgOpacityPct = 82;
    private boolean mapShowQuadrants = true;
    private boolean mapShowStructureFinder = true;
    private int mapScanRadiusChunks = 8;
    private boolean mapShowStructureNames = true;
    private boolean mapShowRouteWaypoints = true;
    private boolean mapShowCoords = true;
    private boolean mapRenderStructures3d = true;
    private boolean mapShowChecklist = true;
    private boolean highlightPowderChests = true;
    private boolean mineshaftCorpseFinder = true;
    private boolean mineshaftAutoExitWaypoint = true;
    private boolean puzzlerSolver = true;
    private boolean fetchurSolver = true;
    private boolean fossilExcavatorSolver = true;
    private boolean includeMiningSackProfit = true;

    private MiningTrackerConfig() {
    }

    public static synchronized MiningTrackerConfig getInstance() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static synchronized MiningTrackerConfig load() {
        MiningTrackerConfig config = new MiningTrackerConfig();
        if (Files.exists(CONFIG_PATH)) {
            try {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                MiningTrackerConfig parsed = GSON.fromJson(json, MiningTrackerConfig.class);
                if (parsed != null) {
                    config = parsed;
                }
            } catch (IOException | JsonParseException e) {
                LOGGER.warn("Nie udalo sie wczytac konfiguracji {}, uzywam domyslnych ustawien.", CONFIG_PATH, e);
            }
        }
        config.validate();
        config.save();
        instance = config;
        return config;
    }

    public synchronized void save() {
        validate();
        try {
            Path parent = CONFIG_PATH.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempPath = CONFIG_PATH.resolveSibling("config.json.tmp");
            Files.writeString(tempPath, GSON.toJson(this), StandardCharsets.UTF_8);
            try {
                Files.move(tempPath, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempPath, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Nie udalo sie zapisac konfiguracji {}", CONFIG_PATH, e);
        }
    }

    private void validate() {
        hudX = Math.max(0, Math.min(3840, hudX));
        hudY = Math.max(0, Math.min(2160, hudY));
        if (Float.isNaN(hudScale) || Float.isInfinite(hudScale)) {
            hudScale = 1.0f;
        } else {
            hudScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, hudScale));
        }
        if (Float.isNaN(routeAdvanceRadius) || Float.isInfinite(routeAdvanceRadius)) {
            routeAdvanceRadius = 3.5f;
        } else {
            routeAdvanceRadius = Math.max(1.5f, Math.min(8.0f, routeAdvanceRadius));
        }
        idleThresholdMs = Math.max(MIN_IDLE_THRESHOLD_MS, Math.min(MAX_IDLE_THRESHOLD_MS, idleThresholdMs));
        drillAbilityCooldownPct = Math.max(0, Math.min(35, drillAbilityCooldownPct));
        extraCooldownReductionPct = Math.max(-25, Math.min(35, extraCooldownReductionPct));
        pickobulusBaseCooldownSec = Math.max(40, Math.min(60, pickobulusBaseCooldownSec));
        lowFuelThresholdPct = Math.max(0, Math.min(50, lowFuelThresholdPct));
        highColdThreshold = Math.max(0, Math.min(95, highColdThreshold));
        flawedGemstonePrice = Math.max(100, Math.min(5_000, flawedGemstonePrice));
        mapX = Math.max(0, Math.min(3840, mapX));
        mapY = Math.max(0, Math.min(2160, mapY));
        if (Float.isNaN(mapScale) || Float.isInfinite(mapScale) || mapScale <= 0.0f) {
            mapScale = 1.0f;
        } else {
            mapScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, mapScale));
        }
        mapSizePx = mapSizePx <= 0 ? 112 : Math.max(64, Math.min(180, mapSizePx));
        mapBgOpacityPct = Math.max(0, Math.min(100, mapBgOpacityPct));
        mapScanRadiusChunks = mapScanRadiusChunks <= 0 ? 8 : Math.max(2, Math.min(8, mapScanRadiusChunks));
    }

    public synchronized boolean isHudEnabled() { return hudEnabled; }
    public synchronized void setHudEnabled(boolean hudEnabled) { this.hudEnabled = hudEnabled; }

    public synchronized int getHudX() { return hudX; }
    public synchronized void setHudX(int hudX) { this.hudX = Math.max(0, Math.min(3840, hudX)); }

    public synchronized int getHudY() { return hudY; }
    public synchronized void setHudY(int hudY) { this.hudY = Math.max(0, Math.min(2160, hudY)); }

    public synchronized float getHudScale() { return hudScale; }
    public synchronized void setHudScale(float hudScale) { this.hudScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, hudScale)); }

    public synchronized boolean isTextShadow() { return textShadow; }
    public synchronized void setTextShadow(boolean textShadow) { this.textShadow = textShadow; }

    public synchronized boolean isDrawBackground() { return drawBackground; }
    public synchronized void setDrawBackground(boolean drawBackground) { this.drawBackground = drawBackground; }

    public synchronized boolean isCompactNumbers() { return compactNumbers; }
    public synchronized void setCompactNumbers(boolean compactNumbers) { this.compactNumbers = compactNumbers; }

    public synchronized boolean isCompactHudStyle() { return compactHudStyle; }
    public synchronized void setCompactHudStyle(boolean compactHudStyle) { this.compactHudStyle = compactHudStyle; }

    public synchronized boolean isShowStatsOnlyWithTool() { return showStatsOnlyWithTool; }
    public synchronized void setShowStatsOnlyWithTool(boolean showStatsOnlyWithTool) { this.showStatsOnlyWithTool = showStatsOnlyWithTool; }

    public synchronized int getIdleThresholdMs() { return idleThresholdMs; }
    public synchronized void setIdleThresholdMs(int idleThresholdMs) { this.idleThresholdMs = Math.max(MIN_IDLE_THRESHOLD_MS, Math.min(MAX_IDLE_THRESHOLD_MS, idleThresholdMs)); }

    public synchronized boolean isRequireMiningTool() { return requireMiningTool; }
    public synchronized void setRequireMiningTool(boolean requireMiningTool) { this.requireMiningTool = requireMiningTool; }

    public synchronized boolean isHypixelMode() { return hypixelMode; }
    public synchronized void setHypixelMode(boolean hypixelMode) { this.hypixelMode = hypixelMode; }

    public synchronized boolean isCountMiningSpread() { return countMiningSpread; }
    public synchronized void setCountMiningSpread(boolean countMiningSpread) { this.countMiningSpread = countMiningSpread; }

    public synchronized int getDrillAbilityCooldownPct() { return drillAbilityCooldownPct; }
    public synchronized void setDrillAbilityCooldownPct(int pct) { this.drillAbilityCooldownPct = Math.max(0, Math.min(35, pct)); }

    public synchronized boolean isSkyMallCooldownEnabled() { return skyMallCooldownEnabled; }
    public synchronized void setSkyMallCooldownEnabled(boolean enabled) { this.skyMallCooldownEnabled = enabled; }

    public synchronized boolean isBalPetCooldownEnabled() { return balPetCooldownEnabled; }
    public synchronized void setBalPetCooldownEnabled(boolean enabled) { this.balPetCooldownEnabled = enabled; }

    public synchronized int getExtraCooldownReductionPct() { return extraCooldownReductionPct; }
    public synchronized void setExtraCooldownReductionPct(int pct) { this.extraCooldownReductionPct = Math.max(-25, Math.min(35, pct)); }

    public synchronized boolean isAdditiveCooldownStacking() { return additiveCooldownStacking; }
    public synchronized void setAdditiveCooldownStacking(boolean additive) { this.additiveCooldownStacking = additive; }

    public synchronized boolean isAutoCalibrateCooldown() { return autoCalibrateCooldown; }
    public synchronized void setAutoCalibrateCooldown(boolean autoCalibrateCooldown) { this.autoCalibrateCooldown = autoCalibrateCooldown; }

    public synchronized int getPickobulusBaseCooldownSec() { return pickobulusBaseCooldownSec; }
    public synchronized void setPickobulusBaseCooldownSec(int sec) { this.pickobulusBaseCooldownSec = Math.max(40, Math.min(60, sec)); }

    public synchronized boolean isAbilityReadySound() { return abilityReadySound; }
    public synchronized void setAbilityReadySound(boolean abilityReadySound) { this.abilityReadySound = abilityReadySound; }

    public synchronized int getLowFuelThresholdPct() { return lowFuelThresholdPct; }
    public synchronized void setLowFuelThresholdPct(int pct) { this.lowFuelThresholdPct = Math.max(0, Math.min(50, pct)); }

    public synchronized int getHighColdThreshold() { return highColdThreshold; }
    public synchronized void setHighColdThreshold(int threshold) { this.highColdThreshold = Math.max(0, Math.min(95, threshold)); }

    public synchronized boolean isEvent2xPowderAlert() { return event2xPowderAlert; }
    public synchronized void setEvent2xPowderAlert(boolean enabled) { this.event2xPowderAlert = enabled; }

    public synchronized boolean isRareSpawnAlerts() { return rareSpawnAlerts; }
    public synchronized void setRareSpawnAlerts(boolean rareSpawnAlerts) { this.rareSpawnAlerts = rareSpawnAlerts; }

    public synchronized boolean isTrackPristineAndCoins() { return trackPristineAndCoins; }
    public synchronized void setTrackPristineAndCoins(boolean enabled) { this.trackPristineAndCoins = enabled; }

    public synchronized boolean isUseBazaarPrices() { return useBazaarPrices; }
    public synchronized void setUseBazaarPrices(boolean useBazaarPrices) { this.useBazaarPrices = useBazaarPrices; }

    public synchronized boolean isBazaarUseSellOffer() { return bazaarUseSellOffer; }
    public synchronized void setBazaarUseSellOffer(boolean bazaarUseSellOffer) { this.bazaarUseSellOffer = bazaarUseSellOffer; }

    public synchronized int getFlawedGemstonePrice() { return flawedGemstonePrice; }
    public synchronized void setFlawedGemstonePrice(int price) { this.flawedGemstonePrice = Math.max(100, Math.min(5_000, price)); }

    public synchronized boolean isTrackPowderChests() { return trackPowderChests; }
    public synchronized void setTrackPowderChests(boolean enabled) { this.trackPowderChests = enabled; }

    public synchronized boolean isHideChestChatSpam() { return hideChestChatSpam; }
    public synchronized void setHideChestChatSpam(boolean hideChestChatSpam) { this.hideChestChatSpam = hideChestChatSpam; }

    public synchronized boolean isRouteEnabled() { return routeEnabled; }
    public synchronized void setRouteEnabled(boolean routeEnabled) { this.routeEnabled = routeEnabled; }

    public synchronized boolean isRouteAutoAdvance() { return routeAutoAdvance; }
    public synchronized void setRouteAutoAdvance(boolean routeAutoAdvance) { this.routeAutoAdvance = routeAutoAdvance; }

    public synchronized float getRouteAdvanceRadius() { return routeAdvanceRadius; }
    public synchronized void setRouteAdvanceRadius(float radius) { this.routeAdvanceRadius = Math.max(1.5f, Math.min(8.0f, radius)); }

    public synchronized boolean isRoutePlayerLine() { return routePlayerLine; }
    public synchronized void setRoutePlayerLine(boolean routePlayerLine) { this.routePlayerLine = routePlayerLine; }

    public synchronized boolean isShowSession() { return showSession; }
    public synchronized void setShowSession(boolean showSession) { this.showSession = showSession; }

    public synchronized boolean isShowBph() { return showBph; }
    public synchronized void setShowBph(boolean showBph) { this.showBph = showBph; }

    public synchronized boolean isShowTotal() { return showTotal; }
    public synchronized void setShowTotal(boolean showTotal) { this.showTotal = showTotal; }

    public synchronized boolean isShowMiningSpeed() { return showMiningSpeed; }
    public synchronized void setShowMiningSpeed(boolean showMiningSpeed) { this.showMiningSpeed = showMiningSpeed; }

    public synchronized boolean isShowMiningFortune() { return showMiningFortune; }
    public synchronized void setShowMiningFortune(boolean showMiningFortune) { this.showMiningFortune = showMiningFortune; }

    public synchronized boolean isShowPristine() { return showPristine; }
    public synchronized void setShowPristine(boolean showPristine) { this.showPristine = showPristine; }

    public synchronized boolean isShowSubFortunes() { return showSubFortunes; }
    public synchronized void setShowSubFortunes(boolean showSubFortunes) { this.showSubFortunes = showSubFortunes; }

    public synchronized boolean isShowSpread() { return showSpread; }
    public synchronized void setShowSpread(boolean showSpread) { this.showSpread = showSpread; }

    public synchronized boolean isShowDrillInfo() { return showDrillInfo; }
    public synchronized void setShowDrillInfo(boolean showDrillInfo) { this.showDrillInfo = showDrillInfo; }

    public synchronized boolean isShowPowders() { return showPowders; }
    public synchronized void setShowPowders(boolean showPowders) { this.showPowders = showPowders; }

    public synchronized boolean isShowSackGemstones() { return showSackGemstones; }
    public synchronized void setShowSackGemstones(boolean showSackGemstones) { this.showSackGemstones = showSackGemstones; }

    public synchronized boolean isShowPristineCoins() { return showPristineCoins; }
    public synchronized void setShowPristineCoins(boolean showPristineCoins) { this.showPristineCoins = showPristineCoins; }

    public synchronized boolean isShowAbility() { return showAbility; }
    public synchronized void setShowAbility(boolean showAbility) { this.showAbility = showAbility; }

    public synchronized boolean isShowCommissions() { return showCommissions; }
    public synchronized void setShowCommissions(boolean showCommissions) { this.showCommissions = showCommissions; }

    public synchronized boolean isShowLobbyEvents() { return showLobbyEvents; }
    public synchronized void setShowLobbyEvents(boolean showLobbyEvents) { this.showLobbyEvents = showLobbyEvents; }

    public synchronized boolean isShowLobbyDay() { return showLobbyDay; }
    public synchronized void setShowLobbyDay(boolean showLobbyDay) { this.showLobbyDay = showLobbyDay; }

    public synchronized boolean isShowPowderChests() { return showPowderChests; }
    public synchronized void setShowPowderChests(boolean showPowderChests) { this.showPowderChests = showPowderChests; }

    public synchronized boolean isShowHeatCold() { return showHeatCold; }
    public synchronized void setShowHeatCold(boolean showHeatCold) { this.showHeatCold = showHeatCold; }

    public synchronized boolean isShowColdFreezeTimer() { return showColdFreezeTimer; }
    public synchronized void setShowColdFreezeTimer(boolean showColdFreezeTimer) { this.showColdFreezeTimer = showColdFreezeTimer; }

    public synchronized boolean isShowWindDirection() { return showWindDirection; }
    public synchronized void setShowWindDirection(boolean showWindDirection) { this.showWindDirection = showWindDirection; }

    public synchronized boolean isShowMineshaftCounter() { return showMineshaftCounter; }
    public synchronized void setShowMineshaftCounter(boolean showMineshaftCounter) { this.showMineshaftCounter = showMineshaftCounter; }

    public synchronized boolean isShowRouteStatus() { return showRouteStatus; }
    public synchronized void setShowRouteStatus(boolean showRouteStatus) { this.showRouteStatus = showRouteStatus; }

    public synchronized boolean isShowCrystalHollowsMap() { return showCrystalHollowsMap; }
    public synchronized void setShowCrystalHollowsMap(boolean showCrystalHollowsMap) { this.showCrystalHollowsMap = showCrystalHollowsMap; }

    public synchronized int getMapX() { return mapX; }
    public synchronized void setMapX(int mapX) { this.mapX = Math.max(0, Math.min(3840, mapX)); }

    public synchronized int getMapY() { return mapY; }
    public synchronized void setMapY(int mapY) { this.mapY = Math.max(0, Math.min(2160, mapY)); }

    public synchronized float getMapScale() { return mapScale; }
    public synchronized void setMapScale(float mapScale) { this.mapScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, mapScale)); }

    public synchronized int getMapSizePx() { return mapSizePx; }
    public synchronized void setMapSizePx(int mapSizePx) { this.mapSizePx = Math.max(64, Math.min(180, mapSizePx)); }

    public synchronized int getMapBgOpacityPct() { return mapBgOpacityPct; }
    public synchronized void setMapBgOpacityPct(int mapBgOpacityPct) { this.mapBgOpacityPct = Math.max(0, Math.min(100, mapBgOpacityPct)); }

    public synchronized boolean isMapShowQuadrants() { return mapShowQuadrants; }
    public synchronized void setMapShowQuadrants(boolean mapShowQuadrants) { this.mapShowQuadrants = mapShowQuadrants; }

    public synchronized boolean isMapShowStructureFinder() { return mapShowStructureFinder; }
    public synchronized void setMapShowStructureFinder(boolean mapShowStructureFinder) { this.mapShowStructureFinder = mapShowStructureFinder; }

    public synchronized int getMapScanRadiusChunks() { return mapScanRadiusChunks; }
    public synchronized void setMapScanRadiusChunks(int mapScanRadiusChunks) { this.mapScanRadiusChunks = Math.max(2, Math.min(8, mapScanRadiusChunks)); }

    public synchronized boolean isMapShowStructureNames() { return mapShowStructureNames; }
    public synchronized void setMapShowStructureNames(boolean mapShowStructureNames) { this.mapShowStructureNames = mapShowStructureNames; }

    public synchronized boolean isMapShowRouteWaypoints() { return mapShowRouteWaypoints; }
    public synchronized void setMapShowRouteWaypoints(boolean mapShowRouteWaypoints) { this.mapShowRouteWaypoints = mapShowRouteWaypoints; }

    public synchronized boolean isMapShowCoords() { return mapShowCoords; }
    public synchronized void setMapShowCoords(boolean mapShowCoords) { this.mapShowCoords = mapShowCoords; }

    public synchronized boolean isMapRenderStructures3d() { return mapRenderStructures3d; }
    public synchronized void setMapRenderStructures3d(boolean mapRenderStructures3d) { this.mapRenderStructures3d = mapRenderStructures3d; }

    public synchronized boolean isMapShowChecklist() { return mapShowChecklist; }
    public synchronized void setMapShowChecklist(boolean mapShowChecklist) { this.mapShowChecklist = mapShowChecklist; }

    public synchronized boolean isHighlightPowderChests() { return highlightPowderChests; }
    public synchronized void setHighlightPowderChests(boolean highlightPowderChests) { this.highlightPowderChests = highlightPowderChests; }

    public synchronized boolean isMineshaftCorpseFinder() { return mineshaftCorpseFinder; }
    public synchronized void setMineshaftCorpseFinder(boolean mineshaftCorpseFinder) { this.mineshaftCorpseFinder = mineshaftCorpseFinder; }

    public synchronized boolean isMineshaftAutoExitWaypoint() { return mineshaftAutoExitWaypoint; }
    public synchronized void setMineshaftAutoExitWaypoint(boolean mineshaftAutoExitWaypoint) { this.mineshaftAutoExitWaypoint = mineshaftAutoExitWaypoint; }

    public synchronized boolean isPuzzlerSolver() { return puzzlerSolver; }
    public synchronized void setPuzzlerSolver(boolean puzzlerSolver) { this.puzzlerSolver = puzzlerSolver; }

    public synchronized boolean isFetchurSolver() { return fetchurSolver; }
    public synchronized void setFetchurSolver(boolean fetchurSolver) { this.fetchurSolver = fetchurSolver; }

    public synchronized boolean isFossilExcavatorSolver() { return fossilExcavatorSolver; }
    public synchronized void setFossilExcavatorSolver(boolean fossilExcavatorSolver) { this.fossilExcavatorSolver = fossilExcavatorSolver; }

    public synchronized boolean isIncludeMiningSackProfit() { return includeMiningSackProfit; }
    public synchronized void setIncludeMiningSackProfit(boolean includeMiningSackProfit) { this.includeMiningSackProfit = includeMiningSackProfit; }
}
