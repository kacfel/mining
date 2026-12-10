package com.example.miningtracker.render;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.skyblock.MiningRouteManager;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Renders 3D mining route waypoints, guiding lines, and structure markers using Minecraft 26.2 {@link Gizmos}.
 */
public final class MiningWaypointRenderer {
    private static final int ACTIVE_STROKE = 0xFF22C55E;
    private static final int ACTIVE_FILL = 0x5522C55E;
    private static final int NEXT_STROKE = 0xFFA855F7;
    private static final int NEXT_FILL = 0x44A855F7;
    private static final int OTHER_STROKE = 0xAA38BDF8;
    private static final int OTHER_FILL = 0x2238BDF8;
    private static final int LINE_NEXT_COLOR = 0xFF38BDF8;
    private static final int LINE_PLAYER_COLOR = 0xAA22C55E;

    private MiningWaypointRenderer() {
    }

    public static void register() {
        LevelExtractionEvents.END_EXTRACTION.register(MiningWaypointRenderer::onEndExtraction);
    }

    private static void onEndExtraction(LevelExtractionContext context) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || context.level() == null) {
            return;
        }

        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        MiningRouteManager.RouteSnapshot snap = MiningRouteManager.getInstance().getSnapshot();

        if (cfg.isRouteEnabled() && !snap.waypoints().isEmpty()) {
            renderRoute(player, snap, cfg);
        }

        for (MiningRouteManager.StructureMarker marker : snap.structureMarkers()) {
            AABB box = new AABB(marker.pos());
            int fill = (marker.color() & 0x00FFFFFF) | 0x44000000;
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(marker.color(), 2.5F, fill)).setAlwaysOnTop();

            double dist = Math.sqrt(player.position().distanceToSqr(marker.center()));
            Gizmos.billboardText(
                    marker.label() + " (" + Math.round(dist) + "m)",
                    marker.center().add(0.0, 1.15, 0.0),
                    TextGizmo.Style.forColorAndCentered(marker.color())
            ).setAlwaysOnTop();
        }
    }

    private static void renderRoute(
            LocalPlayer player,
            MiningRouteManager.RouteSnapshot snap,
            MiningTrackerConfig cfg
    ) {
        List<MiningRouteManager.RouteWaypoint> waypoints = snap.waypoints();
        int total = waypoints.size();
        int activeIdx = snap.activeIndex();
        int nextIdx = (activeIdx + 1) % total;

        for (int i = 0; i < total; i++) {
            MiningRouteManager.RouteWaypoint wp = waypoints.get(i);
            boolean isActive = (i == activeIdx);
            boolean isNext = (total > 1 && i == nextIdx);

            int stroke = isActive ? ACTIVE_STROKE : (isNext ? NEXT_STROKE : OTHER_STROKE);
            int fill = isActive ? ACTIVE_FILL : (isNext ? NEXT_FILL : OTHER_FILL);
            AABB box = new AABB(wp.pos());
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(stroke, isActive ? 3.0F : 2.0F, fill)).setAlwaysOnTop();

            double dist = Math.sqrt(player.position().distanceToSqr(wp.center()));
            if (isActive || isNext || dist <= 48.0) {
                String prefix = isActive ? "▶ " : "";
                Gizmos.billboardText(
                        prefix + wp.name() + " (" + Math.round(dist) + "m)",
                        wp.center().add(0.0, 1.05, 0.0),
                        TextGizmo.Style.forColorAndCentered(stroke)
                ).setAlwaysOnTop();
            }
        }

        MiningRouteManager.RouteWaypoint activeWp = waypoints.get(activeIdx);
        if (total > 1) {
            MiningRouteManager.RouteWaypoint nextWp = waypoints.get(nextIdx);
            Gizmos.line(activeWp.center(), nextWp.center(), LINE_NEXT_COLOR, 2.5F).setAlwaysOnTop();
        }
        if (cfg.isRoutePlayerLine()) {
            Vec3 fromPlayer = player.position().add(0.0, 0.4, 0.0);
            Gizmos.line(fromPlayer, activeWp.center(), LINE_PLAYER_COLOR, 2.0F).setAlwaysOnTop();
        }
    }
}
