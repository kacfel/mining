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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final String DEFAULT_ROUTE_NAME = "Default";
    private static final long POWDER_CHEST_WAIT_EXPIRY_MS = 6_000L;
    private static final long PUZZLER_EXPIRY_MS = 60_000L;

    private static MiningRouteManager instance;

    private final Path routePath;
    private final Path routesPath;
    private final Map<String, List<RouteWaypoint>> namedRoutes = new LinkedHashMap<>();
    private final List<RouteWaypoint> waypoints = new ArrayList<>();
    private final List<StructureMarker> structureMarkers = new ArrayList<>();
    private final List<BlockPos> powderChests = new ArrayList<>();
    private final List<CorpseMarker> corpseMarkers = new ArrayList<>();

    private String activeRouteName = DEFAULT_ROUTE_NAME;
    private int activeIndex = 0;
    private long lastAdvanceTimestampMs = 0L;

    private Vec3 firstCompassOrigin = null;
    private Vec3 firstCompassDir = null;

    private int waitingForPowderChestCount = 0;
    private long lastPowderChestTriggerMs = 0L;

    private BlockPos puzzlerPos = null;
    private long puzzlerSetTimestampMs = 0L;

    private BlockPos mineshaftExitPos = null;

    private MiningRouteManager() {
        Path cfgDir = FabricLoader.getInstance()
                .getConfigDir()
                .resolve("miningtracker");
        this.routePath = cfgDir.resolve("route.json");
        this.routesPath = cfgDir.resolve("routes.json");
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
        namedRoutes.clear();
        activeRouteName = DEFAULT_ROUTE_NAME;

        if (Files.exists(routesPath)) {
            try {
                String json = Files.readString(routesPath, StandardCharsets.UTF_8);
                RoutesFileData data = GSON.fromJson(json, RoutesFileData.class);
                if (data != null && data.routes != null && !data.routes.isEmpty()) {
                    for (Map.Entry<String, List<RouteWaypoint>> e : data.routes.entrySet()) {
                        String name = (e.getKey() == null || e.getKey().isBlank()) ? DEFAULT_ROUTE_NAME : e.getKey().trim();
                        namedRoutes.put(name, e.getValue() != null ? new ArrayList<>(e.getValue()) : new ArrayList<>());
                    }
                    if (data.activeRouteName != null && namedRoutes.containsKey(data.activeRouteName)) {
                        activeRouteName = data.activeRouteName;
                    } else {
                        activeRouteName = namedRoutes.keySet().iterator().next();
                    }
                    waypoints.addAll(namedRoutes.getOrDefault(activeRouteName, List.of()));
                    clampIndex();
                    return;
                }
            } catch (Exception e) {
                LOGGER.warn("Nie udalo sie wczytac profili tras {}", routesPath, e);
            }
        }

        if (Files.exists(routePath)) {
            try {
                String json = Files.readString(routePath, StandardCharsets.UTF_8);
                List<RouteWaypoint> loaded = GSON.fromJson(json, WAYPOINT_LIST_TYPE);
                if (loaded != null) {
                    waypoints.addAll(loaded);
                }
            } catch (Exception e) {
                LOGGER.warn("Nie udalo sie wczytac trasy {}", routePath, e);
            }
        }
        namedRoutes.put(activeRouteName, new ArrayList<>(waypoints));
        clampIndex();
    }

    private void save() {
        try {
            namedRoutes.put(activeRouteName, new ArrayList<>(waypoints));
            Path parent = routesPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            RoutesFileData data = new RoutesFileData(activeRouteName, namedRoutes);
            Path tmp = routesPath.resolveSibling("routes.json.tmp");
            Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, routesPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, routesPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Nie udalo sie zapisac tras {}", routesPath, e);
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

    public synchronized List<String> getRouteNames() {
        return List.copyOf(namedRoutes.keySet());
    }

    public synchronized String getActiveRouteName() {
        return activeRouteName;
    }

    public synchronized boolean switchRoute(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String trimmed = name.trim();
        if (!namedRoutes.containsKey(trimmed)) {
            return false;
        }
        namedRoutes.put(activeRouteName, new ArrayList<>(waypoints));
        activeRouteName = trimmed;
        waypoints.clear();
        waypoints.addAll(namedRoutes.getOrDefault(activeRouteName, List.of()));
        activeIndex = 0;
        save();
        return true;
    }

    public synchronized String cycleRoute() {
        if (namedRoutes.size() <= 1) {
            return activeRouteName;
        }
        List<String> names = new ArrayList<>(namedRoutes.keySet());
        int idx = names.indexOf(activeRouteName);
        String next = names.get((idx + 1) % names.size());
        switchRoute(next);
        return activeRouteName;
    }

    public synchronized void saveCurrentAs(String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        String trimmed = name.trim();
        namedRoutes.put(activeRouteName, new ArrayList<>(waypoints));
        activeRouteName = trimmed;
        namedRoutes.put(trimmed, new ArrayList<>(waypoints));
        save();
    }

    public synchronized boolean deleteRoute(String name) {
        if (name == null || namedRoutes.size() <= 1 || !namedRoutes.containsKey(name)) {
            return false;
        }
        namedRoutes.remove(name);
        if (activeRouteName.equals(name)) {
            activeRouteName = namedRoutes.keySet().iterator().next();
            waypoints.clear();
            waypoints.addAll(namedRoutes.getOrDefault(activeRouteName, List.of()));
            activeIndex = 0;
        }
        save();
        return true;
    }

    public synchronized String exportToClipboard() {
        JsonArray arr = new JsonArray();
        for (RouteWaypoint wp : waypoints) {
            JsonObject obj = new JsonObject();
            obj.addProperty("x", wp.x());
            obj.addProperty("y", wp.y());
            obj.addProperty("z", wp.z());
            obj.addProperty("r", 0);
            obj.addProperty("g", 215);
            obj.addProperty("b", 255);
            JsonObject opts = new JsonObject();
            opts.addProperty("name", wp.name());
            obj.add("options", opts);
            arr.add(obj);
        }
        String json = GSON.toJson(arr);
        Minecraft.getInstance().keyboardHandler.setClipboard(json);
        return json;
    }

    public synchronized void addStructureMarker(BlockPos pos, String label, int color) {
        addStructureMarker(pos, label, color, false, false, false);
    }

    public synchronized void addStructureMarker(BlockPos pos, String label, int color, boolean autoScanned) {
        addStructureMarker(pos, label, color, autoScanned, false, false);
    }

    public synchronized void addStructureMarker(
            BlockPos pos,
            String label,
            int color,
            boolean autoScanned,
            boolean uniqueInLobby
    ) {
        addStructureMarker(pos, label, color, autoScanned, uniqueInLobby, false);
    }

    /**
     * Adds or updates a Crystal Hollows / lobby structure marker.
     */
    public synchronized void addStructureMarker(
            BlockPos pos,
            String label,
            int color,
            boolean autoScanned,
            boolean uniqueInLobby,
            boolean replaceExisting
    ) {
        if (pos == null) return;
        if (uniqueInLobby) {
            for (int i = 0; i < structureMarkers.size(); i++) {
                if (structureMarkers.get(i).label.equals(label)) {
                    if (replaceExisting) {
                        structureMarkers.set(i, new StructureMarker(pos.getX(), pos.getY(), pos.getZ(), label, color, autoScanned));
                    }
                    return;
                }
            }
            structureMarkers.add(new StructureMarker(pos.getX(), pos.getY(), pos.getZ(), label, color, autoScanned));
            return;
        }

        double mergeRadiusSq = autoScanned ? 6400.0 : 9.0; // 80-block dedup for multi-chunk Grottos / Compass
        for (StructureMarker existing : structureMarkers) {
            if (existing.label.equals(label) && existing.pos().distSqr(pos) < mergeRadiusSq) {
                return;
            }
        }
        structureMarkers.add(new StructureMarker(pos.getX(), pos.getY(), pos.getZ(), label, color, autoScanned));
    }

    public synchronized void clearStructureMarkers() {
        structureMarkers.clear();
        firstCompassOrigin = null;
        firstCompassDir = null;
    }

    /**
     * Clears all lobby-scoped temporary markers (e.g. Mineshaft Portal, structures,
     * powder chests, Puzzler, Mineshaft exit & corpses) when switching lobbies or entering/leaving a Mineshaft.
     */
    public synchronized void clearLobbyMarkers() {
        structureMarkers.clear();
        firstCompassOrigin = null;
        firstCompassDir = null;
        powderChests.clear();
        waitingForPowderChestCount = 0;
        puzzlerPos = null;
        mineshaftExitPos = null;
        corpseMarkers.clear();
    }

    public synchronized void clearMineshaftState() {
        mineshaftExitPos = null;
        corpseMarkers.clear();
    }

    public synchronized void setMineshaftExitIfUnset(BlockPos pos) {
        if (pos != null && mineshaftExitPos == null) {
            mineshaftExitPos = pos.immutable();
        }
    }

    public synchronized void registerCorpse(BlockPos pos, CorpseKind kind) {
        if (pos == null || kind == null) return;
        for (CorpseMarker existing : corpseMarkers) {
            if (existing.pos().distSqr(pos) <= 4.0) {
                return;
            }
        }
        corpseMarkers.add(new CorpseMarker(pos.getX(), pos.getY(), pos.getZ(), kind, false));
    }

    public synchronized void markCorpseLooted(String kindKeyword, BlockPos playerPos) {
        int bestIdx = -1;
        double bestDist = Double.MAX_VALUE;
        String upper = kindKeyword == null ? "" : kindKeyword.toUpperCase(Locale.ROOT);
        for (int i = 0; i < corpseMarkers.size(); i++) {
            CorpseMarker m = corpseMarkers.get(i);
            if (m.looted()) continue;
            if (!upper.isEmpty() && !m.kind().name().equals(upper)) continue;
            double d = playerPos != null ? m.pos().distSqr(playerPos) : 0.0;
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        if (bestIdx >= 0) {
            CorpseMarker m = corpseMarkers.get(bestIdx);
            corpseMarkers.set(bestIdx, new CorpseMarker(m.x(), m.y(), m.z(), m.kind(), true));
        }
    }

    public synchronized void recordPowderChestUncovered() {
        long now = System.currentTimeMillis();
        if (now - lastPowderChestTriggerMs > POWDER_CHEST_WAIT_EXPIRY_MS) {
            waitingForPowderChestCount = 0;
        }
        waitingForPowderChestCount++;
        lastPowderChestTriggerMs = now;
    }

    public synchronized void onBlockStateUpdate(BlockPos pos, BlockState newState, BlockPos playerPos) {
        if (pos == null || newState == null) return;
        if (newState.isAir() || !newState.is(Blocks.CHEST)) {
            powderChests.removeIf(p -> p.equals(pos));
            if (puzzlerPos != null && puzzlerPos.equals(pos)) {
                puzzlerPos = null;
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (waitingForPowderChestCount > 0 && (now - lastPowderChestTriggerMs) <= POWDER_CHEST_WAIT_EXPIRY_MS) {
            if (playerPos == null || pos.distSqr(playerPos) <= 144.0) {
                BlockPos immutable = pos.immutable();
                if (!powderChests.contains(immutable)) {
                    powderChests.add(immutable);
                }
                waitingForPowderChestCount = Math.max(0, waitingForPowderChestCount - 1);
            }
        }
    }

    public synchronized void removeNearestPowderChest(BlockPos playerPos) {
        if (playerPos == null || powderChests.isEmpty()) return;
        int bestIdx = -1;
        double bestDist = 64.0;
        for (int i = 0; i < powderChests.size(); i++) {
            double d = powderChests.get(i).distSqr(playerPos);
            if (d <= bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        if (bestIdx >= 0) {
            powderChests.remove(bestIdx);
        }
    }

    public synchronized void setPuzzlerPos(BlockPos pos) {
        this.puzzlerPos = pos != null ? pos.immutable() : null;
        this.puzzlerSetTimestampMs = System.currentTimeMillis();
    }

    public synchronized void clearPuzzlerPos() {
        this.puzzlerPos = null;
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
        addStructureMarker(resultPos, "Structure (Compass)", 0xFFFACC15);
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
        if (puzzlerPos != null && (System.currentTimeMillis() - puzzlerSetTimestampMs) > PUZZLER_EXPIRY_MS) {
            puzzlerPos = null;
        }
        return new RouteSnapshot(
                activeRouteName,
                List.copyOf(waypoints),
                activeIndex,
                List.copyOf(structureMarkers),
                firstCompassOrigin != null,
                List.copyOf(powderChests),
                puzzlerPos,
                mineshaftExitPos,
                List.copyOf(corpseMarkers)
        );
    }

    public enum CorpseKind {
        LAPIS("Lapis (Free)", 0xFF3B82F6),
        UMBER("Umber (Umber Key)", 0xFFF59E0B),
        TUNGSTEN("Tungsten (Tungsten Key)", 0xFFD1D5DB),
        VANGUARD("Vanguard (Skeleton Key)", 0xFF22D3EE);

        private final String displayName;
        private final int color;

        CorpseKind(String displayName, int color) {
            this.displayName = displayName;
            this.color = color;
        }

        public String displayName() {
            return displayName;
        }

        public int color() {
            return color;
        }
    }

    public record CorpseMarker(int x, int y, int z, CorpseKind kind, boolean looted) {
        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public Vec3 center() {
            return new Vec3(x + 0.5, y + 1.0, z + 0.5);
        }
    }

    private static final class RoutesFileData {
        String activeRouteName;
        Map<String, List<RouteWaypoint>> routes;

        RoutesFileData(String activeRouteName, Map<String, List<RouteWaypoint>> routes) {
            this.activeRouteName = activeRouteName;
            this.routes = routes;
        }
    }

    public record RouteWaypoint(int x, int y, int z, String name) {
        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public Vec3 center() {
            return new Vec3(x + 0.5, y + 0.5, z + 0.5);
        }
    }

    public record StructureMarker(int x, int y, int z, String label, int color, boolean autoScanned) {
        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }

        public Vec3 center() {
            return new Vec3(x + 0.5, y + 0.5, z + 0.5);
        }
    }

    public record RouteSnapshot(
            String activeRouteName,
            List<RouteWaypoint> waypoints,
            int activeIndex,
            List<StructureMarker> structureMarkers,
            boolean hasFirstCompassRay,
            List<BlockPos> powderChests,
            BlockPos puzzlerPos,
            BlockPos mineshaftExitPos,
            List<CorpseMarker> corpseMarkers
    ) {
    }

    public record TriangulationResult(int status, BlockPos pos) {
    }
}
