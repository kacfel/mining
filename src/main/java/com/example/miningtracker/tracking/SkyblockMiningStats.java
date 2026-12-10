package com.example.miningtracker.tracking;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.skyblock.BazaarPriceService;
import com.example.miningtracker.skyblock.MiningRouteManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Live parser for Hypixel SkyBlock mining statistics:
 * Tab List widgets, Scoreboard, held tool Lore, Gemstone Sack GUI,
 * {@code [Sacks]} chat hover deltas, Pristine drops, Bazaar profit,
 * Cold Freeze timer, Gone with the Wind direction, Glacite Mineshafts,
 * Powder Chests, Rare Spawn alerts, and auto-calibrated Pickaxe Ability cooldowns.
 */
public final class SkyblockMiningStats {
    private static final Pattern MINING_SPEED_PATTERN = Pattern.compile("Mining Speed:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern MINING_FORTUNE_PATTERN = Pattern.compile("(?<![A-Za-z])Mining Fortune:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern ORE_FORTUNE_PATTERN = Pattern.compile("Ore Fortune:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern BLOCK_FORTUNE_PATTERN = Pattern.compile("Block Fortune:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern GEMSTONE_FORTUNE_PATTERN = Pattern.compile("Gemstone Fortune:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern DWARVEN_FORTUNE_PATTERN = Pattern.compile("Dwarven Metal Fortune:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern PRISTINE_PATTERN = Pattern.compile("Pristine:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern MINING_SPREAD_PATTERN = Pattern.compile("Mining Spread:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern GEMSTONE_SPREAD_PATTERN = Pattern.compile("Gemstone Spread:\\s*[^\\d-]*([\\d,.]+)");

    private static final Pattern MITHRIL_POWDER_PATTERN = Pattern.compile("Mithril(?: Powder)?:\\s*([\\d,.]+)");
    private static final Pattern GEMSTONE_POWDER_PATTERN = Pattern.compile("Gemstone(?: Powder)?:\\s*([\\d,.]+)");
    private static final Pattern GLACITE_POWDER_PATTERN = Pattern.compile("Glacite(?: Powder)?:\\s*([\\d,.]+)");

    private static final Pattern AREA_PATTERN = Pattern.compile("^Area:\\s*(.+)$");
    private static final Pattern COLD_PATTERN = Pattern.compile("Cold:\\s*[^\\d-]*(-?[\\d,.]+)");
    private static final Pattern HEAT_PATTERN = Pattern.compile("Heat:\\s*[^\\d-]*([\\d,.]+)");
    private static final Pattern WIND_DIR_PATTERN = Pattern.compile("(?:Gone with the Wind|Wind)\\s*[:\\[(]?\\s*([NSEW]{1,2}|North|South|East|West)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ABILITY_TAB_PATTERN = Pattern.compile("Pickaxe Ability:\\s*(.+?)(?:\\s*\\(([^)]+)\\)|:\\s*(Available|Ready|\\d+s))?$");
    private static final Pattern ABILITY_SUBLINE_PATTERN = Pattern.compile("^(.+?)(?:\\s*\\(([^)]+)\\)|:\\s*(Available|Ready|\\d+s))$");
    private static final Pattern ABILITY_LORE_PATTERN = Pattern.compile("(?:Pickaxe Ability|Ability):\\s*(.+?)(?:\\s*\\(Right Click\\))?$");
    private static final Pattern ABILITY_COOLDOWN_LORE_PATTERN = Pattern.compile("Cooldown:\\s*([\\d.]+)s");
    private static final Pattern ABILITY_CHAT_USED_PATTERN = Pattern.compile("You used your (.+?) Pickaxe Ability!");
    private static final Pattern ABILITY_CHAT_READY_PATTERN = Pattern.compile("(.+?) is now available!");
    private static final Pattern ABILITY_CHAT_COOLDOWN_PATTERN = Pattern.compile("is on cooldown for (\\d+)\\s*s");

    private static final Pattern FUEL_LORE_PATTERN = Pattern.compile("Fuel:\\s*([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
    private static final Pattern BREAKING_POWER_PATTERN = Pattern.compile("Breaking Power\\s+(\\d+)");
    private static final Pattern DRILL_CDR_LORE_PATTERN = Pattern.compile("Reduces Pickaxe Ability cooldown by (\\d+)%");

    private static final Pattern SACK_STORED_PATTERN = Pattern.compile("Stored:\\s*([\\d,]+)");
    private static final Pattern SACK_TIER_PATTERN = Pattern.compile("(Rough|Flawed|Fine|Flawless|Perfect)(?:\\s+[A-Za-z]+\\s+Gemstone)?:\\s*([\\d,]+)");
    private static final Pattern SACK_CHAT_DELTA_PATTERN = Pattern.compile("([+-][\\d,]+)\\s+(Rough|Flawed|Fine|Flawless|Perfect)\\s+([A-Za-z]+)\\s+Gemstone");
    private static final Pattern SACK_RESOURCE_DELTA_PATTERN = Pattern.compile("^\\s*([+-][\\d,]+)\\s+([A-Za-z' ]+?)\\s*(?:\\(|$)");

    private static final Pattern PRISTINE_PROC_PATTERN = Pattern.compile("PRISTINE!\\s+You found\\s+.*?Flawed\\s+([A-Za-z]+)\\s+Gemstone\\s+x(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern COMMISSION_PATTERN = Pattern.compile("^(.+?):\\s*(\\d+(?:\\.\\d+)?%|DONE)$");
    private static final Pattern PUZZLER_PATTERN = Pattern.compile("^\\[NPC\\] Puzzler:\\s*((?:▲|▶|◀|▼){10})$");
    private static final Pattern FETCHUR_PATTERN = Pattern.compile("^\\[NPC\\] Fetchur:\\s*(?:its|theyre)\\s+([a-zA-Z, \\-]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MUNCHER_PATTERN = Pattern.compile("^\\[NPC\\] Fossil Muncher:\\s*the fossil i want\\s+([a-zA-Z, \\-]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CORPSE_LOOT_PATTERN = Pattern.compile("([A-Z]+)\\s+CORPSE LOOT!");
    private static final Pattern CHAT_CH_COORDS_PATTERN = Pattern.compile("\\bx?:?\\s*(\\d{3})[,\\s]+y?:?\\s*(\\d{2,3})[,\\s]+z?:?\\s*(\\d{3})\\b", Pattern.CASE_INSENSITIVE);

    private static final Set<String> GEMSTONE_TYPES = Set.of(
            "ruby", "amber", "sapphire", "jade", "amethyst", "topaz",
            "jasper", "opal", "onyx", "aquamarine", "citrine", "peridot"
    );

    private static final Map<String, String> MINING_SACK_PRODUCTS = Map.ofEntries(
            Map.entry("mithril", "MITHRIL_ORE"),
            Map.entry("enchanted mithril", "ENCHANTED_MITHRIL"),
            Map.entry("pure mithril", "PURE_MITHRIL"),
            Map.entry("titanium", "TITANIUM_ORE"),
            Map.entry("enchanted titanium", "ENCHANTED_TITANIUM"),
            Map.entry("hard stone", "HARD_STONE"),
            Map.entry("enchanted hard stone", "ENCHANTED_HARD_STONE"),
            Map.entry("glacite", "GLACITE"),
            Map.entry("enchanted glacite", "ENCHANTED_GLACITE"),
            Map.entry("umber", "UMBER"),
            Map.entry("enchanted umber", "ENCHANTED_UMBER"),
            Map.entry("tungsten", "TUNGSTEN"),
            Map.entry("enchanted tungsten", "ENCHANTED_TUNGSTEN"),
            Map.entry("coal", "COAL"),
            Map.entry("enchanted coal", "ENCHANTED_COAL"),
            Map.entry("iron ingot", "IRON_INGOT"),
            Map.entry("enchanted iron", "ENCHANTED_IRON"),
            Map.entry("gold ingot", "GOLD_INGOT"),
            Map.entry("enchanted gold", "ENCHANTED_GOLD"),
            Map.entry("diamond", "DIAMOND"),
            Map.entry("enchanted diamond", "ENCHANTED_DIAMOND"),
            Map.entry("emerald", "EMERALD"),
            Map.entry("enchanted emerald", "ENCHANTED_EMERALD"),
            Map.entry("lapis lazuli", "INK_SACK:4"),
            Map.entry("enchanted lapis lazuli", "ENCHANTED_LAPIS_LAZULI"),
            Map.entry("redstone", "REDSTONE"),
            Map.entry("enchanted redstone", "ENCHANTED_REDSTONE"),
            Map.entry("nether quartz", "QUARTZ"),
            Map.entry("enchanted quartz", "ENCHANTED_QUARTZ"),
            Map.entry("obsidian", "OBSIDIAN"),
            Map.entry("enchanted obsidian", "ENCHANTED_OBSIDIAN"),
            Map.entry("cobblestone", "COBBLESTONE"),
            Map.entry("enchanted cobblestone", "ENCHANTED_COBBLESTONE"),
            Map.entry("netherrack", "NETHERRACK"),
            Map.entry("end stone", "END_STONE"),
            Map.entry("sulphur", "SULPHUR_ORE")
    );

    private static final Map<String, String> FETCHUR_ANSWERS = Map.ofEntries(
            Map.entry("yellow and see through", "Yellow Stained Glass"),
            Map.entry("circular and sometimes moves", "Compass"),
            Map.entry("expensive minerals", "Mithril"),
            Map.entry("useful during celebrations", "Firework Rocket"),
            Map.entry("hot and gives energy", "Cheap / Decent / Black Coffee"),
            Map.entry("tall and can be opened", "Wooden / Iron Door"),
            Map.entry("brown and fluffy", "Rabbit's Foot"),
            Map.entry("explosive but more than usual", "Superboom TNT"),
            Map.entry("wearable and grows", "Pumpkin"),
            Map.entry("shiny and makes sparks", "Flint and Steel"),
            Map.entry("green and some dudes trade stuff for it", "Emerald"),
            Map.entry("red and soft", "Red Wool")
    );

    private static final Map<String, String> MUNCHER_ANSWERS = Map.of(
            "lived underground and dug tunnels", "Claw Fossil",
            "had a really fancy tail", "Clubbed Fossil",
            "was the king of his kind", "Footprint Fossil",
            "lived underwater", "Helix Fossil",
            "was kinda spiny u know", "Spine Fossil",
            "lived in herds and was quite woolly", "Tusk Fossil",
            "is pretty rough to look at", "Ugly Fossil",
            "had a really pointy beak", "Webbed Fossil"
    );

    private static final long POLL_INTERVAL_MS = 500L;

    private static SkyblockMiningStats instance;

    private final Map<String, Double> calibratedCooldowns = new HashMap<>();
    private final Map<String, Long> sessionFlawedByGemType = new HashMap<>();
    private final List<String> activeCommissions = new ArrayList<>();
    private final Set<Long> scannedChChunks = new HashSet<>();

    private long lastPollTimestampMs = 0L;
    private long lastAbilityTickSecond = -1L;
    private long revision = 0L;

    private String areaName = "";
    private long lobbyDay = -1L;

    private double miningSpeed = -1.0;
    private double miningFortune = -1.0;
    private double pristine = -1.0;
    private double oreFortune = -1.0;
    private double blockFortune = -1.0;
    private double gemstoneFortune = -1.0;
    private double dwarvenMetalFortune = -1.0;
    private double miningSpread = -1.0;
    private double gemstoneSpread = -1.0;

    private long mithrilPowder = -1L;
    private long gemstonePowder = -1L;
    private long glacitePowder = -1L;

    private long initialMithrilPowder = -1L;
    private long initialGemstonePowder = -1L;
    private long initialGlacitePowder = -1L;

    private double cold = Double.NaN;
    private double coldSampleValue = Double.NaN;
    private long coldSampleTimestampMs = 0L;
    private long coldFreezeSecondsRemaining = -1L;
    private double heat = Double.NaN;

    private String windDirection = "";
    private double lastPlayerYaw = 0.0;

    private String abilityName = "";
    private String abilityStatus = "";
    private long abilityUsedTimestampMs = 0L;
    private long abilityReadyTimestampMs = 0L;
    private int detectedLoreDrillCdrPct = -1;
    private double detectedLoreCooldownSec = -1.0;

    private long fuelCurrent = -1L;
    private long fuelMax = -1L;
    private int breakingPower = -1;

    private long sessionPristineProcs = 0L;
    private long sessionPristineFlawedCount = 0L;
    private double sessionMiningSackCoins = 0.0;
    private long sessionPowderChests = 0L;
    private long blocksSinceMineshaft = 0L;
    private long sessionMineshaftsFound = 0L;
    private boolean coldAlarmTriggered = false;
    private boolean sawColdInPoll = false;
    private String lastAreaName = "";
    private String scoreboardSubArea = "";

    private String lobbyEvent = "";
    private boolean doublePowderActive = false;

    private String activeAlertBanner = "";
    private long activeAlertExpiresAtMs = 0L;

    private SkyblockMiningStats() {
    }

    public static synchronized SkyblockMiningStats getInstance() {
        if (instance == null) {
            instance = new SkyblockMiningStats();
        }
        return instance;
    }

    public synchronized void resetSessionTracking() {
        this.initialMithrilPowder = this.mithrilPowder;
        this.initialGemstonePowder = this.gemstonePowder;
        this.initialGlacitePowder = this.glacitePowder;
        this.sessionPristineProcs = 0L;
        this.sessionPristineFlawedCount = 0L;
        this.sessionMiningSackCoins = 0.0;
        this.sessionFlawedByGemType.clear();
        this.sessionPowderChests = 0L;
        this.sessionMineshaftsFound = 0L;
        this.blocksSinceMineshaft = 0L;
        this.coldAlarmTriggered = false;
        this.revision++;
    }

    public synchronized void resetCalibratedCooldowns() {
        this.calibratedCooldowns.clear();
        this.revision++;
    }

    public synchronized void onBlockMinedInZone() {
        if (this.areaName.toLowerCase(Locale.ROOT).contains("glacite")) {
            this.blocksSinceMineshaft++;
        }
    }

    public synchronized void onWorldJoin() {
        this.cold = Double.NaN;
        this.coldSampleValue = Double.NaN;
        this.coldSampleTimestampMs = 0L;
        this.coldFreezeSecondsRemaining = -1L;
        this.coldAlarmTriggered = false;
        this.heat = Double.NaN;
        this.windDirection = "";
        this.lobbyEvent = "";
        this.doublePowderActive = false;
        this.activeCommissions.clear();
        this.lastAreaName = "";
        this.scoreboardSubArea = "";
        this.scannedChChunks.clear();
        MiningRouteManager.getInstance().clearLobbyMarkers();
        this.revision++;
    }

    public synchronized void rescanCrystalHollowsChunks() {
        this.scannedChChunks.clear();
    }

    /**
     * Processes a game chat message and returns {@code false} if it should be hidden by the chest spam filter.
     */
    public synchronized boolean handleGameMessage(Component message, boolean overlay) {
        if (message == null || overlay) {
            return true;
        }
        String raw = ChatFormatting.stripFormatting(message.getString());
        if (raw == null || raw.isEmpty()) {
            return true;
        }

        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();

        // 0. Clear lobby markers immediately on Hypixel server swap ("Sending to server ...")
        if (raw.startsWith("Sending to server ")) {
            this.scoreboardSubArea = "";
            this.scannedChChunks.clear();
            MiningRouteManager.getInstance().clearLobbyMarkers();
            this.revision++;
        }

        // 1. Live [Sacks] hover gemstone & mining sack resource deltas
        if (raw.contains("[Sacks]")) {
            SackDeltaResult result = parseSacksHoverDelta(message);
            if (result.gemstoneRoughDelta() != 0L) {
                MiningTrackerManager.getInstance().addSackGemstonesDelta(result.gemstoneRoughDelta());
            }
            if (result.miningCoinsDelta() > 0.0) {
                this.sessionMiningSackCoins += result.miningCoinsDelta();
                this.revision++;
            }
        }

        // 2. Pristine procs (with per-gemstone tracking for accurate Bazaar profit)
        if (cfg.isTrackPristineAndCoins()) {
            Matcher pristineMatcher = PRISTINE_PROC_PATTERN.matcher(raw);
            if (pristineMatcher.find()) {
                try {
                    String gemType = pristineMatcher.group(1).toLowerCase(Locale.ROOT);
                    long qty = Math.max(1L, Long.parseLong(pristineMatcher.group(2)));
                    this.sessionPristineProcs++;
                    this.sessionPristineFlawedCount += qty;
                    if (GEMSTONE_TYPES.contains(gemType)) {
                        this.sessionFlawedByGemType.merge(gemType, qty, Long::sum);
                    }
                    this.revision++;
                } catch (NumberFormatException ignored) {
                }
            }
        }

        // 3. Powder Chests (Crystal Hollows) + 3D highlight trigger + optional spam hiding
        if (raw.contains("You uncovered a treasure chest!")) {
            MiningRouteManager.getInstance().recordPowderChestUncovered();
        } else if (raw.contains("You have successfully picked the lock on this chest!")) {
            Minecraft client = Minecraft.getInstance();
            MiningRouteManager.getInstance().removeNearestPowderChest(client.player != null ? client.player.blockPosition() : null);
        }
        if (cfg.isTrackPowderChests()) {
            if (raw.contains("You uncovered a treasure chest!")
                    || raw.contains("You have successfully picked the lock on this chest!")) {
                this.sessionPowderChests++;
                this.revision++;
            }
        }

        // 3b. Glacite Campfire cold reset & Mineshaft Corpse loot
        if (raw.contains("The warmth of the campfire reduced your")) {
            this.cold = 0.0;
            this.coldSampleValue = Double.NaN;
            this.coldSampleTimestampMs = 0L;
            this.coldFreezeSecondsRemaining = -1L;
            this.coldAlarmTriggered = false;
            this.revision++;
        }
        Matcher corpseLoot = CORPSE_LOOT_PATTERN.matcher(raw);
        if (corpseLoot.find()) {
            Minecraft client = Minecraft.getInstance();
            MiningRouteManager.getInstance().markCorpseLooted(
                    corpseLoot.group(1),
                    client.player != null ? client.player.blockPosition() : null
            );
        }

        // 3c. Dwarven / Glacite Solvers (Puzzler, Fetchur, Fossil Muncher)
        if (cfg.isPuzzlerSolver()) {
            Matcher puzzler = PUZZLER_PATTERN.matcher(raw.trim());
            if (puzzler.matches()) {
                int px = 181;
                int pz = 135;
                for (char c : puzzler.group(1).toCharArray()) {
                    if (c == '▲') pz++;
                    else if (c == '▼') pz--;
                    else if (c == '◀') px++;
                    else if (c == '▶') px--;
                }
                BlockPos targetPos = new BlockPos(px, 195, pz);
                MiningRouteManager.getInstance().setPuzzlerPos(targetPos);
                Minecraft client = Minecraft.getInstance();
                if (client.level != null) {
                    client.execute(() -> {
                        if (client.level != null) {
                            client.level.setBlockAndUpdate(targetPos, Blocks.EMERALD_BLOCK.defaultBlockState());
                        }
                    });
                }
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal(
                            "§b[MiningTracker] §aPuzzler solution: §f" + px + ", 195, " + pz));
                }
            }
        }
        if (cfg.isFetchurSolver()) {
            Matcher fetchur = FETCHUR_PATTERN.matcher(raw.trim());
            if (fetchur.find()) {
                String key = fetchur.group(1).toLowerCase(Locale.ROOT).trim();
                String ans = FETCHUR_ANSWERS.getOrDefault(key, fetchur.group(1));
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal(
                            "§b[MiningTracker] §eFetchur wants: §a" + ans));
                }
            }
            Matcher muncher = MUNCHER_PATTERN.matcher(raw.trim());
            if (muncher.find()) {
                String key = muncher.group(1).toLowerCase(Locale.ROOT).trim();
                String ans = MUNCHER_ANSWERS.getOrDefault(key, muncher.group(1));
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal(
                            "§b[MiningTracker] §eFossil Muncher wants: §a" + ans));
                }
            }
        }

        // 4. Rare Spawns & Mineshafts
        if (raw.contains("WOW! You found a Glacite Mineshaft portal!")) {
            this.sessionMineshaftsFound++;
            this.blocksSinceMineshaft = 0L;
            if (cfg.isRareSpawnAlerts()) {
                triggerAlert("GLACITE MINESHAFT!", 1.35F);
            }
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                BlockPos pos = client.player.blockPosition();
                MiningRouteManager.getInstance().addStructureMarker(pos, "Mineshaft Portal", 0xFF38BDF8);
            }
            this.revision++;
        } else if (cfg.isRareSpawnAlerts()) {
            if (raw.contains("A Golden Goblin has spawned!")) {
                triggerAlert("GOLDEN GOBLIN!", 1.3F);
            } else if (raw.contains("You hear the sound of something approaching...")) {
                triggerAlert("WORM / SCATHA!", 1.4F);
            } else if (raw.contains("You found a Fairy Grotto")) {
                triggerAlert("FAIRY GROTTO!", 1.3F);
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    MiningRouteManager.getInstance().addStructureMarker(
                            client.player.blockPosition(), "Fairy Grotto", 0xFFEC4899, true);
                }
            }
        }

        // 4b. Parse player-shared coordinates in Crystal Hollows chat
        if (isCurrentlyInCrystalHollows() && cfg.isMapShowStructureFinder()) {
            Matcher cm = CHAT_CH_COORDS_PATTERN.matcher(raw);
            if (cm.find()) {
                try {
                    int cx = Integer.parseInt(cm.group(1));
                    int cy = Integer.parseInt(cm.group(2));
                    int cz = Integer.parseInt(cm.group(3));
                    if (cx >= 202 && cx <= 823 && cz >= 202 && cz <= 823 && cy >= 30 && cy <= 190) {
                        String lower = raw.toLowerCase(Locale.ROOT);
                        String label = "Structure";
                        int color = 0xFF38BDF8;
                        if (lower.contains("grotto") || lower.contains("jasper")) { label = "Fairy Grotto"; color = 0xFFEC4899; }
                        else if (lower.contains("corleone")) { label = "Corleone"; color = 0xFFEF4444; }
                        else if (lower.contains("divan")) { label = "Mines of Divan"; color = 0xFFFACC15; }
                        else if (lower.contains("temple")) { label = "Jungle Temple"; color = 0xFF22C55E; }
                        else if (lower.contains("queen")) { label = "Goblin Queen"; color = 0xFFF97316; }
                        else if (lower.contains("king") || lower.contains("yolkar")) { label = "King Yolkar"; color = 0xFFFBBF24; }
                        else if (lower.contains("key") || lower.contains("guardian")) { label = "Key Guardian"; color = 0xFFF59E0B; }
                        else if (lower.contains("precursor") || lower.contains("city") || lower.contains("robot")) { label = "Precursor City"; color = 0xFF60A5FA; }
                        else if (lower.contains("bal") || lower.contains("khazad")) { label = "Bal"; color = 0xFFFB7185; }
                        else if (lower.contains("odawa")) { label = "Odawa"; color = 0xFF4ADE80; }
                        boolean unique = !label.equals("Fairy Grotto") && !label.equals("Key Guardian") && !label.equals("Structure");
                        MiningRouteManager.getInstance().addStructureMarker(new BlockPos(cx, cy, cz), label, color, true, unique, unique);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }

        // 5. 2x Powder / Lobby Event alerts
        if (raw.contains("2x Powder") && (raw.contains("started") || raw.contains("active"))) {
            if (!this.doublePowderActive && cfg.isEvent2xPowderAlert()) {
                triggerAlert("2X POWDER ACTIVE!", 1.25F);
            }
            this.doublePowderActive = true;
            this.lobbyEvent = "2x Powder";
            this.revision++;
        } else if (raw.contains("2x Powder") && raw.contains("ended")) {
            this.doublePowderActive = false;
            if (this.lobbyEvent.equals("2x Powder")) {
                this.lobbyEvent = "";
            }
            this.revision++;
        }

        // 6. Sky Mall buff detection
        if (raw.contains("-20% Pickaxe Ability Cooldown")) {
            cfg.setSkyMallCooldownEnabled(true);
            this.revision++;
        }

        // 7. Pickaxe Ability activation / cooldown / ready
        long now = System.currentTimeMillis();
        Matcher used = ABILITY_CHAT_USED_PATTERN.matcher(raw);
        if (used.find()) {
            this.abilityName = used.group(1).trim();
            this.abilityUsedTimestampMs = now;
            double cooldownSec = getEffectiveCooldownSeconds(this.abilityName);
            this.abilityReadyTimestampMs = now + Math.round(cooldownSec * 1_000.0);
            this.abilityStatus = "Cooldown";
            this.revision++;
        } else {
            Matcher cdMsg = ABILITY_CHAT_COOLDOWN_PATTERN.matcher(raw);
            if (cdMsg.find()) {
                try {
                    long sec = Long.parseLong(cdMsg.group(1));
                    this.abilityReadyTimestampMs = now + (sec * 1_000L);
                    this.abilityStatus = "Cooldown";
                    calibrateAbilityCooldownFromServer(now, sec);
                    this.revision++;
                } catch (NumberFormatException ignored) {
                }
            } else {
                Matcher ready = ABILITY_CHAT_READY_PATTERN.matcher(raw);
                if (ready.find()) {
                    String candidate = ready.group(1).trim();
                    if (isKnownAbilityName(candidate)) {
                        this.abilityName = candidate;
                        this.abilityStatus = "Ready";
                        this.abilityReadyTimestampMs = 0L;
                        this.abilityUsedTimestampMs = 0L;
                        if (cfg.isAbilityReadySound()) {
                            playUiPingSound(1.0F);
                        }
                        this.revision++;
                    }
                }
            }
        }

        // Optional chat filter for noisy Powder Chest spam (keeps rare items visible)
        if (cfg.isHideChestChatSpam() && isMinorChestSpam(raw)) {
            return false;
        }
        return true;
    }

    private static boolean isMinorChestSpam(String raw) {
        return raw.startsWith("You uncovered a treasure chest!")
                || raw.startsWith("You have successfully picked the lock on this chest!")
                || raw.contains("Powder Chest:")
                || (raw.startsWith("You received ") && (raw.contains("Mithril Powder")
                || raw.contains("Gemstone Powder")
                || raw.contains("Rough ")
                || raw.contains("Wishing Compass")
                || raw.contains("Goblin Egg")));
    }

    private void triggerAlert(String text, float pitch) {
        this.activeAlertBanner = text;
        this.activeAlertExpiresAtMs = System.currentTimeMillis() + 5_000L;
        playUiPingSound(pitch);
    }

    private void calibrateAbilityCooldownFromServer(long now, long serverRemainingSec) {
        if (!MiningTrackerConfig.getInstance().isAutoCalibrateCooldown()
                || this.abilityName.isEmpty()
                || this.abilityUsedTimestampMs <= 0L) {
            return;
        }
        long elapsedMs = now - this.abilityUsedTimestampMs;
        if (elapsedMs < 0L || elapsedMs > 180_000L) {
            return;
        }
        double totalSec = (elapsedMs / 1_000.0) + serverRemainingSec;
        if (totalSec >= 15.0 && totalSec <= 200.0) {
            double rounded = Math.round(totalSec * 10.0) / 10.0;
            this.calibratedCooldowns.put(normalizeAbilityKey(this.abilityName), rounded);
        }
    }

    private static void playUiPingSound(float pitch) {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> client.getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch)
        ));
    }

    private SackDeltaResult parseSacksHoverDelta(Component root) {
        long gemDelta = 0L;
        double miningCoinsDelta = 0.0;
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        BazaarPriceService bazaar = BazaarPriceService.getInstance();

        HoverEvent hover = root.getStyle().getHoverEvent();
        if (hover instanceof HoverEvent.ShowText showText) {
            String hoverStr = ChatFormatting.stripFormatting(showText.value().getString());
            if (hoverStr != null) {
                for (String line : hoverStr.split("\n")) {
                    Matcher gm = SACK_CHAT_DELTA_PATTERN.matcher(line);
                    if (gm.find()) {
                        long count = parseSignedLong(gm.group(1));
                        String tier = gm.group(2);
                        String gemType = gm.group(3).toLowerCase(Locale.ROOT);
                        if (GEMSTONE_TYPES.contains(gemType)) {
                            gemDelta += count * tierMultiplier(tier);
                        }
                        continue;
                    }

                    if (cfg.isIncludeMiningSackProfit()) {
                        Matcher rm = SACK_RESOURCE_DELTA_PATTERN.matcher(line);
                        if (rm.find()) {
                            long count = parseSignedLong(rm.group(1));
                            if (count > 0L) {
                                String itemKey = rm.group(2).toLowerCase(Locale.ROOT).trim();
                                String productId = MINING_SACK_PRODUCTS.get(itemKey);
                                if (productId != null) {
                                    double unitPrice = bazaar.getProductPrice(productId, 0.0);
                                    if (unitPrice > 0.0) {
                                        miningCoinsDelta += count * unitPrice;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        for (Component sibling : root.getSiblings()) {
            SackDeltaResult sub = parseSacksHoverDelta(sibling);
            gemDelta += sub.gemstoneRoughDelta();
            miningCoinsDelta += sub.miningCoinsDelta();
        }
        return new SackDeltaResult(gemDelta, miningCoinsDelta);
    }

    private record SackDeltaResult(long gemstoneRoughDelta, double miningCoinsDelta) {
    }

    public synchronized void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        this.lastPlayerYaw = client.player.getYRot();
        this.lobbyDay = client.level.getGameTime() / 24_000L;

        if (!this.activeAlertBanner.isEmpty() && now >= this.activeAlertExpiresAtMs) {
            this.activeAlertBanner = "";
            this.revision++;
        }

        if (this.abilityReadyTimestampMs > 0L) {
            long remainingSec = Math.max(0L, (this.abilityReadyTimestampMs - now + 999L) / 1_000L);
            if (remainingSec != lastAbilityTickSecond) {
                lastAbilityTickSecond = remainingSec;
                if (remainingSec == 0L) {
                    this.abilityReadyTimestampMs = 0L;
                    this.abilityUsedTimestampMs = 0L;
                    this.abilityStatus = "Ready";
                    if (MiningTrackerConfig.getInstance().isAbilityReadySound()) {
                        playUiPingSound(1.0F);
                    }
                }
                this.revision++;
            }
        }

        // Incremental chunk scan with strict 1.5ms/tick time cap & rare-block palette filter
        scanCrystalHollowsChunks(client);

        if (now - lastPollTimestampMs < POLL_INTERVAL_MS) {
            return;
        }
        lastPollTimestampMs = now;

        long prevHash = computeStateHash();
        this.sawColdInPoll = false;

        parseTabList(client);
        parseScoreboard(client.level);
        handleAreaTransition(client);
        parseHeldItemLore(client.player.getMainHandItem());
        scanOpenGemstoneSack(client);
        scanMineshaftCorpses(client);
        scanCrystalHollowsEntitiesAndArea(client);
        updateColdDefaultAndAlarm(now);
        updateColdFreezeTimer(now);

        if (computeStateHash() != prevHash) {
            revision++;
        }
    }

    public synchronized boolean isCurrentlyInCrystalHollows() {
        return isInCrystalHollowsArea(this.areaName) || isInCrystalHollowsArea(this.scoreboardSubArea);
    }

    public static boolean isInCrystalHollowsArea(String area) {
        if (area == null || area.isEmpty()) {
            return false;
        }
        String lower = area.toLowerCase(Locale.ROOT);
        return lower.contains("crystal")
                || lower.contains("nucleus")
                || lower.contains("jungle")
                || lower.contains("mithril deposits")
                || lower.contains("goblin")
                || lower.contains("precursor")
                || lower.contains("magma fields")
                || lower.contains("mines of divan")
                || lower.contains("fairy grotto")
                || lower.contains("khazad")
                || lower.contains("dragon's lair");
    }

    private void scanCrystalHollowsEntitiesAndArea(Minecraft client) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (!cfg.isMapShowStructureFinder() || client.level == null || client.player == null) {
            return;
        }
        if (!isCurrentlyInCrystalHollows()) {
            return;
        }

        MiningRouteManager routeMgr = MiningRouteManager.getInstance();
        routeMgr.addStructureMarker(new BlockPos(513, 106, 513), "Nucleus", 0xFFA855F7, true, true, false);

        String combinedArea = (this.areaName + " " + this.scoreboardSubArea).toLowerCase(Locale.ROOT);
        BlockPos playerPos = client.player.blockPosition();
        if (combinedArea.contains("fairy grotto")) routeMgr.addStructureMarker(playerPos, "Fairy Grotto", 0xFFEC4899, true, false, false);
        else if (combinedArea.contains("mines of divan")) routeMgr.addStructureMarker(playerPos, "Mines of Divan", 0xFFFACC15, true, true, true);
        else if (combinedArea.contains("jungle temple")) routeMgr.addStructureMarker(playerPos, "Jungle Temple", 0xFF22C55E, true, true, true);
        else if (combinedArea.contains("goblin queen")) routeMgr.addStructureMarker(playerPos, "Goblin Queen", 0xFFF97316, true, true, true);
        else if (combinedArea.contains("king yolkar")) routeMgr.addStructureMarker(playerPos, "King Yolkar", 0xFFFEF08A, true, true, true);
        else if (combinedArea.contains("precursor city")) routeMgr.addStructureMarker(playerPos, "Precursor City", 0xFF60A5FA, true, true, true);
        else if (combinedArea.contains("khazad")) routeMgr.addStructureMarker(playerPos, "Bal", 0xFFFB7185, true, true, true);

        int radiusChunks = cfg.getMapScanRadiusChunks();
        double maxEntityDistSq = Math.pow(radiusChunks * 16.0 + 16.0, 2);

        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity.distanceToSqr(client.player) > maxEntityDistSq) {
                continue;
            }
            BlockPos pos = entity.blockPosition();
            if (pos.getX() < 202 || pos.getX() > 823 || pos.getZ() < 202 || pos.getZ() > 823) {
                continue;
            }

            // Detect Bal boss directly by giant MagmaCube bounding box (works even without custom name!)
            if (pos.getY() < 78
                    && entity.getBbWidth() >= 3.5F
                    && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals("magma_cube")) {
                routeMgr.addStructureMarker(pos, "Bal", 0xFFFB7185, true, true, true);
                continue;
            }

            if (!entity.hasCustomName()) {
                continue;
            }
            String name = ChatFormatting.stripFormatting(entity.getCustomName().getString());
            if (name == null || name.isBlank()) {
                continue;
            }
            String lower = name.toLowerCase(Locale.ROOT).trim();
            if (lower.contains("king yolkar")) {
                routeMgr.addStructureMarker(pos, "King Yolkar", 0xFFFEF08A, true, true, true);
            } else if (lower.contains("goblin queen")) {
                routeMgr.addStructureMarker(pos, "Goblin Queen", 0xFFF97316, true, true, true);
            } else if (lower.contains("professor robot")) {
                routeMgr.addStructureMarker(pos, "Precursor City", 0xFF60A5FA, true, true, true);
            } else if (lower.contains("keeper of")) {
                routeMgr.addStructureMarker(pos, "Mines of Divan", 0xFFFACC15, true, true, true);
            } else if (lower.contains("corleone")) {
                routeMgr.addStructureMarker(pos, "Corleone", 0xFFEF4444, true, true, true);
            } else if (lower.contains("key guardian")) {
                routeMgr.addStructureMarker(pos, "Key Guardian", 0xFFF59E0B, true, false, false);
            } else if (lower.contains("kalhuiki") || lower.contains("odawa")) {
                routeMgr.addStructureMarker(pos, "Jungle Temple", 0xFF22C55E, true, true, true);
            } else if ((lower.equals("bal") || lower.contains("] bal") || lower.contains("bal ") || lower.contains("khazad")) && pos.getY() < 78) {
                routeMgr.addStructureMarker(pos, "Bal", 0xFFFB7185, true, true, true);
            } else if (lower.contains("xalx")) {
                routeMgr.addStructureMarker(pos, "Xalx", 0xFFA78BFA, true, true, true);
            }
        }
    }

    private void scanCrystalHollowsChunks(Minecraft client) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (!cfg.isMapShowStructureFinder() || client.level == null || client.player == null) {
            return;
        }
        if (!isCurrentlyInCrystalHollows()) {
            return;
        }

        MiningRouteManager routeMgr = MiningRouteManager.getInstance();
        int radiusChunks = cfg.getMapScanRadiusChunks();
        BlockPos playerPos = client.player.blockPosition();
        int pcx = playerPos.getX() >> 4;
        int pcz = playerPos.getZ() >> 4;
        int chunksScannedThisTick = 0;
        long startNs = System.nanoTime();

        for (int r = 0; r <= radiusChunks && chunksScannedThisTick < 10; r++) {
            for (int dx = -r; dx <= r && chunksScannedThisTick < 10; dx++) {
                for (int dz = -r; dz <= r && chunksScannedThisTick < 10; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    if (System.nanoTime() - startNs > 1_500_000L) {
                        return;
                    }
                    int cx = pcx + dx;
                    int cz = pcz + dz;
                    int worldCenterX = cx * 16 + 8;
                    int worldCenterZ = cz * 16 + 8;
                    if (worldCenterX < 202 || worldCenterX > 823 || worldCenterZ < 202 || worldCenterZ > 823) {
                        continue;
                    }
                    long key = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
                    if (scannedChChunks.contains(key)) {
                        continue;
                    }
                    if (!client.level.getChunkSource().hasChunk(cx, cz)) {
                        continue;
                    }
                    LevelChunk chunk = client.level.getChunk(cx, cz);
                    scannedChChunks.add(key);
                    chunksScannedThisTick++;
                    inspectCrystalChunk(client.level, chunk, cx, cz, routeMgr);
                }
            }
        }
    }

    private static volatile Block bMagentaGlass, bMagentaPane, bPinkGlass, bPinkPane, bOrangeGlass;
    private static volatile Block bPurpleTerra, bCyanTerra, bLightBlueTerra, bGreenTerra, bLimeTerra, bRedTerra;
    private static volatile Block bRedWool, bRedCarpet, bYellowWool;
    private static volatile Block bEmerald, bSlime, bTripwireHook, bStonePlate;
    private static volatile Block bNetherBricks, bNetherFence, bQuartzBlock, bQuartzPillar, bChiseledQuartz;
    private static volatile Set<Block> chCandidateBlocks;

    private static Block resolveBlock(String path) {
        Block b = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(path));
        return (b == null || b == Blocks.AIR) ? null : b;
    }

    private static void addIfValid(Set<Block> set, Block b) {
        if (b != null && b != Blocks.AIR) {
            set.add(b);
        }
    }

    private static void ensureChBlocksResolved() {
        if (chCandidateBlocks != null) {
            return;
        }
        bMagentaGlass = resolveBlock("magenta_stained_glass");
        bMagentaPane = resolveBlock("magenta_stained_glass_pane");
        bPinkGlass = resolveBlock("pink_stained_glass");
        bPinkPane = resolveBlock("pink_stained_glass_pane");
        bOrangeGlass = resolveBlock("orange_stained_glass");
        bPurpleTerra = resolveBlock("purple_terracotta");
        bCyanTerra = resolveBlock("cyan_terracotta");
        bLightBlueTerra = resolveBlock("light_blue_terracotta");
        bGreenTerra = resolveBlock("green_terracotta");
        bLimeTerra = resolveBlock("lime_terracotta");
        bRedTerra = resolveBlock("red_terracotta");
        bRedWool = resolveBlock("red_wool");
        bRedCarpet = resolveBlock("red_carpet");
        bYellowWool = resolveBlock("yellow_wool");
        bEmerald = resolveBlock("emerald_block");
        bSlime = resolveBlock("slime_block");
        bTripwireHook = resolveBlock("tripwire_hook");
        bStonePlate = resolveBlock("stone_pressure_plate");
        bNetherBricks = resolveBlock("nether_bricks");
        bNetherFence = resolveBlock("nether_brick_fence");
        bQuartzBlock = resolveBlock("quartz_block");
        bQuartzPillar = resolveBlock("quartz_pillar");
        bChiseledQuartz = resolveBlock("chiseled_quartz_block");

        Set<Block> set = new HashSet<>();
        addIfValid(set, bMagentaGlass);
        addIfValid(set, bMagentaPane);
        addIfValid(set, bPinkGlass);
        addIfValid(set, bPinkPane);
        addIfValid(set, bOrangeGlass);
        addIfValid(set, bPurpleTerra);
        addIfValid(set, bCyanTerra);
        addIfValid(set, bLightBlueTerra);
        addIfValid(set, bGreenTerra);
        addIfValid(set, bLimeTerra);
        addIfValid(set, bRedTerra);
        addIfValid(set, bRedWool);
        addIfValid(set, bRedCarpet);
        addIfValid(set, bYellowWool);
        addIfValid(set, bEmerald);
        addIfValid(set, bSlime);
        addIfValid(set, bTripwireHook);
        addIfValid(set, bStonePlate);
        addIfValid(set, bNetherBricks);
        addIfValid(set, bNetherFence);
        addIfValid(set, bQuartzBlock);
        addIfValid(set, bQuartzPillar);
        addIfValid(set, bChiseledQuartz);
        addIfValid(set, Blocks.GOLD_BLOCK);
        addIfValid(set, Blocks.STICKY_PISTON);
        addIfValid(set, Blocks.DISPENSER);
        addIfValid(set, Blocks.SEA_LANTERN);
        chCandidateBlocks = Set.copyOf(set);
    }

    private static void inspectCrystalChunk(
            ClientLevel level,
            LevelChunk chunk,
            int cx,
            int cz,
            MiningRouteManager routeMgr
    ) {
        ensureChBlocksResolved();
        final Set<Block> candidates = chCandidateBlocks;
        if (candidates.isEmpty()) {
            return;
        }

        int grottoGlass = 0;
        int goldBlocks = 0;
        int emeraldBlocks = 0;
        int slimeBlocks = 0;
        int stickyPistons = 0;
        int dispensers = 0;
        int tripwireHooks = 0;
        int pressurePlates = 0;
        int purpleTerra = 0;
        int seaLanterns = 0;
        int cyanOrBlueTerra = 0;
        int redWoolOrCarpet = 0;
        int yellowWool = 0;
        int redTerra = 0;
        int greenOrLimeTerra = 0;
        int orangeGlass = 0;
        int lowNetherBricks = 0;
        int lowNetherFence = 0;
        int lowQuartz = 0;

        int sumGrottoY = 0;
        int sumGoldY = 0;
        int sumTempleY = 0;
        int sumCityY = 0;
        int sumKingY = 0;
        int sumQueenY = 0;
        int sumBalY = 0;

        LevelChunkSection[] sections = chunk.getSections();
        for (int s = 0; s < sections.length; s++) {
            LevelChunkSection section = sections[s];
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            int baseY = level.getSectionYFromSectionIndex(s) * 16;
            if (baseY + 15 < 31 || baseY > 188) {
                continue;
            }
            if (!section.maybeHas(bs -> candidates.contains(bs.getBlock()))) {
                continue;
            }

            for (int y = 0; y < 16; y++) {
                int wy = baseY + y;
                if (wy < 31 || wy > 188) continue;
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        Block b = section.getBlockState(x, y, z).getBlock();
                        if (b == bMagentaGlass || b == bMagentaPane || b == bPinkGlass || b == bPinkPane) {
                            grottoGlass++;
                            sumGrottoY += wy;
                        } else if (b == Blocks.GOLD_BLOCK) {
                            goldBlocks++;
                            sumGoldY += wy;
                            sumKingY += wy;
                        } else if (b == bEmerald) {
                            emeraldBlocks++;
                        } else if (b == bSlime) {
                            slimeBlocks++;
                            sumQueenY += wy;
                        } else if (b == Blocks.STICKY_PISTON) {
                            stickyPistons++;
                            sumTempleY += wy;
                        } else if (b == Blocks.DISPENSER) {
                            dispensers++;
                            sumTempleY += wy;
                        } else if (b == bTripwireHook) {
                            tripwireHooks++;
                            sumTempleY += wy;
                        } else if (b == bStonePlate) {
                            pressurePlates++;
                            sumTempleY += wy;
                        } else if (b == bPurpleTerra) {
                            purpleTerra++;
                            sumTempleY += wy;
                        } else if (b == Blocks.SEA_LANTERN) {
                            seaLanterns++;
                            sumCityY += wy;
                        } else if (b == bCyanTerra || b == bLightBlueTerra) {
                            cyanOrBlueTerra++;
                            sumCityY += wy;
                        } else if (b == bRedWool || b == bRedCarpet) {
                            redWoolOrCarpet++;
                            sumKingY += wy;
                        } else if (b == bYellowWool) {
                            yellowWool++;
                            sumKingY += wy;
                        } else if (b == bRedTerra) {
                            redTerra++;
                            sumKingY += wy;
                        } else if (b == bGreenTerra || b == bLimeTerra) {
                            greenOrLimeTerra++;
                            sumQueenY += wy;
                        } else if (b == bOrangeGlass) {
                            orangeGlass++;
                            sumQueenY += wy;
                        } else if (wy <= 75 && b == bNetherBricks) {
                            lowNetherBricks++;
                            sumBalY += wy;
                        } else if (wy <= 75 && b == bNetherFence) {
                            lowNetherFence++;
                            sumBalY += wy;
                        } else if (wy <= 75 && (b == bQuartzBlock || b == bQuartzPillar || b == bChiseledQuartz)) {
                            lowQuartz++;
                            sumBalY += wy;
                        }
                    }
                }
            }
        }

        int wx = cx * 16 + 8;
        int wz = cz * 16 + 8;
        boolean outsideNucleus = Math.abs(wx - 513) > 70 || Math.abs(wz - 513) > 70;

        // Fairy Grotto (anywhere outside Nucleus, 80-block dedup)
        if (grottoGlass >= 16 && outsideNucleus) {
            routeMgr.addStructureMarker(new BlockPos(wx, sumGrottoY / grottoGlass, wz), "Fairy Grotto", 0xFFEC4899, true, false, false);
        }
        // Mines of Divan (NE Mithril Deposits)
        if (wx >= 513 && wz < 513 && goldBlocks >= 36 && outsideNucleus) {
            routeMgr.addStructureMarker(new BlockPos(wx, sumGoldY / goldBlocks, wz), "Mines of Divan", 0xFFFACC15, true, true, false);
        }
        // Jungle Temple (NW Jungle, trap blocks / purple terracotta / emerald altar - zero NPC dependency)
        if (wx < 513 && wz < 513 && outsideNucleus && (stickyPistons >= 1
                || dispensers >= 1
                || tripwireHooks >= 2
                || pressurePlates >= 2
                || purpleTerra >= 2
                || emeraldBlocks >= 2)) {
            int denom = Math.max(1, stickyPistons + dispensers + tripwireHooks + pressurePlates + purpleTerra);
            int ty = sumTempleY > 0 ? (sumTempleY / denom) : 110;
            routeMgr.addStructureMarker(new BlockPos(wx, ty, wz), "Jungle Temple", 0xFF22C55E, true, true, false);
        }
        // Precursor City (SE Precursor Remnants, sea lantern + cyan/light-blue terracotta - zero NPC dependency)
        if (wx >= 513 && wz >= 513 && outsideNucleus && (seaLanterns >= 3
                || (seaLanterns >= 2 && cyanOrBlueTerra >= 10)
                || cyanOrBlueTerra >= 28)) {
            int denom = Math.max(1, seaLanterns + cyanOrBlueTerra);
            routeMgr.addStructureMarker(new BlockPos(wx, sumCityY / denom, wz), "Precursor City", 0xFF60A5FA, true, true, false);
        }
        // King Yolkar / Goblin King (SW Goblin Holdout, red/yellow camp tents + gold/terracotta)
        if (wx < 513 && wz >= 513 && outsideNucleus && ((redWoolOrCarpet >= 4 && (goldBlocks >= 1 || yellowWool >= 2))
                || (redTerra >= 8 && goldBlocks >= 2))) {
            int denom = Math.max(1, goldBlocks + redWoolOrCarpet + yellowWool + redTerra);
            routeMgr.addStructureMarker(new BlockPos(wx, sumKingY / denom, wz), "King Yolkar", 0xFFFEF08A, true, true, false);
        }
        // Goblin Queen's Den (SW Goblin Holdout, slime pools / green-lime clay / amber glass)
        if (wx < 513 && wz >= 513 && outsideNucleus && (slimeBlocks >= 2
                || greenOrLimeTerra >= 12
                || (orangeGlass >= 4 && slimeBlocks >= 1))) {
            int denom = Math.max(1, slimeBlocks + greenOrLimeTerra + orangeGlass);
            routeMgr.addStructureMarker(new BlockPos(wx, sumQueenY / denom, wz), "Goblin Queen", 0xFFF97316, true, true, false);
        }
        // Khazad-dum / Bal (Magma Fields Y <= 75, Nether Bricks or Dwarven Quartz pillars)
        if (outsideNucleus && ((lowNetherBricks >= 14 && (lowNetherFence >= 2 || lowQuartz >= 4))
                || lowNetherBricks >= 28
                || lowQuartz >= 14)) {
            int denom = Math.max(1, lowNetherBricks + lowNetherFence + lowQuartz);
            routeMgr.addStructureMarker(new BlockPos(wx, sumBalY / denom, wz), "Bal", 0xFFFB7185, true, true, false);
        }
    }

    private void handleAreaTransition(Minecraft client) {
        String current = this.areaName == null ? "" : this.areaName.trim();
        if (current.isEmpty() || current.equals(this.lastAreaName)) {
            if (current.toLowerCase(Locale.ROOT).contains("mineshaft") && client.player != null) {
                MiningRouteManager.getInstance().setMineshaftExitIfUnset(client.player.blockPosition());
            }
            return;
        }
        String prevLower = this.lastAreaName.toLowerCase(Locale.ROOT);
        String currLower = current.toLowerCase(Locale.ROOT);
        this.lastAreaName = current;

        if (currLower.contains("mineshaft") || prevLower.contains("mineshaft")) {
            MiningRouteManager.getInstance().clearLobbyMarkers();
            this.coldAlarmTriggered = false;
            if (currLower.contains("mineshaft") && client.player != null) {
                MiningRouteManager.getInstance().setMineshaftExitIfUnset(client.player.blockPosition());
            }
        }
    }

    private void scanMineshaftCorpses(Minecraft client) {
        if (!MiningTrackerConfig.getInstance().isMineshaftCorpseFinder()
                || client.level == null
                || client.player == null) {
            return;
        }
        String areaLower = this.areaName.toLowerCase(Locale.ROOT);
        if (!areaLower.contains("mineshaft")) {
            return;
        }
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) {
                continue;
            }
            if (stand.hasCustomName() || stand.isInvisible()) {
                continue;
            }
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (head.isEmpty()) {
                continue;
            }
            MiningRouteManager.CorpseKind kind = detectCorpseKind(head);
            if (kind != null && (client.player.hasLineOfSight(stand) || stand.distanceToSqr(client.player) <= 1024.0)) {
                MiningRouteManager.getInstance().registerCorpse(stand.blockPosition().above(), kind);
            }
        }
    }

    private static MiningRouteManager.CorpseKind detectCorpseKind(ItemStack head) {
        CustomData customData = head.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            String id = tag.getString("id").orElse("");
            if (id.isEmpty()) {
                id = tag.getCompoundOrEmpty("ExtraAttributes").getString("id").orElse("");
            }
            switch (id) {
                case "LAPIS_ARMOR_HELMET" -> { return MiningRouteManager.CorpseKind.LAPIS; }
                case "ARMOR_OF_YOG_HELMET" -> { return MiningRouteManager.CorpseKind.UMBER; }
                case "MINERAL_HELMET" -> { return MiningRouteManager.CorpseKind.TUNGSTEN; }
                case "VANGUARD_HELMET" -> { return MiningRouteManager.CorpseKind.VANGUARD; }
                default -> {}
            }
        }
        String name = ChatFormatting.stripFormatting(head.getHoverName().getString());
        if (name != null) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("lapis")) return MiningRouteManager.CorpseKind.LAPIS;
            if (lower.contains("yog") || lower.contains("umber")) return MiningRouteManager.CorpseKind.UMBER;
            if (lower.contains("mineral") || lower.contains("tungsten")) return MiningRouteManager.CorpseKind.TUNGSTEN;
            if (lower.contains("vanguard")) return MiningRouteManager.CorpseKind.VANGUARD;
        }
        return null;
    }

    private void updateColdDefaultAndAlarm(long now) {
        String areaLower = this.areaName.toLowerCase(Locale.ROOT);
        boolean inColdArea = areaLower.contains("glacite")
                || areaLower.contains("mineshaft")
                || areaLower.contains("base camp");
        if (!this.sawColdInPoll) {
            if (inColdArea) {
                if (Double.isNaN(this.cold)) {
                    this.cold = 0.0;
                }
            } else {
                this.cold = Double.NaN;
                this.coldAlarmTriggered = false;
            }
        }
        if (Double.isNaN(this.cold)) {
            return;
        }
        int threshold = MiningTrackerConfig.getInstance().getHighColdThreshold();
        double absCold = Math.abs(this.cold);
        if (threshold > 0 && absCold >= threshold) {
            if (!this.coldAlarmTriggered) {
                this.coldAlarmTriggered = true;
                triggerAlert("HIGH COLD: -" + Math.round(absCold) + "❄!", 0.75F);
            }
        } else if (absCold < Math.max(0, threshold - 10)) {
            this.coldAlarmTriggered = false;
        }
    }

    private void updateColdFreezeTimer(long now) {
        if (Double.isNaN(this.cold)) {
            this.coldSampleValue = Double.NaN;
            this.coldSampleTimestampMs = 0L;
            this.coldFreezeSecondsRemaining = -1L;
            return;
        }

        double absCold = Math.abs(this.cold);
        if (absCold >= 100.0) {
            this.coldFreezeSecondsRemaining = 0L;
            return;
        }
        if (Double.isNaN(this.coldSampleValue) || absCold < this.coldSampleValue) {
            this.coldSampleValue = absCold;
            this.coldSampleTimestampMs = now;
            this.coldFreezeSecondsRemaining = -1L;
            return;
        }

        long dtMs = now - this.coldSampleTimestampMs;
        double dCold = absCold - this.coldSampleValue;
        if (dtMs >= 4_000L && dCold >= 0.5) {
            double ratePerSec = dCold / (dtMs / 1_000.0);
            if (ratePerSec > 0.01) {
                this.coldFreezeSecondsRemaining = Math.round((100.0 - absCold) / ratePerSec);
            }
            if (dtMs >= 12_000L) {
                this.coldSampleValue = absCold;
                this.coldSampleTimestampMs = now;
            }
        }
    }

    private void scanOpenGemstoneSack(Minecraft client) {
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> containerScreen) || client.player == null) {
            return;
        }
        String title = ChatFormatting.stripFormatting(containerScreen.getTitle().getString());
        if (title == null || !title.toLowerCase(Locale.ROOT).contains("gemstone sack")) {
            return;
        }

        long totalRough = 0L;
        int matchedGemstoneSlots = 0;

        for (Slot slot : containerScreen.getMenu().slots) {
            if (slot.container == client.player.getInventory() || !slot.hasItem()) {
                continue;
            }
            ItemStack stack = slot.getItem();
            String itemName = ChatFormatting.stripFormatting(stack.getHoverName().getString());
            if (itemName == null || !isGemstoneSackItemName(itemName)) {
                continue;
            }

            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore == null) {
                continue;
            }

            long storedExplicit = -1L;
            long tieredSum = 0L;
            boolean sawTierLine = false;

            for (Component lineComp : lore.lines()) {
                String line = ChatFormatting.stripFormatting(lineComp.getString());
                if (line == null || line.isBlank()) {
                    continue;
                }

                Matcher storedMatcher = SACK_STORED_PATTERN.matcher(line);
                if (storedMatcher.find()) {
                    storedExplicit = parseUnsignedLong(storedMatcher.group(1));
                }

                Matcher tierMatcher = SACK_TIER_PATTERN.matcher(line);
                if (tierMatcher.find()) {
                    sawTierLine = true;
                    long amount = parseUnsignedLong(tierMatcher.group(2));
                    if (amount > 0) {
                        tieredSum += amount * tierMultiplier(tierMatcher.group(1));
                    }
                }
            }

            if (storedExplicit >= 0L) {
                totalRough += storedExplicit;
                matchedGemstoneSlots++;
            } else if (sawTierLine) {
                totalRough += tieredSum;
                matchedGemstoneSlots++;
            }
        }

        if (matchedGemstoneSlots > 0) {
            MiningTrackerManager.getInstance().syncSackGemstones(totalRough);
        }
    }

    private static boolean isGemstoneSackItemName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.contains("gemstone")) {
            return false;
        }
        for (String gem : GEMSTONE_TYPES) {
            if (lower.contains(gem)) {
                return true;
            }
        }
        return false;
    }

    private void parseTabList(Minecraft client) {
        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            return;
        }

        boolean inCommissionsSection = false;
        boolean expectingAbilitySubline = false;
        List<String> parsedCommissions = new ArrayList<>();

        for (PlayerInfo entry : connection.getOnlinePlayers()) {
            Component display = entry.getTabListDisplayName();
            if (display == null) {
                continue;
            }
            String rawLine = ChatFormatting.stripFormatting(display.getString());
            if (rawLine == null || rawLine.isBlank()) {
                continue;
            }
            boolean isIndented = rawLine.startsWith(" ");
            String line = rawLine.trim();

            if (!isIndented) {
                inCommissionsSection = line.equalsIgnoreCase("Commissions:") || line.equalsIgnoreCase("Commissions");
                expectingAbilitySubline = line.equalsIgnoreCase("Pickaxe Ability:") || line.equalsIgnoreCase("Pickaxe Ability");
            } else {
                if (inCommissionsSection) {
                    Matcher commMatcher = COMMISSION_PATTERN.matcher(line);
                    if (commMatcher.matches()) {
                        parsedCommissions.add(commMatcher.group(1).trim() + ": " + commMatcher.group(2).trim());
                    }
                    continue;
                }
                if (expectingAbilitySubline) {
                    Matcher sub = ABILITY_SUBLINE_PATTERN.matcher(line);
                    if (sub.matches()) {
                        String namePart = sub.group(1).trim();
                        String statusPart = sub.group(2) != null ? sub.group(2) : sub.group(3);
                        applyTabAbility(namePart, statusPart);
                        expectingAbilitySubline = false;
                        continue;
                    }
                }
            }

            Matcher areaMatcher = AREA_PATTERN.matcher(line);
            if (areaMatcher.matches()) {
                this.areaName = areaMatcher.group(1).trim();
            }

            double speed = matchDouble(MINING_SPEED_PATTERN, line);
            if (speed >= 0) this.miningSpeed = speed;

            double fortune = matchDouble(MINING_FORTUNE_PATTERN, line);
            if (fortune >= 0) this.miningFortune = fortune;

            double oreF = matchDouble(ORE_FORTUNE_PATTERN, line);
            if (oreF >= 0) this.oreFortune = oreF;

            double blockF = matchDouble(BLOCK_FORTUNE_PATTERN, line);
            if (blockF >= 0) this.blockFortune = blockF;

            double gemF = matchDouble(GEMSTONE_FORTUNE_PATTERN, line);
            if (gemF >= 0) this.gemstoneFortune = gemF;

            double dwarvenF = matchDouble(DWARVEN_FORTUNE_PATTERN, line);
            if (dwarvenF >= 0) this.dwarvenMetalFortune = dwarvenF;

            double prist = matchDouble(PRISTINE_PATTERN, line);
            if (prist >= 0) this.pristine = prist;

            double spread = matchDouble(MINING_SPREAD_PATTERN, line);
            if (spread >= 0) this.miningSpread = spread;

            double gemSpread = matchDouble(GEMSTONE_SPREAD_PATTERN, line);
            if (gemSpread >= 0) this.gemstoneSpread = gemSpread;

            long mithril = matchLong(MITHRIL_POWDER_PATTERN, line);
            if (mithril >= 0) {
                this.mithrilPowder = mithril;
                if (this.initialMithrilPowder < 0) this.initialMithrilPowder = mithril;
            }

            long gemstone = matchLong(GEMSTONE_POWDER_PATTERN, line);
            if (gemstone >= 0) {
                this.gemstonePowder = gemstone;
                if (this.initialGemstonePowder < 0) this.initialGemstonePowder = gemstone;
            }

            long glacite = matchLong(GLACITE_POWDER_PATTERN, line);
            if (glacite >= 0) {
                this.glacitePowder = glacite;
                if (this.initialGlacitePowder < 0) this.initialGlacitePowder = glacite;
            }

            Matcher coldMatcher = COLD_PATTERN.matcher(line);
            if (coldMatcher.find()) {
                double parsedCold = parseDoubleSafe(coldMatcher.group(1), Double.NaN);
                if (!Double.isNaN(parsedCold)) {
                    this.cold = -Math.abs(parsedCold);
                    this.sawColdInPoll = true;
                }
            }

            Matcher abilityMatcher = ABILITY_TAB_PATTERN.matcher(line);
            if (abilityMatcher.find()) {
                String name = abilityMatcher.group(1).trim();
                String status = abilityMatcher.group(2) != null ? abilityMatcher.group(2) : abilityMatcher.group(3);
                if (!name.isEmpty()) {
                    applyTabAbility(name, status);
                }
            }
        }

        if (!parsedCommissions.isEmpty()) {
            this.activeCommissions.clear();
            this.activeCommissions.addAll(parsedCommissions);
        }
    }

    private void applyTabAbility(String name, String status) {
        if (!name.isEmpty() && !name.equalsIgnoreCase("None")) {
            this.abilityName = name;
        }
        if (status == null || status.isBlank()) {
            return;
        }
        String trimmed = status.trim();
        long now = System.currentTimeMillis();
        if (trimmed.equalsIgnoreCase("Available") || trimmed.equalsIgnoreCase("Ready")) {
            if (this.abilityReadyTimestampMs == 0L || now > this.abilityReadyTimestampMs - 3_000L) {
                this.abilityStatus = "Ready";
                this.abilityReadyTimestampMs = 0L;
                this.abilityUsedTimestampMs = 0L;
            }
        } else if (trimmed.endsWith("s")) {
            try {
                long sec = Long.parseLong(trimmed.substring(0, trimmed.length() - 1));
                this.abilityReadyTimestampMs = now + sec * 1_000L;
                this.abilityStatus = "Cooldown";
                calibrateAbilityCooldownFromServer(now, sec);
            } catch (NumberFormatException ignored) {
                this.abilityStatus = trimmed;
            }
        } else {
            this.abilityStatus = trimmed;
        }
    }

    private void parseScoreboard(ClientLevel level) {
        Scoreboard scoreboard = level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) {
            return;
        }

        Set<String> lines = new LinkedHashSet<>();
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
            if (entry.display() != null) {
                String disp = ChatFormatting.stripFormatting(entry.display().getString());
                if (disp != null && !disp.isBlank()) {
                    lines.add(disp);
                }
            }
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            if (team != null) {
                String affixed = ChatFormatting.stripFormatting(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());
                if (affixed != null && !affixed.isBlank()) {
                    lines.add(affixed);
                }
                String full = ChatFormatting.stripFormatting(team.getPlayerPrefix().getString() + entry.owner() + team.getPlayerSuffix().getString());
                if (full != null && !full.isBlank()) {
                    lines.add(full);
                }
            } else {
                String ownerStr = ChatFormatting.stripFormatting(entry.owner());
                if (ownerStr != null && !ownerStr.isBlank()) {
                    lines.add(ownerStr);
                }
            }
        }
        for (ScoreHolder holder : scoreboard.getTrackedPlayers()) {
            if (!scoreboard.listPlayerScores(holder).containsKey(objective)) {
                continue;
            }
            PlayerTeam team = scoreboard.getPlayersTeam(holder.getScoreboardName());
            String rawLine = team != null
                    ? team.getPlayerPrefix().getString() + holder.getScoreboardName() + team.getPlayerSuffix().getString()
                    : holder.getScoreboardName();
            String stripped = ChatFormatting.stripFormatting(rawLine);
            if (stripped != null && !stripped.isBlank()) {
                lines.add(stripped);
            }
        }

        boolean foundHeat = false;
        String foundEvent = "";
        String foundWind = "";
        String foundSubArea = "";

        for (String line : lines) {
            if (line.contains("⏣")) {
                int idx = line.indexOf('⏣');
                String loc = line.substring(idx + 1).trim();
                if (!loc.isEmpty()) {
                    foundSubArea = loc;
                }
            }
            Matcher heatMatcher = HEAT_PATTERN.matcher(line);
            if (heatMatcher.find()) {
                double parsedHeat = parseDoubleSafe(heatMatcher.group(1), Double.NaN);
                if (!Double.isNaN(parsedHeat)) {
                    this.heat = parsedHeat;
                    foundHeat = true;
                }
            }

            Matcher coldMatcher = COLD_PATTERN.matcher(line);
            if (coldMatcher.find()) {
                double parsedCold = parseDoubleSafe(coldMatcher.group(1), Double.NaN);
                if (!Double.isNaN(parsedCold)) {
                    this.cold = -Math.abs(parsedCold);
                    this.sawColdInPoll = true;
                }
            }

            Matcher windMatcher = WIND_DIR_PATTERN.matcher(line);
            if (windMatcher.find()) {
                foundWind = normalizeCardinal(windMatcher.group(1));
            }

            if (line.contains("2x Powder")) {
                foundEvent = "2x Powder";
            } else if (line.contains("Gone with the Wind")) {
                foundEvent = line.trim();
            } else if (line.contains("Better Together")) {
                foundEvent = "Better Together";
            } else if (line.contains("Goblin Raid")) {
                foundEvent = "Goblin Raid";
            } else if (line.contains("Raffle")) {
                foundEvent = "Raffle";
            }
        }

        if (!foundSubArea.isEmpty()) {
            this.scoreboardSubArea = foundSubArea;
        }
        if (!foundHeat) {
            this.heat = Double.NaN;
        }
        this.windDirection = foundWind;

        if (!foundEvent.isEmpty()) {
            boolean wasDouble = this.doublePowderActive;
            this.doublePowderActive = foundEvent.equals("2x Powder");
            if (!wasDouble && this.doublePowderActive && MiningTrackerConfig.getInstance().isEvent2xPowderAlert()) {
                triggerAlert("2X POWDER ACTIVE!", 1.25F);
            }
            this.lobbyEvent = foundEvent;
        } else if (!this.doublePowderActive) {
            this.lobbyEvent = "";
        }
    }

    private static String normalizeCardinal(String raw) {
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "NORTH", "N" -> "N";
            case "SOUTH", "S" -> "S";
            case "EAST", "E" -> "E";
            case "WEST", "W" -> "W";
            case "NE" -> "NE";
            case "NW" -> "NW";
            case "SE" -> "SE";
            case "SW" -> "SW";
            default -> raw.trim().toUpperCase(Locale.ROOT);
        };
    }

    public static boolean isFacingDirection(double yawDeg, String cardinal) {
        if (cardinal == null || cardinal.isEmpty()) return false;
        double normYaw = ((yawDeg % 360.0) + 360.0) % 360.0; // 0=S, 90=W, 180=N, 270=E
        double targetYaw = switch (cardinal) {
            case "S" -> 0.0;
            case "SW" -> 45.0;
            case "W" -> 90.0;
            case "NW" -> 135.0;
            case "N" -> 180.0;
            case "NE" -> 225.0;
            case "E" -> 270.0;
            case "SE" -> 315.0;
            default -> -1.0;
        };
        if (targetYaw < 0) return false;
        double diff = Math.abs(normYaw - targetYaw);
        if (diff > 180.0) diff = 360.0 - diff;
        return diff <= 40.0;
    }

    private void parseHeldItemLore(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            this.fuelCurrent = -1L;
            this.fuelMax = -1L;
            this.breakingPower = -1;
            this.detectedLoreDrillCdrPct = -1;
            this.detectedLoreCooldownSec = -1.0;
            return;
        }

        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            this.fuelCurrent = -1L;
            this.fuelMax = -1L;
            this.breakingPower = -1;
            this.detectedLoreDrillCdrPct = -1;
            this.detectedLoreCooldownSec = -1.0;
            return;
        }

        long foundFuelCur = -1L;
        long foundFuelMax = -1L;
        int foundBp = -1;
        int foundCdrPct = -1;
        double foundCooldownSec = -1.0;

        for (Component lineComp : lore.lines()) {
            String line = ChatFormatting.stripFormatting(lineComp.getString());
            if (line == null || line.isBlank()) {
                continue;
            }

            Matcher fuelMatcher = FUEL_LORE_PATTERN.matcher(line);
            if (fuelMatcher.find()) {
                foundFuelCur = parseAbbreviatedLong(fuelMatcher.group(1));
                foundFuelMax = parseAbbreviatedLong(fuelMatcher.group(2));
            }

            Matcher bpMatcher = BREAKING_POWER_PATTERN.matcher(line);
            if (bpMatcher.find()) {
                try {
                    foundBp = Integer.parseInt(bpMatcher.group(1));
                } catch (NumberFormatException ignored) {
                }
            }

            Matcher cdrMatcher = DRILL_CDR_LORE_PATTERN.matcher(line);
            if (cdrMatcher.find()) {
                try {
                    foundCdrPct = Integer.parseInt(cdrMatcher.group(1));
                } catch (NumberFormatException ignored) {
                }
            }

            Matcher cdLoreMatcher = ABILITY_COOLDOWN_LORE_PATTERN.matcher(line);
            if (cdLoreMatcher.find()) {
                foundCooldownSec = parseDoubleSafe(cdLoreMatcher.group(1), -1.0);
            }

            if (this.abilityName.isEmpty()) {
                Matcher abMatcher = ABILITY_LORE_PATTERN.matcher(line);
                if (abMatcher.find()) {
                    String candidate = abMatcher.group(1).trim();
                    if (isKnownAbilityName(candidate)) {
                        this.abilityName = candidate;
                        if (this.abilityStatus.isEmpty()) {
                            this.abilityStatus = "Ready";
                        }
                    }
                }
            }
        }

        this.fuelCurrent = foundFuelCur;
        this.fuelMax = foundFuelMax;
        this.breakingPower = foundBp;
        this.detectedLoreDrillCdrPct = foundCdrPct;
        this.detectedLoreCooldownSec = foundCooldownSec;
    }

    public double getEffectiveCooldownSeconds(String ability) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (cfg.isAutoCalibrateCooldown() && ability != null) {
            Double calibrated = this.calibratedCooldowns.get(normalizeAbilityKey(ability));
            if (calibrated != null && calibrated > 0.0) {
                return calibrated;
            }
        }

        double base = getBaseAbilityCooldown(ability, cfg);
        int drillPct = this.detectedLoreDrillCdrPct >= 0
                ? this.detectedLoreDrillCdrPct
                : cfg.getDrillAbilityCooldownPct();
        boolean skyMall = cfg.isSkyMallCooldownEnabled();
        boolean balPet = cfg.isBalPetCooldownEnabled();
        int extraPct = cfg.getExtraCooldownReductionPct();

        double factor;
        if (cfg.isAdditiveCooldownStacking()) {
            int totalPct = drillPct + (skyMall ? 20 : 0) + (balPet ? 10 : 0) + extraPct;
            factor = Math.max(0.10, 1.0 - (totalPct / 100.0));
        } else {
            factor = (1.0 - (drillPct / 100.0))
                    * (skyMall ? 0.80 : 1.0)
                    * (balPet ? 0.90 : 1.0)
                    * Math.max(0.10, 1.0 - (extraPct / 100.0));
        }
        double computed = base * factor;

        if (this.detectedLoreCooldownSec > 0.0 && this.detectedLoreCooldownSec < computed) {
            return this.detectedLoreCooldownSec;
        }
        return computed;
    }

    public static double computeSessionCoins(
            MiningTrackerManager.Snapshot mining,
            Snapshot sb,
            MiningTrackerConfig cfg
    ) {
        BazaarPriceService bazaar = BazaarPriceService.getInstance();
        int fallback = cfg.getFlawedGemstonePrice();

        double fromTypedPristine = 0.0;
        for (Map.Entry<String, Long> e : sb.sessionFlawedByGemType().entrySet()) {
            fromTypedPristine += e.getValue() * bazaar.getFlawedGemstonePrice(e.getKey(), fallback);
        }
        if (fromTypedPristine == 0.0 && sb.sessionPristineFlawedCount() > 0L) {
            fromTypedPristine = sb.sessionPristineFlawedCount() * bazaar.getAverageFlawedGemPrice(fallback);
        }

        double fromSacks = (mining.sessionSackGemstonesGained() / 80.0) * bazaar.getAverageFlawedGemPrice(fallback);
        double gemCoins = Math.max(fromTypedPristine, fromSacks);
        double miningSackCoins = cfg.isIncludeMiningSackProfit() ? sb.sessionMiningSackCoins() : 0.0;
        return gemCoins + miningSackCoins;
    }

    private static String normalizeAbilityKey(String ability) {
        return ability.trim().toLowerCase(Locale.ROOT);
    }

    private static double getBaseAbilityCooldown(String ability, MiningTrackerConfig cfg) {
        if (ability == null) {
            return 120.0;
        }
        String lower = ability.toLowerCase(Locale.ROOT);
        if (lower.contains("pickobulus")) {
            return cfg.getPickobulusBaseCooldownSec();
        }
        if (lower.contains("maniac") || lower.contains("vein")) {
            return 60.0;
        }
        if (lower.contains("infusion") || lower.contains("hazardous")) {
            return 140.0;
        }
        return 120.0;
    }

    private static boolean isKnownAbilityName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("mining speed")
                || lower.contains("pickobulus")
                || lower.contains("maniac")
                || lower.contains("vein")
                || lower.contains("infusion")
                || lower.contains("hazardous")
                || lower.contains("sheer force");
    }

    private static long tierMultiplier(String tier) {
        return switch (tier.toLowerCase(Locale.ROOT)) {
            case "flawed" -> 80L;
            case "fine" -> 6_400L;
            case "flawless" -> 512_000L;
            case "perfect" -> 40_960_000L;
            default -> 1L;
        };
    }

    private static double matchDouble(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return parseDoubleSafe(matcher.group(1), -1.0);
        }
        return -1.0;
    }

    private static long matchLong(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return (long) parseDoubleSafe(matcher.group(1), -1.0);
        }
        return -1L;
    }

    private static double parseDoubleSafe(String raw, double fallback) {
        try {
            return Double.parseDouble(raw.replace(",", "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseUnsignedLong(String raw) {
        try {
            return Long.parseLong(raw.replace(",", "").trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static long parseSignedLong(String raw) {
        try {
            return Long.parseLong(raw.replace(",", "").replace("+", "").trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static long parseAbbreviatedLong(String raw) {
        String clean = raw.replace(",", "").trim().toLowerCase(Locale.ROOT);
        double multiplier = 1.0;
        if (clean.endsWith("k")) {
            multiplier = 1_000.0;
            clean = clean.substring(0, clean.length() - 1);
        } else if (clean.endsWith("m")) {
            multiplier = 1_000_000.0;
            clean = clean.substring(0, clean.length() - 1);
        }
        try {
            return Math.round(Double.parseDouble(clean) * multiplier);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private long computeStateHash() {
        long h = 17L;
        h = 31L * h + areaName.hashCode();
        h = 31L * h + lobbyDay;
        h = 31L * h + Double.doubleToLongBits(miningSpeed);
        h = 31L * h + Double.doubleToLongBits(miningFortune);
        h = 31L * h + Double.doubleToLongBits(pristine);
        h = 31L * h + Double.doubleToLongBits(oreFortune);
        h = 31L * h + Double.doubleToLongBits(blockFortune);
        h = 31L * h + Double.doubleToLongBits(gemstoneFortune);
        h = 31L * h + Double.doubleToLongBits(dwarvenMetalFortune);
        h = 31L * h + Double.doubleToLongBits(miningSpread);
        h = 31L * h + Double.doubleToLongBits(gemstoneSpread);
        h = 31L * h + mithrilPowder;
        h = 31L * h + gemstonePowder;
        h = 31L * h + glacitePowder;
        h = 31L * h + Double.doubleToLongBits(cold);
        h = 31L * h + coldFreezeSecondsRemaining;
        h = 31L * h + Double.doubleToLongBits(heat);
        h = 31L * h + windDirection.hashCode();
        h = 31L * h + (isFacingDirection(lastPlayerYaw, windDirection) ? 1L : 0L);
        h = 31L * h + fuelCurrent;
        h = 31L * h + fuelMax;
        h = 31L * h + breakingPower;
        h = 31L * h + detectedLoreDrillCdrPct;
        h = 31L * h + Double.doubleToLongBits(detectedLoreCooldownSec);
        h = 31L * h + abilityReadyTimestampMs;
        h = 31L * h + sessionPristineProcs;
        h = 31L * h + sessionPristineFlawedCount;
        h = 31L * h + Math.round(sessionMiningSackCoins);
        h = 31L * h + sessionPowderChests;
        h = 31L * h + blocksSinceMineshaft;
        h = 31L * h + sessionMineshaftsFound;
        h = 31L * h + lobbyEvent.hashCode();
        h = 31L * h + activeAlertBanner.hashCode();
        h = 31L * h + activeCommissions.hashCode();
        h = 31L * h + abilityName.hashCode();
        h = 31L * h + abilityStatus.hashCode();
        return h;
    }

    public synchronized long getRevision() {
        return revision;
    }

    public synchronized Snapshot getSnapshot() {
        long mithrilGain = (mithrilPowder >= 0 && initialMithrilPowder >= 0) ? Math.max(0L, mithrilPowder - initialMithrilPowder) : 0L;
        long gemGain = (gemstonePowder >= 0 && initialGemstonePowder >= 0) ? Math.max(0L, gemstonePowder - initialGemstonePowder) : 0L;
        long glaciteGain = (glacitePowder >= 0 && initialGlacitePowder >= 0) ? Math.max(0L, glacitePowder - initialGlacitePowder) : 0L;

        double effectiveCdSec = getEffectiveCooldownSeconds(abilityName.isEmpty() ? "Mining Speed Boost" : abilityName);

        String resolvedAbilityStatus = abilityStatus;
        if (abilityReadyTimestampMs > 0L) {
            long remainingMs = abilityReadyTimestampMs - System.currentTimeMillis();
            if (remainingMs > 0L) {
                resolvedAbilityStatus = String.format(Locale.ROOT, "%.1fs / %.1fs", remainingMs / 1_000.0, effectiveCdSec);
            } else {
                resolvedAbilityStatus = "Ready";
            }
        } else if (resolvedAbilityStatus.equals("Ready")) {
            resolvedAbilityStatus = String.format(Locale.ROOT, "Ready (CD %.1fs)", effectiveCdSec);
        }

        boolean facingWind = !windDirection.isEmpty() && isFacingDirection(lastPlayerYaw, windDirection);

        return new Snapshot(
                areaName,
                lobbyDay,
                miningSpeed,
                miningFortune,
                pristine,
                oreFortune,
                blockFortune,
                gemstoneFortune,
                dwarvenMetalFortune,
                miningSpread,
                gemstoneSpread,
                mithrilPowder,
                gemstonePowder,
                glacitePowder,
                mithrilGain,
                gemGain,
                glaciteGain,
                cold,
                coldFreezeSecondsRemaining,
                heat,
                windDirection,
                facingWind,
                abilityName,
                resolvedAbilityStatus,
                effectiveCdSec,
                fuelCurrent,
                fuelMax,
                breakingPower,
                sessionPristineProcs,
                sessionPristineFlawedCount,
                sessionMiningSackCoins,
                Map.copyOf(sessionFlawedByGemType),
                sessionPowderChests,
                blocksSinceMineshaft,
                sessionMineshaftsFound,
                lobbyEvent,
                doublePowderActive,
                activeAlertBanner,
                List.copyOf(activeCommissions),
                revision
        );
    }

    public record Snapshot(
            String areaName,
            long lobbyDay,
            double miningSpeed,
            double miningFortune,
            double pristine,
            double oreFortune,
            double blockFortune,
            double gemstoneFortune,
            double dwarvenMetalFortune,
            double miningSpread,
            double gemstoneSpread,
            long mithrilPowder,
            long gemstonePowder,
            long glacitePowder,
            long mithrilGained,
            long gemstoneGained,
            long glaciteGained,
            double cold,
            long coldFreezeSecondsRemaining,
            double heat,
            String windDirection,
            boolean facingWind,
            String abilityName,
            String abilityStatus,
            double effectiveCooldownSec,
            long fuelCurrent,
            long fuelMax,
            int breakingPower,
            long sessionPristineProcs,
            long sessionPristineFlawedCount,
            double sessionMiningSackCoins,
            Map<String, Long> sessionFlawedByGemType,
            long sessionPowderChests,
            long blocksSinceMineshaft,
            long sessionMineshaftsFound,
            String lobbyEvent,
            boolean doublePowderActive,
            String activeAlertBanner,
            List<String> activeCommissions,
            long revision
    ) {
        public boolean hasAnySubFortune() {
            return oreFortune >= 0 || blockFortune >= 0 || gemstoneFortune >= 0 || dwarvenMetalFortune >= 0;
        }

        public boolean hasAnySpread() {
            return miningSpread >= 0 || gemstoneSpread >= 0;
        }

        public boolean hasAnyPowder() {
            return mithrilPowder >= 0 || gemstonePowder >= 0 || glacitePowder >= 0;
        }

        public boolean hasDrillInfo() {
            return (fuelCurrent >= 0 && fuelMax > 0) || breakingPower > 0;
        }
    }
}
