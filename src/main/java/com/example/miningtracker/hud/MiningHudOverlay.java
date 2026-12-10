package com.example.miningtracker.hud;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.skyblock.MiningRouteManager;
import com.example.miningtracker.tracking.MiningTrackerManager;
import com.example.miningtracker.tracking.SkyblockMiningStats;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders the configurable mining statistics HUD overlay with zero per-frame text allocations.
 */
public final class MiningHudOverlay implements HudElement {
    private static final int PADDING_X = 6;
    private static final int PADDING_Y = 5;
    private static final int LINE_SPACING = 2;
    private static final int BACKGROUND_COLOR = 0x900D1017;
    private static final int ACCENT_COLOR = 0xFF38BDF8;
    private static final int COLOR_SESSION = 0xFFF8FAFC;
    private static final int COLOR_TEMPO = 0xFF4ADE80;
    private static final int COLOR_TOTAL = 0xFFFBBF24;
    private static final int COLOR_SPEED = 0xFFFACC15;
    private static final int COLOR_FORTUNE = 0xFFFB923C;
    private static final int COLOR_PRISTINE = 0xFFD946EF;
    private static final int COLOR_SPREAD = 0xFF38BDF8;
    private static final int COLOR_POWDER = 0xFF2DD4BF;
    private static final int COLOR_FUEL_OK = 0xFF86EFAC;
    private static final int COLOR_ALERT_RED = 0xFFF87171;
    private static final int COLOR_ABILITY = 0xFFA78BFA;
    private static final int COLOR_THERMAL = 0xFF60A5FA;
    private static final int COLOR_GOLD = 0xFFFDE047;
    private static final long REFRESH_INTERVAL_MS = 1_000L;

    private static volatile boolean cacheInvalidated = true;

    private final MiningTrackerConfig config;
    private final MiningTrackerManager manager;
    private final SkyblockMiningStats skyblockStats;

    private final List<HudLine> cachedLines = new ArrayList<>();
    private int cachedMaxWidth = 80;
    private long lastManagerRevision = -1L;
    private long lastSkyblockRevision = -1L;
    private boolean lastHoldingTool = false;
    private long lastRebuildTimestampMs = 0L;

    public MiningHudOverlay(MiningTrackerConfig config, MiningTrackerManager manager, SkyblockMiningStats skyblockStats) {
        this.config = config;
        this.manager = manager;
        this.skyblockStats = skyblockStats;
    }

    public static void invalidateCache() {
        cacheInvalidated = true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (!config.isHudEnabled()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return;
        }

        if (client.gui.screen() instanceof HudEditorScreen) {
            return;
        }

        boolean holdingTool = MiningTrackerManager.isMiningTool(client.player.getMainHandItem());
        renderAt(graphics, client.font, config.getHudX(), config.getHudY(), config.getHudScale(), holdingTool);

        if (config.isShowCrystalHollowsMap() && skyblockStats.isCurrentlyInCrystalHollows()) {
            renderCrystalHollowsMap(graphics, client.font, config.getMapX(), config.getMapY(), config.getMapScale(), false);
        }
    }

    public void renderEditorPreview(GuiGraphicsExtractor graphics, Font font, int x, int y, float scale) {
        renderAt(graphics, font, x, y, scale, true);
    }

    public void renderMapEditorPreview(GuiGraphicsExtractor graphics, Font font, int x, int y, float scale) {
        renderCrystalHollowsMap(graphics, font, x, y, scale, true);
    }

    public int getUnscaledMapWidth() {
        return config.getMapSizePx();
    }

    public int getUnscaledMapHeight() {
        int footerH = config.isMapShowCoords() ? 13 : 0;
        int checkH = config.isMapShowChecklist() ? 18 : 0;
        return config.getMapSizePx() + footerH + checkH;
    }

    public int getUnscaledBoxWidth(Font font) {
        refreshCacheIfNeeded(font, true);
        return Math.max(80, cachedMaxWidth) + (PADDING_X * 2) + 2;
    }

    public int getUnscaledBoxHeight(Font font) {
        refreshCacheIfNeeded(font, true);
        int lines = Math.max(1, cachedLines.size());
        return (font.lineHeight * lines) + (LINE_SPACING * Math.max(0, lines - 1)) + (PADDING_Y * 2);
    }

    private void renderAt(GuiGraphicsExtractor graphics, Font font, int x, int y, float scale, boolean holdingTool) {
        refreshCacheIfNeeded(font, holdingTool);
        if (cachedLines.isEmpty()) {
            return;
        }

        int lineHeight = font.lineHeight;
        int lineCount = cachedLines.size();
        int boxWidth = cachedMaxWidth + (PADDING_X * 2) + 2;
        int boxHeight = (lineHeight * lineCount) + (LINE_SPACING * Math.max(0, lineCount - 1)) + (PADDING_Y * 2);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.scale(scale, scale);

        if (config.isDrawBackground()) {
            graphics.fill(0, 0, boxWidth, boxHeight, BACKGROUND_COLOR);
            graphics.fill(0, 0, 2, boxHeight, ACCENT_COLOR);
        }

        boolean shadow = config.isTextShadow();
        int textX = PADDING_X + 2;
        int textY = PADDING_Y;
        for (int i = 0; i < lineCount; i++) {
            HudLine line = cachedLines.get(i);
            graphics.text(font, line.text(), textX, textY, line.color(), shadow);
            textY += lineHeight + LINE_SPACING;
        }

        pose.popMatrix();
    }

    private void renderCrystalHollowsMap(
            GuiGraphicsExtractor graphics,
            Font font,
            int x,
            int y,
            float scale,
            boolean editorPreview
    ) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null && !editorPreview) {
            return;
        }

        int mapSize = config.getMapSizePx();
        int footerH = config.isMapShowCoords() ? 13 : 0;
        int checkH = config.isMapShowChecklist() ? 18 : 0;
        int totalH = mapSize + footerH + checkH;
        int bgAlpha = Math.round((config.getMapBgOpacityPct() / 100.0f) * 235.0f);
        int bgColor = (bgAlpha << 24) | 0x0A0C12;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.scale(scale, scale);

        // Obsidian frame + 1px borders + top cyan/violet accent
        graphics.fill(0, 0, mapSize, totalH, bgColor);
        graphics.fill(0, 0, mapSize, 1, ACCENT_COLOR);
        graphics.fill(0, totalH - 1, mapSize, totalH, 0xFF1E2638);
        graphics.fill(0, 1, 1, totalH - 1, 0xFF1E2638);
        graphics.fill(mapSize - 1, 1, mapSize, totalH - 1, 0xFF1E2638);

        // Quadrants + Center Crosshairs + Nucleus
        int half = mapSize / 2;
        if (config.isMapShowQuadrants()) {
            graphics.fill(1, 1, half, half, 0x2622C55E);               // Jungle (NW)
            graphics.fill(half, 1, mapSize - 1, half, 0x262DD4BF);     // Mithril (NE)
            graphics.fill(1, half, half, mapSize - 1, 0x26F97316);     // Goblin (SW)
            graphics.fill(half, half, mapSize - 1, mapSize - 1, 0x2660A5FA); // Precursor (SE)

            // Crisp 1px quadrant crosshairs
            graphics.fill(half, 1, half + 1, mapSize - 1, 0x33FFFFFF);
            graphics.fill(1, half, mapSize - 1, half + 1, 0x33FFFFFF);

            // Subtle biome corner tags (scaled down crisp)
            pose.pushMatrix();
            pose.scale(0.65f, 0.65f);
            int rightTagX = Math.round((mapSize - 8) / 0.65f);
            int botTagY = Math.round((mapSize - 8) / 0.65f);
            graphics.text(font, "J", 5, 5, 0x884ADE80, false);
            graphics.text(font, "M", rightTagX, 5, 0x882DD4BF, false);
            graphics.text(font, "G", 5, botTagY, 0x88FB923C, false);
            graphics.text(font, "P", rightTagX, botTagY, 0x8893C5FD, false);
            pose.popMatrix();
        }

        // Crystal Nucleus zone (X/Z ~463..563)
        int nucMin = toMapCoord(463.0, mapSize);
        int nucMax = toMapCoord(563.0, mapSize);
        graphics.fill(nucMin, nucMin, nucMax, nucMax, 0x3AA855F7);
        graphics.fill(nucMin, nucMin, nucMax, nucMin + 1, 0x99A855F7);
        graphics.fill(nucMin, nucMax - 1, nucMax, nucMax, 0x99A855F7);
        graphics.fill(nucMin, nucMin, nucMin + 1, nucMax, 0x99A855F7);
        graphics.fill(nucMax - 1, nucMin, nucMax, nucMax, 0x99A855F7);

        // Active Route Waypoints
        MiningRouteManager.RouteSnapshot route = MiningRouteManager.getInstance().getSnapshot();
        if (config.isMapShowRouteWaypoints() && !route.waypoints().isEmpty()) {
            List<MiningRouteManager.RouteWaypoint> wps = route.waypoints();
            for (int i = 0; i < wps.size(); i++) {
                MiningRouteManager.RouteWaypoint wp = wps.get(i);
                int wx = toMapCoord(wp.x(), mapSize);
                int wy = toMapCoord(wp.z(), mapSize);
                boolean isActive = (i == route.activeIndex());
                boolean isNext = (wps.size() > 1 && i == (route.activeIndex() + 1) % wps.size());
                int wpColor = isActive ? 0xFF4ADE80 : (isNext ? 0xFFA855F7 : 0xCC38BDF8);
                int rad = isActive ? 2 : 1;
                graphics.fill(wx - rad, wy - rad, wx + rad + 1, wy + rad + 1, wpColor);
            }
        }

        // Discovered Structures (8-chunk scanner + chat + compass + preview fallback)
        List<MiningRouteManager.StructureMarker> markers = route.structureMarkers();
        if (editorPreview && markers.isEmpty()) {
            drawStructurePin(graphics, font, pose, mapSize, 513, 513, "Nucleus", 0xFFA855F7);
            drawStructurePin(graphics, font, pose, mapSize, 320, 340, "Temple", 0xFF22C55E);
            drawStructurePin(graphics, font, pose, mapSize, 690, 660, "Divan", 0xFFFACC15);
            drawStructurePin(graphics, font, pose, mapSize, 680, 330, "Grotto", 0xFFEC4899);
        } else {
            for (MiningRouteManager.StructureMarker marker : markers) {
                drawStructurePin(graphics, font, pose, mapSize, marker.x(), marker.z(), marker.label(), marker.color());
            }
        }

        // Player dot + look direction pointer
        double pxWorld = player != null ? player.getX() : 513.0;
        double pyWorld = player != null ? player.getY() : 62.0;
        double pzWorld = player != null ? player.getZ() : 513.0;
        float yaw = player != null ? player.getYRot() : 180.0f;

        int px = toMapCoord(pxWorld, mapSize);
        int py = toMapCoord(pzWorld, mapSize);
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        for (int step = 2; step <= 6; step++) {
            int tx = (int) Math.round(px + dx * step);
            int ty = (int) Math.round(py + dz * step);
            graphics.fill(tx, ty, tx + 1, ty + 1, step >= 5 ? 0xFFFACC15 : 0xFF38BDF8);
        }
        graphics.fill(px - 2, py - 2, px + 3, py + 3, 0xFF0A0C12);
        graphics.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFFFFF);

        // Coords / Magma footer bar
        if (config.isMapShowCoords()) {
            graphics.fill(1, mapSize, mapSize - 1, mapSize + footerH, 0xCC07080D);
            graphics.fill(1, mapSize, mapSize - 1, mapSize + 1, 0xFF1E2638);
            boolean magma = pyWorld < 64.0;
            String coordTxt = Math.round(pxWorld) + " " + Math.round(pyWorld) + " " + Math.round(pzWorld)
                    + (magma ? " MAGMA" : "");
            pose.pushMatrix();
            pose.scale(0.75f, 0.75f);
            int txtColor = magma ? 0xFFFB923C : 0xFFCBD5E1;
            graphics.text(font, coordTxt, 5, Math.round((mapSize + 3) / 0.75f), txtColor, false);
            pose.popMatrix();
        }

        // Polar-style compact Structure Checklist strip below radar
        if (config.isMapShowChecklist()) {
            int cy = mapSize + footerH;
            graphics.fill(1, cy, mapSize - 1, totalH - 1, 0xD807080D);
            graphics.fill(1, cy, mapSize - 1, cy + 1, 0xFF1E2638);

            boolean hasDivan = editorPreview || hasMarker(markers, "Mines of Divan");
            boolean hasTemple = editorPreview || hasMarker(markers, "Jungle Temple");
            boolean hasCity = hasMarker(markers, "Precursor City");
            boolean hasKing = hasMarker(markers, "King Yolkar");
            boolean hasQueen = hasMarker(markers, "Goblin Queen");
            boolean hasBal = hasMarker(markers, "Bal");
            int grottos = editorPreview ? 1 : countMarkers(markers, "Fairy Grotto");

            pose.pushMatrix();
            pose.scale(0.65f, 0.65f);
            int c3 = Math.round((mapSize - 4) / 0.65f) / 3;
            int row1Y = Math.round((cy + 3) / 0.65f);
            int row2Y = Math.round((cy + 10) / 0.65f);
            drawCheckTag(graphics, font, 5, row1Y, "Divan", hasDivan, 0xFFFACC15);
            drawCheckTag(graphics, font, 5 + c3, row1Y, "Temple", hasTemple, 0xFF22C55E);
            drawCheckTag(graphics, font, 5 + c3 * 2, row1Y, "City", hasCity, 0xFF60A5FA);

            int c4 = Math.round((mapSize - 4) / 0.65f) / 4;
            drawCheckTag(graphics, font, 5, row2Y, "King", hasKing, 0xFFFEF08A);
            drawCheckTag(graphics, font, 5 + c4, row2Y, "Queen", hasQueen, 0xFFF97316);
            drawCheckTag(graphics, font, 5 + c4 * 2, row2Y, "Bal", hasBal, 0xFFFB7185);
            drawCheckTag(graphics, font, 5 + c4 * 3, row2Y, "Gr:" + grottos, grottos > 0, 0xFFEC4899);
            pose.popMatrix();
        }

        pose.popMatrix();
    }

    private static boolean hasMarker(List<MiningRouteManager.StructureMarker> markers, String label) {
        for (MiningRouteManager.StructureMarker m : markers) {
            if (m.label().equals(label)) return true;
        }
        return false;
    }

    private static int countMarkers(List<MiningRouteManager.StructureMarker> markers, String label) {
        int c = 0;
        for (MiningRouteManager.StructureMarker m : markers) {
            if (m.label().equals(label)) c++;
        }
        return c;
    }

    private static void drawCheckTag(GuiGraphicsExtractor graphics, Font font, int x, int y, String text, boolean active, int activeColor) {
        graphics.text(font, text, x, y, active ? activeColor : 0xFF475569, false);
    }

    private void drawStructurePin(
            GuiGraphicsExtractor graphics,
            Font font,
            Matrix3x2fStack pose,
            int mapSize,
            int worldX,
            int worldZ,
            String label,
            int color
    ) {
        int sx = toMapCoord(worldX, mapSize);
        int sy = toMapCoord(worldZ, mapSize);
        graphics.fill(sx - 2, sy - 2, sx + 3, sy + 3, 0xFF07080D);
        graphics.fill(sx - 1, sy - 1, sx + 2, sy + 2, color);

        if (config.isMapShowStructureNames() && label != null && !label.isEmpty()) {
            String shortName = shortenMapLabel(label);
            pose.pushMatrix();
            pose.scale(0.65f, 0.65f);
            int textW = font.width(shortName);
            int lx = Math.round((sx + 4) / 0.65f);
            int maxLx = Math.round((mapSize - 3) / 0.65f) - textW;
            if (lx > maxLx) {
                lx = Math.max(3, Math.round((sx - 4) / 0.65f) - textW);
            }
            int ly = Math.max(3, Math.min(Math.round((mapSize - 8) / 0.65f), Math.round((sy - 2) / 0.65f)));
            graphics.fill(lx - 1, ly - 1, lx + textW + 1, ly + font.lineHeight, 0x9907080D);
            graphics.text(font, shortName, lx, ly, color, false);
            pose.popMatrix();
        }
    }

    private static String shortenMapLabel(String label) {
        return switch (label) {
            case "Mines of Divan" -> "Divan";
            case "Fairy Grotto" -> "Grotto";
            case "Jungle Temple" -> "Temple";
            case "Precursor City" -> "City";
            case "Goblin Queen" -> "Queen";
            case "King Yolkar" -> "King";
            case "Key Guardian" -> "Key";
            case "Structure (Compass)" -> "Compass";
            default -> label;
        };
    }

    private static int toMapCoord(double worldCoord, int mapSize) {
        double norm = (worldCoord - 202.0) / 621.0;
        return Math.max(3, Math.min(mapSize - 4, (int) Math.round(norm * (mapSize - 6)) + 3));
    }

    private void refreshCacheIfNeeded(Font font, boolean holdingTool) {
        long now = System.currentTimeMillis();
        long currentManagerRev = manager.getRevision();
        long currentSkyblockRev = skyblockStats.getRevision();

        if (!cacheInvalidated
                && currentManagerRev == lastManagerRevision
                && currentSkyblockRev == lastSkyblockRevision
                && holdingTool == lastHoldingTool
                && (now - lastRebuildTimestampMs) < REFRESH_INTERVAL_MS) {
            return;
        }

        cacheInvalidated = false;
        cachedLines.clear();

        MiningTrackerManager.Snapshot mining = manager.getSnapshot();
        SkyblockMiningStats.Snapshot sb = skyblockStats.getSnapshot();
        boolean compact = config.isCompactNumbers();
        boolean compactStyle = config.isCompactHudStyle();

        if (!sb.activeAlertBanner().isEmpty()) {
            addLine("★ " + sb.activeAlertBanner() + " ★", COLOR_GOLD);
        }

        if (config.isShowLobbyEvents() && !sb.lobbyEvent().isEmpty()) {
            int evtColor = sb.doublePowderActive() ? COLOR_GOLD : ACCENT_COLOR;
            addLine("EVENT: " + sb.lobbyEvent().toUpperCase(Locale.ROOT), evtColor);
        }

        if (config.isShowWindDirection() && !sb.windDirection().isEmpty()) {
            if (sb.facingWind()) {
                addLine("Wind (" + sb.windDirection() + "): OK (+600 Speed)", COLOR_TEMPO);
            } else {
                addLine("Wind: Face -> " + sb.windDirection(), COLOR_SPEED);
            }
        }

        if (config.isShowLobbyDay()
                && sb.lobbyDay() >= 0
                && sb.areaName().toLowerCase(Locale.ROOT).contains("hollows")) {
            int dayColor = sb.lobbyDay() >= 11 ? COLOR_ALERT_RED : (sb.lobbyDay() >= 8 ? COLOR_SPEED : 0xFFCBD5E1);
            addLine("Lobby: Day " + sb.lobbyDay(), dayColor);
        }

        if (config.isShowSession()) {
            addLine("Session: " + formatCount(mining.sessionBlocksMined(), compact), COLOR_SESSION);
        }
        if (config.isShowBph()) {
            if (!mining.warmupComplete()) {
                addLine("Rate: Calculating...", COLOR_TEMPO);
            } else {
                addLine("Rate: ~" + formatBph(mining.bph()), COLOR_TEMPO);
            }
        }
        if (config.isShowTotal()) {
            addLine("Total: " + formatCount(mining.totalBlocksMined(), compact), COLOR_TOTAL);
        }

        boolean showSkyblockStats = !config.isShowStatsOnlyWithTool() || holdingTool;
        if (showSkyblockStats) {
            if (compactStyle) {
                buildCompactPrimaryStats(sb);
            } else {
                if (config.isShowMiningSpeed() && sb.miningSpeed() >= 0) {
                    addLine("Speed: ⸕" + formatStat(sb.miningSpeed(), false), COLOR_SPEED);
                }
                if (config.isShowMiningFortune() && sb.miningFortune() >= 0) {
                    addLine("Fortune: ☘" + formatStat(sb.miningFortune(), false), COLOR_FORTUNE);
                }
                if (config.isShowPristine() && sb.pristine() >= 0) {
                    addLine("Pristine: ✧" + formatStat(sb.pristine(), true), COLOR_PRISTINE);
                }
            }

            if (config.isShowSubFortunes() && sb.hasAnySubFortune()) {
                StringBuilder sub = new StringBuilder();
                appendTagged(sub, "Ore", sb.oreFortune());
                appendTagged(sub, "Gem", sb.gemstoneFortune());
                appendTagged(sub, "Blk", sb.blockFortune());
                appendTagged(sub, "Met", sb.dwarvenMetalFortune());
                if (!sub.isEmpty()) {
                    addLine("Sub-F: " + sub, COLOR_FORTUNE);
                }
            }

            if (config.isShowSpread() && sb.hasAnySpread()) {
                StringBuilder spr = new StringBuilder();
                if (sb.miningSpread() >= 0) {
                    spr.append("Spread: ▚").append(formatStat(sb.miningSpread(), false));
                }
                if (sb.gemstoneSpread() >= 0) {
                    if (!spr.isEmpty()) spr.append(" | ");
                    spr.append("GemSp: ▚").append(formatStat(sb.gemstoneSpread(), false));
                }
                if (!spr.isEmpty()) {
                    addLine(spr.toString(), COLOR_SPREAD);
                }
            }

            if (config.isShowDrillInfo() && sb.hasDrillInfo()) {
                StringBuilder drill = new StringBuilder();
                int fuelColor = COLOR_FUEL_OK;
                if (sb.fuelCurrent() >= 0 && sb.fuelMax() > 0) {
                    double pct = (sb.fuelCurrent() * 100.0) / sb.fuelMax();
                    if (pct <= config.getLowFuelThresholdPct()) {
                        fuelColor = COLOR_ALERT_RED;
                    }
                    drill.append("Fuel: ")
                            .append(formatCount(sb.fuelCurrent(), true))
                            .append("/")
                            .append(formatCount(sb.fuelMax(), true));
                    if (pct <= config.getLowFuelThresholdPct()) {
                        drill.append(" (!)");
                    }
                }
                if (sb.breakingPower() > 0) {
                    if (!drill.isEmpty()) drill.append(" | ");
                    drill.append("BP ").append(sb.breakingPower());
                }
                if (!drill.isEmpty()) {
                    addLine(drill.toString(), fuelColor);
                }
            }

            if (config.isShowSackGemstones()) {
                if (mining.sackGemstonesRough() >= 0L) {
                    String sackText = "Sack Gems: " + formatCount(mining.sackGemstonesRough(), true);
                    if (mining.sessionSackGemstonesGained() > 0L) {
                        sackText += " (+" + formatCount(mining.sessionSackGemstonesGained(), true) + ")";
                    }
                    addLine(sackText, 0xFFF472B6);
                } else if (config.isHypixelMode()) {
                    addLine("Sack Gems: Open /sacks", 0xFF94A3B8);
                }
            }

            if (config.isShowPristineCoins() && config.isTrackPristineAndCoins()
                    && (sb.sessionPristineProcs() > 0L
                    || mining.sessionSackGemstonesGained() > 0L
                    || sb.sessionMiningSackCoins() > 0.0)) {
                double estimatedCoins = SkyblockMiningStats.computeSessionCoins(mining, sb, config);
                String line = "Profit: " + formatCount(Math.round(estimatedCoins), true) + "c";
                if (mining.warmupComplete() && mining.activeMiningTimeMs() > 0L) {
                    double coinsPerHour = (estimatedCoins / (double) mining.activeMiningTimeMs()) * 3_600_000.0;
                    line += " (~" + formatCount(Math.round(coinsPerHour), true) + "/h)";
                }
                if (sb.sessionPristineProcs() > 0L) {
                    line += " | ✧" + sb.sessionPristineProcs();
                }
                addLine(line, COLOR_GOLD);
            }

            if (config.isShowAbility()) {
                if (!sb.abilityName().isEmpty()) {
                    String status = sb.abilityStatus().isEmpty() ? "" : " (" + sb.abilityStatus() + ")";
                    addLine("Ability: " + sb.abilityName() + status, COLOR_ABILITY);
                } else if (config.isHypixelMode()) {
                    addLine("Ability: CD " + formatStat(sb.effectiveCooldownSec(), true) + "s", COLOR_ABILITY);
                }
            }

            if (config.isShowPowders() && sb.hasAnyPowder()) {
                StringBuilder pow = new StringBuilder();
                appendPowder(pow, "M", sb.mithrilPowder(), sb.mithrilGained(), mining);
                appendPowder(pow, "G", sb.gemstonePowder(), sb.gemstoneGained(), mining);
                appendPowder(pow, "Gl", sb.glacitePowder(), sb.glaciteGained(), mining);
                if (!pow.isEmpty()) {
                    addLine("Powder: " + pow, COLOR_POWDER);
                }
            }

            if (config.isShowMineshaftCounter() && sb.areaName().toLowerCase(Locale.ROOT).contains("glacite")) {
                String msLine = "Mineshaft: " + sb.blocksSinceMineshaft() + " blocks";
                if (sb.sessionMineshaftsFound() > 0) {
                    msLine += " (found: " + sb.sessionMineshaftsFound() + ")";
                }
                addLine(msLine, 0xFF7DD3FC);
            }

            if (config.isShowPowderChests() && config.isTrackPowderChests() && sb.sessionPowderChests() > 0L) {
                String chestLine = "Chests: " + sb.sessionPowderChests();
                if (mining.warmupComplete() && mining.activeMiningTimeMs() > 0L) {
                    double cph = (sb.sessionPowderChests() / (double) mining.activeMiningTimeMs()) * 3_600_000.0;
                    chestLine += " (~" + Math.round(cph) + "/h)";
                }
                addLine(chestLine, COLOR_GOLD);
            }

            if (config.isShowRouteStatus() && config.isRouteEnabled()) {
                MiningRouteManager.RouteSnapshot route = MiningRouteManager.getInstance().getSnapshot();
                if (!route.waypoints().isEmpty()) {
                    MiningRouteManager.RouteWaypoint activeWp = route.waypoints().get(route.activeIndex());
                    addLine("Route: " + activeWp.name() + " (" + (route.activeIndex() + 1) + "/" + route.waypoints().size() + ")", 0xFF4ADE80);
                }
            }

            if (config.isShowCommissions() && !sb.activeCommissions().isEmpty()) {
                int limit = Math.min(3, sb.activeCommissions().size());
                for (int i = 0; i < limit; i++) {
                    addLine("Comm: " + sb.activeCommissions().get(i), 0xFF93C5FD);
                }
            }

            if (config.isShowHeatCold()) {
                if (!Double.isNaN(sb.cold())) {
                    double absCold = Math.abs(sb.cold());
                    long roundedCold = Math.round(absCold);
                    int coldColor = (config.getHighColdThreshold() > 0 && absCold >= config.getHighColdThreshold())
                            ? COLOR_ALERT_RED
                            : COLOR_THERMAL;
                    String coldStr = roundedCold == 0L ? "0" : ("-" + roundedCold);
                    String coldLine = "Cold: " + coldStr + "❄";
                    if (config.getHighColdThreshold() > 0 && absCold >= config.getHighColdThreshold()) {
                        coldLine += " (!)";
                    }
                    if (config.isShowColdFreezeTimer() && sb.coldFreezeSecondsRemaining() > 0L) {
                        long s = sb.coldFreezeSecondsRemaining();
                        coldLine += String.format(Locale.ROOT, " (freeze ~%dm %02ds)", s / 60L, s % 60L);
                    }
                    addLine(coldLine, coldColor);
                } else if (!Double.isNaN(sb.heat()) && sb.heat() > 0) {
                    addLine("Heat: " + formatStat(sb.heat(), false) + "♨", 0xFFF97316);
                }
            }
        }

        int maxW = 0;
        for (HudLine line : cachedLines) {
            maxW = Math.max(maxW, font.width(line.text()));
        }
        cachedMaxWidth = maxW;
        lastManagerRevision = currentManagerRev;
        lastSkyblockRevision = currentSkyblockRev;
        lastHoldingTool = holdingTool;
        lastRebuildTimestampMs = now;
    }

    private void buildCompactPrimaryStats(SkyblockMiningStats.Snapshot sb) {
        StringBuilder line = new StringBuilder();
        if (config.isShowMiningSpeed() && sb.miningSpeed() >= 0) {
            line.append("⸕").append(formatStat(sb.miningSpeed(), false));
        }
        if (config.isShowMiningFortune() && sb.miningFortune() >= 0) {
            if (!line.isEmpty()) line.append(" | ");
            line.append("☘").append(formatStat(sb.miningFortune(), false));
        }
        if (config.isShowPristine() && sb.pristine() >= 0) {
            if (!line.isEmpty()) line.append(" | ");
            line.append("✧").append(formatStat(sb.pristine(), true));
        }
        if (!line.isEmpty()) {
            addLine(line.toString(), COLOR_SPEED);
        }
    }

    private void addLine(String text, int color) {
        cachedLines.add(new HudLine(Component.literal(text), color));
    }

    private static void appendTagged(StringBuilder sb, String label, double value) {
        if (value < 0) return;
        if (!sb.isEmpty()) sb.append(" | ");
        sb.append(label).append(": ").append(formatStat(value, false));
    }

    private static void appendPowder(
            StringBuilder sb,
            String label,
            long total,
            long gained,
            MiningTrackerManager.Snapshot mining
    ) {
        if (total < 0) return;
        if (!sb.isEmpty()) sb.append(" | ");
        sb.append(label).append(": ").append(formatCount(total, true));
        if (gained > 0) {
            sb.append(" (+").append(formatCount(gained, true));
            if (mining.warmupComplete() && mining.activeMiningTimeMs() > 0L) {
                long perHour = Math.round((gained / (double) mining.activeMiningTimeMs()) * 3_600_000.0);
                sb.append(", ").append(formatCount(perHour, true)).append("/h");
            }
            sb.append(")");
        }
    }

    public static String formatStat(double value, boolean allowDecimal) {
        if (value < 0) {
            return "—";
        }
        if (allowDecimal && Math.abs(value - Math.rint(value)) > 0.001) {
            return String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return Long.toString(Math.round(value));
    }

    public static String formatCount(long count, boolean compact) {
        if (!compact) {
            return Long.toString(count);
        }
        if (count >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.2fM", count / 1_000_000.0);
        }
        if (count >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fk", count / 1_000.0);
        }
        return Long.toString(count);
    }

    public static String formatBph(double bph) {
        if (bph >= 1_000_000.0) {
            return String.format(Locale.ROOT, "%.2fM/h", bph / 1_000_000.0);
        }
        if (bph >= 1_000.0) {
            return String.format(Locale.ROOT, "%.1fk/h", bph / 1_000.0);
        }
        return Math.round(bph) + "/h";
    }

    private record HudLine(Component text, int color) {
    }
}
