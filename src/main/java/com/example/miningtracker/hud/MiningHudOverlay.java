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
    private static final int PADDING_X = 6;
    private static final int PADDING_Y = 5;
    private static final int LINE_SPACING = 2;
    private static final int BACKGROUND_COLOR = 0x900D1017;
    private static final int ACCENT_COLOR = 0xFF38BDF8;
    private static final int COLOR_SESSION = 0xFFF8FAFC;
    private static final int COLOR_TEMPO = 0xFF4ADE80;
    private static final int COLOR_TOTAL = 0xFFFBBF24;
    private static final long REFRESH_INTERVAL_MS = 1_000L;

    private static volatile boolean cacheInvalidated = true;

    private final MiningTrackerConfig config;
    private final MiningTrackerManager manager;

    private Component cachedSessionLine = Component.empty();
    private Component cachedTempoLine = Component.empty();
    private Component cachedTotalLine = Component.empty();
    private int cachedMaxWidth = 80;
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

        // Avoid double-drawing while inside the interactive HUD editor
        if (client.gui.screen() instanceof HudEditorScreen) {
            return;
        }

        renderAt(graphics, client.font, config.getHudX(), config.getHudY(), config.getHudScale());
    }

    public void renderEditorPreview(GuiGraphicsExtractor graphics, Font font, int x, int y, float scale) {
        renderAt(graphics, font, x, y, scale);
    }

    public int getUnscaledBoxWidth(Font font) {
        refreshCacheIfNeeded(font);
        return cachedMaxWidth + (PADDING_X * 2) + 2;
    }

    public int getUnscaledBoxHeight(Font font) {
        int lineHeight = font.lineHeight;
        return (lineHeight * 3) + (LINE_SPACING * 2) + (PADDING_Y * 2);
    }

    private void renderAt(GuiGraphicsExtractor graphics, Font font, int x, int y, float scale) {
        refreshCacheIfNeeded(font);

        int lineHeight = font.lineHeight;
        int boxWidth = cachedMaxWidth + (PADDING_X * 2) + 2;
        int boxHeight = (lineHeight * 3) + (LINE_SPACING * 2) + (PADDING_Y * 2);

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
        graphics.text(font, cachedSessionLine, textX, textY, COLOR_SESSION, shadow);
        textY += lineHeight + LINE_SPACING;
        graphics.text(font, cachedTempoLine, textX, textY, COLOR_TEMPO, shadow);
        textY += lineHeight + LINE_SPACING;
        graphics.text(font, cachedTotalLine, textX, textY, COLOR_TOTAL, shadow);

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
        boolean compact = config.isCompactNumbers();

        cachedSessionLine = Component.literal("Sesja: " + formatCount(snapshot.sessionBlocksMined(), compact));
        if (!snapshot.warmupComplete()) {
            cachedTempoLine = Component.literal("Tempo: Obliczanie...");
        } else {
            cachedTempoLine = Component.literal("Tempo: ~" + formatBph(snapshot.bph()));
        }
        cachedTotalLine = Component.literal("Łącznie: " + formatCount(snapshot.totalBlocksMined(), compact));

        cachedMaxWidth = Math.max(
                font.width(cachedSessionLine),
                Math.max(font.width(cachedTempoLine), font.width(cachedTotalLine))
        );
        lastRevision = snapshot.revision();
        lastRebuildTimestampMs = now;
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
}
