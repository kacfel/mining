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
    }

    public void renderEditorPreview(GuiGraphicsExtractor graphics, Font font, int x, int y, float scale) {
        renderAt(graphics, font, x, y, scale, true);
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
                addLine("Wiatr (" + sb.windDirection() + "): OK (+600 Speed)", COLOR_TEMPO);
            } else {
                addLine("Wiatr: Obróć się -> " + sb.windDirection(), COLOR_SPEED);
            }
        }

        if (config.isShowLobbyDay()
                && sb.lobbyDay() >= 0
                && sb.areaName().toLowerCase(Locale.ROOT).contains("hollows")) {
            int dayColor = sb.lobbyDay() >= 11 ? COLOR_ALERT_RED : (sb.lobbyDay() >= 8 ? COLOR_SPEED : 0xFFCBD5E1);
            addLine("Lobby: Dzień " + sb.lobbyDay(), dayColor);
        }

        if (config.isShowSession()) {
            addLine("Sesja: " + formatCount(mining.sessionBlocksMined(), compact), COLOR_SESSION);
        }
        if (config.isShowBph()) {
            if (!mining.warmupComplete()) {
                addLine("Tempo: Obliczanie...", COLOR_TEMPO);
            } else {
                addLine("Tempo: ~" + formatBph(mining.bph()), COLOR_TEMPO);
            }
        }
        if (config.isShowTotal()) {
            addLine("Łącznie: " + formatCount(mining.totalBlocksMined(), compact), COLOR_TOTAL);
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
                    drill.append("Paliwo: ")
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
                    String sackText = "Sack Gemy: " + formatCount(mining.sackGemstonesRough(), true);
                    if (mining.sessionSackGemstonesGained() > 0L) {
                        sackText += " (+" + formatCount(mining.sessionSackGemstonesGained(), true) + ")";
                    }
                    addLine(sackText, 0xFFF472B6);
                } else if (config.isHypixelMode()) {
                    addLine("Sack Gemy: Otwórz /sacks", 0xFF94A3B8);
                }
            }

            if (config.isShowPristineCoins() && config.isTrackPristineAndCoins()
                    && (sb.sessionPristineProcs() > 0L || mining.sessionSackGemstonesGained() > 0L)) {
                double estimatedCoins = SkyblockMiningStats.computeSessionCoins(mining, sb, config);
                String line = "Zysk: " + formatCount(Math.round(estimatedCoins), true) + "c";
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
                    addLine("Zdolność: " + sb.abilityName() + status, COLOR_ABILITY);
                } else if (config.isHypixelMode()) {
                    addLine("Zdolność: CD " + formatStat(sb.effectiveCooldownSec(), true) + "s", COLOR_ABILITY);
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
                String msLine = "Mineshaft: " + sb.blocksSinceMineshaft() + " bloków";
                if (sb.sessionMineshaftsFound() > 0) {
                    msLine += " (znalezione: " + sb.sessionMineshaftsFound() + ")";
                }
                addLine(msLine, 0xFF7DD3FC);
            }

            if (config.isShowPowderChests() && config.isTrackPowderChests() && sb.sessionPowderChests() > 0L) {
                String chestLine = "Skrzynki: " + sb.sessionPowderChests();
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
                    addLine("Trasa: " + activeWp.name() + " (" + (route.activeIndex() + 1) + "/" + route.waypoints().size() + ")", 0xFF4ADE80);
                }
            }

            if (config.isShowCommissions() && !sb.activeCommissions().isEmpty()) {
                int limit = Math.min(3, sb.activeCommissions().size());
                for (int i = 0; i < limit; i++) {
                    addLine("Zlec.: " + sb.activeCommissions().get(i), 0xFF93C5FD);
                }
            }

            if (config.isShowHeatCold()) {
                if (!Double.isNaN(sb.cold())) {
                    int coldColor = Math.abs(sb.cold()) >= config.getHighColdThreshold() ? COLOR_ALERT_RED : COLOR_THERMAL;
                    String coldLine = "Cold: " + formatStat(sb.cold(), false) + "❄";
                    if (config.isShowColdFreezeTimer() && sb.coldFreezeSecondsRemaining() > 0L) {
                        long s = sb.coldFreezeSecondsRemaining();
                        coldLine += String.format(Locale.ROOT, " (zamarz. ~%dm %02ds)", s / 60L, s % 60L);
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
