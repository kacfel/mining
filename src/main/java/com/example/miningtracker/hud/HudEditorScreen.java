package com.example.miningtracker.hud;

import com.example.miningtracker.MiningTrackerClient;
import com.example.miningtracker.config.MiningTrackerConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Interactive drag-and-drop & scroll-to-scale HUD position editor inspired by IQ Mod's HUD editor.
 */
public final class HudEditorScreen extends Screen {
    private static final int ACCENT_CYAN = 0xFF38BDF8;
    private static final int PANEL_BG = 0xD80E1118;
    private static final int PANEL_BORDER = 0xFF263047;
    private static final int BUTTON_BG = 0xFF1A2233;
    private static final int BUTTON_HOVER = 0xFF25324B;

    private enum Target {
        NONE,
        HUD,
        MAP
    }

    private final Screen parent;
    private final MiningTrackerConfig config;
    private final MiningHudOverlay hudOverlay;

    private Target activeDrag = Target.NONE;
    private Target lastSelected = Target.HUD;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD Editor - Mining Tracker"));
        this.parent = parent;
        this.config = MiningTrackerConfig.getInstance();
        this.hudOverlay = MiningTrackerClient.getHudOverlay();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Keep live game view visible behind the editor with a light tint
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x5506080D);

        // Subtle alignment center guides
        graphics.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x22FFFFFF);
        graphics.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0x22FFFFFF);

        int hudX = config.getHudX();
        int hudY = config.getHudY();
        float hudScale = config.getHudScale();
        int hudW = Math.round(hudOverlay.getUnscaledBoxWidth(this.font) * hudScale);
        int hudH = Math.round(hudOverlay.getUnscaledBoxHeight(this.font) * hudScale);

        // Render live Stats HUD preview
        hudOverlay.renderEditorPreview(graphics, this.font, hudX, hudY, hudScale);
        int hudOutline = (activeDrag == Target.HUD || lastSelected == Target.HUD) ? 0xFFA855F7 : ACCENT_CYAN;
        drawOutline(graphics, hudX - 2, hudY - 2, hudX + hudW + 2, hudY + hudH + 2, hudOutline);
        graphics.text(this.font, "HUD Info", hudX, Math.max(2, hudY - 11), hudOutline, true);

        // Render independent CH Radar Map preview
        if (config.isShowCrystalHollowsMap()) {
            int mapX = config.getMapX();
            int mapY = config.getMapY();
            float mapScale = config.getMapScale();
            int mapW = Math.round(hudOverlay.getUnscaledMapWidth() * mapScale);
            int mapH = Math.round(hudOverlay.getUnscaledMapHeight() * mapScale);

            hudOverlay.renderMapEditorPreview(graphics, this.font, mapX, mapY, mapScale);
            int mapOutline = (activeDrag == Target.MAP || lastSelected == Target.MAP) ? 0xFFA855F7 : ACCENT_CYAN;
            drawOutline(graphics, mapX - 2, mapY - 2, mapX + mapW + 2, mapY + mapH + 2, mapOutline);
            graphics.text(this.font, "CH Map", mapX, Math.max(2, mapY - 11), mapOutline, true);
        }

        // Bottom control bar
        int barW = 340;
        int barH = 44;
        int barX = (this.width - barW) / 2;
        int barY = this.height - barH - 18;

        graphics.fill(barX, barY, barX + barW, barY + barH, PANEL_BG);
        drawOutline(graphics, barX, barY, barX + barW, barY + barH, PANEL_BORDER);

        String info = (lastSelected == Target.MAP && config.isShowCrystalHollowsMap())
                ? String.format(Locale.ROOT, "[CH Map] X: %d  Y: %d  Scale: %.2fx  (Drag / Scroll)",
                config.getMapX(), config.getMapY(), config.getMapScale())
                : String.format(Locale.ROOT, "[HUD Info] X: %d  Y: %d  Scale: %.2fx  (Drag / Scroll)",
                hudX, hudY, hudScale);
        graphics.text(this.font, info, barX + 10, barY + 7, 0xFFCBD5E1, false);

        int resetBtnX = barX + 10;
        int resetBtnY = barY + 20;
        int resetBtnW = 150;
        int resetBtnH = 18;
        boolean resetHovered = isInRect(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH);
        graphics.fill(resetBtnX, resetBtnY, resetBtnX + resetBtnW, resetBtnY + resetBtnH, resetHovered ? BUTTON_HOVER : BUTTON_BG);
        drawOutline(graphics, resetBtnX, resetBtnY, resetBtnX + resetBtnW, resetBtnY + resetBtnH, PANEL_BORDER);
        drawCenteredText(graphics, "Reset Positions", resetBtnX + resetBtnW / 2, resetBtnY + 5, 0xFFF8FAFC);

        int doneBtnX = barX + barW - 160;
        int doneBtnY = barY + 20;
        int doneBtnW = 150;
        int doneBtnH = 18;
        boolean doneHovered = isInRect(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, doneBtnH);
        graphics.fill(doneBtnX, doneBtnY, doneBtnX + doneBtnW, doneBtnY + doneBtnH, doneHovered ? 0xFF0284C7 : 0xFF0369A1);
        drawOutline(graphics, doneBtnX, doneBtnY, doneBtnX + doneBtnW, doneBtnY + doneBtnH, ACCENT_CYAN);
        drawCenteredText(graphics, "Done (Save)", doneBtnX + doneBtnW / 2, doneBtnY + 5, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }

        double mx = event.x();
        double my = event.y();

        int barW = 340;
        int barH = 44;
        int barX = (this.width - barW) / 2;
        int barY = this.height - barH - 18;

        int resetBtnX = barX + 10;
        int resetBtnY = barY + 20;
        if (isInRect(mx, my, resetBtnX, resetBtnY, 150, 18)) {
            config.setHudX(10);
            config.setHudY(10);
            config.setHudScale(1.0f);
            config.setMapX(220);
            config.setMapY(10);
            config.setMapScale(1.0f);
            MiningHudOverlay.invalidateCache();
            return true;
        }

        int doneBtnX = barX + barW - 160;
        int doneBtnY = barY + 20;
        if (isInRect(mx, my, doneBtnX, doneBtnY, 150, 18)) {
            onClose();
            return true;
        }

        if (config.isShowCrystalHollowsMap()) {
            int mapX = config.getMapX();
            int mapY = config.getMapY();
            float mapScale = config.getMapScale();
            int mapW = Math.round(hudOverlay.getUnscaledMapWidth() * mapScale);
            int mapH = Math.round(hudOverlay.getUnscaledMapHeight() * mapScale);
            if (isInRect(mx, my, mapX - 6, mapY - 6, mapW + 12, mapH + 12)) {
                activeDrag = Target.MAP;
                lastSelected = Target.MAP;
                dragOffsetX = (int) mx - mapX;
                dragOffsetY = (int) my - mapY;
                return true;
            }
        }

        int hudX = config.getHudX();
        int hudY = config.getHudY();
        float hudScale = config.getHudScale();
        int hudW = Math.round(hudOverlay.getUnscaledBoxWidth(this.font) * hudScale);
        int hudH = Math.round(hudOverlay.getUnscaledBoxHeight(this.font) * hudScale);

        if (isInRect(mx, my, hudX - 6, hudY - 6, hudW + 12, hudH + 12)) {
            activeDrag = Target.HUD;
            lastSelected = Target.HUD;
            dragOffsetX = (int) mx - hudX;
            dragOffsetY = (int) my - hudY;
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (activeDrag == Target.HUD && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            float scale = config.getHudScale();
            int boxW = Math.round(hudOverlay.getUnscaledBoxWidth(this.font) * scale);
            int boxH = Math.round(hudOverlay.getUnscaledBoxHeight(this.font) * scale);
            int maxX = Math.max(0, this.width - boxW);
            int maxY = Math.max(0, this.height - boxH);

            config.setHudX(Math.max(0, Math.min(maxX, (int) event.x() - dragOffsetX)));
            config.setHudY(Math.max(0, Math.min(maxY, (int) event.y() - dragOffsetY)));
            return true;
        }
        if (activeDrag == Target.MAP && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            float scale = config.getMapScale();
            int boxW = Math.round(hudOverlay.getUnscaledMapWidth() * scale);
            int boxH = Math.round(hudOverlay.getUnscaledMapHeight() * scale);
            int maxX = Math.max(0, this.width - boxW);
            int maxY = Math.max(0, this.height - boxH);

            config.setMapX(Math.max(0, Math.min(maxX, (int) event.x() - dragOffsetX)));
            config.setMapY(Math.max(0, Math.min(maxY, (int) event.y() - dragOffsetY)));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            activeDrag = Target.NONE;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        float delta = verticalAmount > 0 ? 0.05f : -0.05f;
        Target scrollTarget = lastSelected;
        if (config.isShowCrystalHollowsMap()) {
            int mx = config.getMapX();
            int my = config.getMapY();
            float ms = config.getMapScale();
            int mw = Math.round(hudOverlay.getUnscaledMapWidth() * ms);
            int mh = Math.round(hudOverlay.getUnscaledMapHeight() * ms);
            if (isInRect(mouseX, mouseY, mx - 6, my - 6, mw + 12, mh + 12)) {
                scrollTarget = Target.MAP;
                lastSelected = Target.MAP;
            }
        }
        if (scrollTarget == Target.MAP && config.isShowCrystalHollowsMap()) {
            float rounded = Math.round((config.getMapScale() + delta) * 20.0f) / 20.0f;
            config.setMapScale(rounded);
        } else {
            float rounded = Math.round((config.getHudScale() + delta) * 20.0f) / 20.0f;
            config.setHudScale(rounded);
        }
        return true;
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
}
