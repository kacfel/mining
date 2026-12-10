package com.example.miningtracker.hud;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.tracking.MiningTrackerManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

import java.util.Locale;

/**
 * Renders the 3-line mining statistics HUD overlay with zero per-frame text allocations.
 */
public final class MiningHudOverlay implements HudElement {
    private static final int PADDING = 4;
    private static final int LINE_SPACING = 2;
    private static final int BACKGROUND_COLOR = 0x80000000;
    private static final int COLOR_SESSION = 0xFFFFFFFF;
    private static final int COLOR_TEMPO = 0xFF55FF55;
    private static final int COLOR_TOTAL = 0xFFFFD700;
    private static final long REFRESH_INTERVAL_MS = 1_000L;

    private static volatile boolean cacheInvalidated = true;

    private final MiningTrackerConfig config;
    private final MiningTrackerManager manager;

    private Component cachedSessionLine = Component.empty();
    private Component cachedTempoLine = Component.empty();
    private Component cachedTotalLine = Component.empty();
    private int cachedMaxWidth = 0;
    private long lastRevision = -1L;
    private long lastRebuildTimestampMs = 0L;

    public MiningHudOverlay(MiningTrackerConfig config, MiningTrackerManager manager) {
        this.config = config;
        this.manager = manager;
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

        Font font = client.font;
        refreshCacheIfNeeded(font);

        int lineHeight = font.lineHeight;
        int boxWidth = cachedMaxWidth + (PADDING * 2);
        int boxHeight = (lineHeight * 3) + (LINE_SPACING * 2) + (PADDING * 2);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) config.getHudX(), (float) config.getHudY());
        float scale = config.getHudScale();
        pose.scale(scale, scale);

        if (config.isDrawBackground()) {
            graphics.fill(0, 0, boxWidth, boxHeight, BACKGROUND_COLOR);
        }

        boolean shadow = config.isTextShadow();
        int textY = PADDING;
        graphics.text(font, cachedSessionLine, PADDING, textY, COLOR_SESSION, shadow);
        textY += lineHeight + LINE_SPACING;
        graphics.text(font, cachedTempoLine, PADDING, textY, COLOR_TEMPO, shadow);
        textY += lineHeight + LINE_SPACING;
        graphics.text(font, cachedTotalLine, PADDING, textY, COLOR_TOTAL, shadow);

        pose.popMatrix();
    }

    private void refreshCacheIfNeeded(Font font) {
        long now = System.currentTimeMillis();
        long currentRevision = manager.getRevision();

        if (!cacheInvalidated
                && currentRevision == lastRevision
                && (now - lastRebuildTimestampMs) < REFRESH_INTERVAL_MS) {
            return;
        }

        cacheInvalidated = false;
        MiningTrackerManager.Snapshot snapshot = manager.getSnapshot();

        cachedSessionLine = Component.literal("Sesja: " + formatCount(snapshot.sessionBlocksMined()));
        if (!snapshot.warmupComplete()) {
            cachedTempoLine = Component.literal("Tempo: Obliczanie...");
        } else {
            cachedTempoLine = Component.literal("Tempo: ~" + formatBph(snapshot.bph()));
        }
        cachedTotalLine = Component.literal("Łącznie: " + formatCount(snapshot.totalBlocksMined()));

        cachedMaxWidth = Math.max(
                font.width(cachedSessionLine),
                Math.max(font.width(cachedTempoLine), font.width(cachedTotalLine))
        );
        lastRevision = snapshot.revision();
        lastRebuildTimestampMs = now;
    }

    private static String formatCount(long count) {
        return Long.toString(count);
    }

    private static String formatBph(double bph) {
        if (bph >= 1_000_000.0) {
            return String.format(Locale.ROOT, "%.2fM/h", bph / 1_000_000.0);
        }
        if (bph >= 1_000.0) {
            return String.format(Locale.ROOT, "%.1fk/h", bph / 1_000.0);
        }
        return Math.round(bph) + "/h";
    }
}
