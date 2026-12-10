package com.example.miningtracker.skyblock;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Manages Coleweight/SkyHanni-compatible 3D mining routes, auto-advance on arrival,
 * temporary structure markers, and Wishing Compass 2-ray triangulation.
 */
public final class MiningRouteManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("miningtracker");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type WAYPOINT_LIST_TYPE = new TypeToken<List<RouteWaypoint>>() {}.getType();
    private static final Pattern COORD_LINE_PATTERN = Pattern.compile("(-?\\d+)[,\\s]+(-?\\d+)[,\\s]+(-?\\d+)");

    private static MiningRouteManager instance;

    private final Path routePath;
    private final List<RouteWaypoint> waypoints = new ArrayList<>();
    private final List<StructureMarker> structureMarkers = new ArrayList<>();

    private int activeIndex = 0;
    private long lastAdvanceTimestampMs = 0L;

    private Vec3 firstCompassOrigin = null;
    private Vec3 firstCompassDir = null;

    private MiningRouteManager() {
        this.routePath = FabricLoader.getInstance()
                .getConfigDir()
                .resolve("miningtracker")
                .resolve("route.json");
        load();
    }

    public static synchronized MiningRouteManager getInstance() {
        if (instance == null) {
            instance = new MiningRouteManager();
        }
        return instance;
    }

    public synchronized void load() {
        waypoints.clear();
        if (!Files.exists(routePath)) {
            return;
        }
        try {
            String json = Files.readString(routePath, StandardCharsets.UTF_8);
            List<RouteWaypoint> loaded = GSON.fromJson(json, WAYPOINT_LIST_TYPE);
            if (loaded != null) {
                waypoints.addAll(loaded);
            }
            clampIndex();
        } catch (Exception e) {
            LOGGER.warn("Nie udalo sie wczytac trasy {}", routePath, e);
        }
    }

    private void save() {
        try {
            Path parent = routePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = routePath.resolveSibling("route.json.tmp");
            Files.writeString(tmp, GSON.toJson(waypoints), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, routePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, routePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Nie udalo sie zapisac trasy {}", routePath, e);
        }
    }

    /**
     * Imports a mining route from clipboard (Coleweight JSON, Base64/Gzip, Skytils, or plain coordinates).
     *
     * @return number of imported waypoints, or 0 if clipboard did not contain a valid route.
     */
    public synchronized int importFromClipboard() {
        String raw = Minecraft.getInstance().keyboardHandler.getClipboard();
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        String trimmed = raw.trim();
        List<RouteWaypoint> parsed = tryParseRoute(trimmed);
        if (parsed.isEmpty()) {
            String decoded = tryDecodeBase64OrGzip(trimmed);
            if (decoded != null) {
                parsed = tryParseRoute(decoded);
            }
        }
        if (parsed.isEmpty()) {
            return 0;
        }

        waypoints.clear();
        waypoints.addAll(parsed);
        activeIndex = 0;
        save();
        MiningTrackerConfig.getInstance().setRouteEnabled(true);
        MiningTrackerConfig.getInstance().save();
        return waypoints.size();
    }

    private List<RouteWaypoint> tryParseRoute(String text) {
        List<RouteWaypoint> result = new ArrayList<>();
        // 1. Try JSON (Coleweight array or Skytils object)
        try {
            JsonElement element = JsonParser.parseString(text);
            if (element.isJsonArray()) {
                extractFromArray(element.getAsJsonArray(), result);
                if (!result.isEmpty()) return result;
            } else if (element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if (obj.has("categories") && obj.get("categories").isJsonArray()) {
                    for (JsonElement cat : obj.getAsJsonArray("categories")) {
                        if (cat.isJsonObject() && cat.getAsJsonObject().has("waypoints")) {
                            extractFromArray(cat.getAsJsonObject().getAsJsonArray("waypoints"), result);
                        }
                    }
                    if (!result.isEmpty()) return result;
                }
                if (obj.has("waypoints") && obj.get("waypoints").isJsonArray()) {
                    extractFromArray(obj.getAsJsonArray("waypoints"), result);
                    if (!result.isEmpty()) return result;
                }
            }
        } catch (Exception ignored) {
        }

        // 2. Fallback: plain text coordinate lines ("x y z" or "x, y, z")
        int idx = 1;
        for (String line : text.split("\\r?\\n")) {
            Matcher m = COORD_LINE_PATTERN.matcher(line.trim());
            if (m.find()) {
                try {
                    int x = Integer.parseInt(m.group(1));
                    int y = Integer.parseInt(m.group(2));
                    int z = Integer.parseInt(m.group(3));
                    result.add(new RouteWaypoint(x, y, z, "#" + idx++));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return result;
    }

    private void extractFromArray(JsonArray arr, List<RouteWaypoint> out) {
        int idx = out.size() + 1;
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject obj = el.getAsJsonObject();
            if (!obj.has("x") || !obj.has("y") || !obj.has("z")) continue;

            int x = (int) Math.floor(obj.get("x").getAsDouble());
            int y = (int) Math.floor(obj.get("y").getAsDouble());
            int z = (int) Math.floor(obj.get("z").getAsDouble());
            String name = "#" + idx;

            if (obj.has("name") && !obj.get("name").isJsonNull()) {
                String n = obj.get("name").getAsString().trim();
                if (!n.isEmpty()) name = n;
            } else if (obj.has("options") && obj.get("options").isJsonObject()) {
                JsonObject opts = obj.getAsJsonObject("options");
                if (opts.has("name") && !opts.get("name").isJsonNull()) {
                    String n = opts.get("name").getAsString().trim();
                    if (!n.isEmpty()) name = n;
                }
            }
            out.add(new RouteWaypoint(x, y, z, name));
            idx++;
        }
    }

    private static String tryDecodeBase64OrGzip(String raw) {
        String candidate = raw;
        int v1 = candidate.indexOf("V1:");
        if (v1 >= 0) {
            candidate = candidate.substring(v1 + 3).trim();
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(candidate);
            if (decoded.length >= 2 && decoded[0] == (byte) 0x1F && decoded[1] == (byte) 0x8B) {
                try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(decoded))) {
                    return new String(gis.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
            return new String(decoded, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized void addWaypointAtPlayer(LocalPlayer player, String label) {
        if (player == null) return;
        BlockPos pos = player.blockPosition().below();
        String name = (label == null || label.isBlank()) ? "#" + (waypoints.size() + 1) : label.trim();
        waypoints.add(new RouteWaypoint(pos.getX(), pos.getY(), pos.getZ(), name));
        save();
        MiningTrackerConfig.getInstance().setRouteEnabled(true);
        MiningTrackerConfig.getInstance().save();
    }

    public synchronized void nextWaypoint() {
        if (waypoints.isEmpty()) return;
        activeIndex = (activeIndex + 1) % waypoints.size();
    }

    public synchronized void prevWaypoint() {
        if (waypoints.isEmpty()) return;
        activeIndex = (activeIndex - 1 + waypoints.size()) % waypoints.size();
    }

    public synchronized void clearRoute() {
        waypoints.clear();
        activeIndex = 0;
        save();
    }

    public synchronized void addStructureMarker(BlockPos pos, String label, int color) {
        if (pos == null) return;
        structureMarkers.removeIf(m -> m.label.equals(label) && m.pos().distSqr(pos) < 9.0);
        structureMarkers.add(new StructureMarker(pos.getX(), pos.getY(), pos.getZ(), label, color));
    }

    public synchronized void clearStructureMarkers() {
        structureMarkers.clear();
        firstCompassOrigin = null;
        firstCompassDir = null;
    }

    /**
     * Records a Wishing Compass look ray. On the second ray, computes the 3D/XZ intersection
     * and creates a structure waypoint.
     *
     * @return status code: 1 = first ray saved, 2 = triangulated marker created, 0 = rays too parallel.
     */
    public synchronized TriangulationResult recordCompassRay(LocalPlayer player) {
        if (player == null) {
            return new TriangulationResult(0, null);
        }
        Vec3 origin = player.getEyePosition();
        Vec3 dir = player.getLookAngle().normalize();

        if (firstCompassOrigin == null) {
            firstCompassOrigin = origin;
            firstCompassDir = dir;
            return new TriangulationResult(1, null);
        }

        // Solve 2D XZ intersection: p1 + t*d1 = p2 + u*d2
        double det = firstCompassDir.x * dir.z - firstCompassDir.z * dir.x;
        if (Math.abs(det) < 0.05) {
            firstCompassOrigin = origin;
            firstCompassDir = dir;
            return new TriangulationResult(0, null);
        }

        double dx = origin.x - firstCompassOrigin.x;
        double dz = origin.z - firstCompassOrigin.z;
        double t = (dx * dir.z - dz * dir.x) / det;
        double u = (dx * firstCompassDir.z - dz * firstCompassDir.x) / det;

        if (t < 3.0 || u < 3.0 || t > 1200.0 || u > 1200.0) {
            firstCompassOrigin = origin;
            firstCompassDir = dir;
            return new TriangulationResult(0, null);
        }

        double ix = firstCompassOrigin.x + t * firstCompassDir.x;
        double iz = firstCompassOrigin.z + t * firstCompassDir.z;
        double iy = ((firstCompassOrigin.y + t * firstCompassDir.y) + (origin.y + u * dir.y)) * 0.5;
        BlockPos resultPos = BlockPos.containing(ix, Math.max(30, Math.min(180, iy)), iz);

        firstCompassOrigin = null;
        firstCompassDir = null;
        addStructureMarker(resultPos, "Struktura (Kompas)", 0xFFFACC15);
        return new TriangulationResult(2, resultPos);
    }

    public synchronized void tick(LocalPlayer player) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (!cfg.isRouteEnabled() || !cfg.isRouteAutoAdvance() || player == null || waypoints.size() < 2) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAdvanceTimestampMs < 600L) {
            return;
        }

        clampIndex();
        RouteWaypoint active = waypoints.get(activeIndex);
        double radius = cfg.getRouteAdvanceRadius();
        double distSq = player.position().distanceToSqr(active.x + 0.5, active.y + 1.0, active.z + 0.5);
        if (distSq <= radius * radius) {
            activeIndex = (activeIndex + 1) % waypoints.size();
            lastAdvanceTimestampMs = now;
        }
    }

    private void clampIndex() {
        if (waypoints.isEmpty()) {
            activeIndex = 0;
        } else if (activeIndex < 0 || activeIndex >= waypoints.size()) {
            activeIndex = 0;
        }
    }

    public synchronized RouteSnapshot getSnapshot() {
        clampIndex();
        return new RouteSnapshot(
                List.copyOf(waypoints),
                activeIndex,
                List.copyOf(structureMarkers),
                firstCompassOrigin != null
        );
    }

    public record RouteWaypoint(int x, int y, int z, String name) {
        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public Vec3 center() {
            return new Vec3(x + 0.5, y + 0.5, z + 0.5);
        }
    }

    public record StructureMarker(int x, int y, int z, String label, int color) {
        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public Vec3 center() {
            return new Vec3(x + 0.5, y + 0.5, z + 0.5);
        }
    }

    public record RouteSnapshot(
            List<RouteWaypoint> waypoints,
            int activeIndex,
            List<StructureMarker> structureMarkers,
            boolean hasFirstCompassRay
    ) {
    }

    public record TriangulationResult(int status, BlockPos pos) {
    }
}
