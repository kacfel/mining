package com.example.miningtracker.tracking;

import com.example.miningtracker.config.MiningTrackerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Live parser for Hypixel SkyBlock mining statistics:
 * Tab List widgets, Scoreboard, held tool Lore, Gemstone Sack GUI,
 * {@code [Sacks]} chat hover deltas, and Drill + Sky Mall Pickaxe Ability cooldowns.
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

    private static final Pattern COLD_PATTERN = Pattern.compile("Cold:\\s*(-?[\\d,.]+)");
    private static final Pattern HEAT_PATTERN = Pattern.compile("Heat:\\s*([\\d,.]+)");
    private static final Pattern ABILITY_TAB_PATTERN = Pattern.compile("Pickaxe Ability:\\s*(.+?)(?:\\s*\\(([^)]+)\\)|:\\s*(Available|Ready|\\d+s))?$");
    private static final Pattern ABILITY_LORE_PATTERN = Pattern.compile("(?:Pickaxe Ability|Ability):\\s*(.+?)(?:\\s*\\(Right Click\\))?$");
    private static final Pattern ABILITY_CHAT_USED_PATTERN = Pattern.compile("You used your (.+?) Pickaxe Ability!");
    private static final Pattern ABILITY_CHAT_READY_PATTERN = Pattern.compile("(.+?) is now available!");
    private static final Pattern ABILITY_CHAT_COOLDOWN_PATTERN = Pattern.compile("This ability is on cooldown for (\\d+)s\\.");

    private static final Pattern FUEL_LORE_PATTERN = Pattern.compile("Fuel:\\s*([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
    private static final Pattern BREAKING_POWER_PATTERN = Pattern.compile("Breaking Power\\s+(\\d+)");
    private static final Pattern DRILL_CDR_LORE_PATTERN = Pattern.compile("Reduces Pickaxe Ability cooldown by (\\d+)%");

    // Sack GUI & [Sacks] hover patterns
    private static final Pattern SACK_STORED_PATTERN = Pattern.compile("Stored:\\s*([\\d,]+)");
    private static final Pattern SACK_TIER_PATTERN = Pattern.compile("(Rough|Flawed|Fine|Flawless|Perfect)(?:\\s+[A-Za-z]+\\s+Gemstone)?:\\s*([\\d,]+)");
    private static final Pattern SACK_CHAT_DELTA_PATTERN = Pattern.compile("([+-][\\d,]+)\\s+(Rough|Flawed|Fine|Flawless|Perfect)\\s+([A-Za-z]+)\\s+Gemstone");

    private static final Set<String> GEMSTONE_TYPES = Set.of(
            "ruby", "amber", "sapphire", "jade", "amethyst", "topaz",
            "jasper", "opal", "onyx", "aquamarine", "citrine", "peridot"
    );

    private static final long POLL_INTERVAL_MS = 500L;

    private static SkyblockMiningStats instance;

    private long lastPollTimestampMs = 0L;
    private long lastAbilityTickSecond = -1L;
    private long revision = 0L;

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
    private double heat = Double.NaN;

    private String abilityName = "";
    private String abilityStatus = "";
    private long abilityReadyTimestampMs = 0L;
    private int detectedLoreDrillCdrPct = -1;

    private long fuelCurrent = -1L;
    private long fuelMax = -1L;
    private int breakingPower = -1;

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
        this.revision++;
    }

    public synchronized void onWorldJoin() {
        this.cold = Double.NaN;
        this.heat = Double.NaN;
        this.revision++;
    }

    public synchronized void onChatMessage(Component message) {
        if (message == null) {
            return;
        }
        String raw = ChatFormatting.stripFormatting(message.getString());
        if (raw == null || raw.isEmpty()) {
            return;
        }

        // 1. Live [Sacks] hover gemstone deltas
        if (raw.contains("[Sacks]")) {
            long delta = parseSacksHoverDelta(message);
            if (delta != 0L) {
                MiningTrackerManager.getInstance().addSackGemstonesDelta(delta);
            }
        }

        // 2. Sky Mall buff messages
        if (raw.contains("-20% Pickaxe Ability Cooldown")) {
            MiningTrackerConfig.getInstance().setSkyMallCooldownEnabled(true);
            this.revision++;
        }

        // 3. Pickaxe Ability activation / cooldown / ready
        Matcher used = ABILITY_CHAT_USED_PATTERN.matcher(raw);
        if (used.find()) {
            this.abilityName = used.group(1).trim();
            double cooldownSec = getEffectiveCooldownSeconds(this.abilityName);
            this.abilityReadyTimestampMs = System.currentTimeMillis() + Math.round(cooldownSec * 1_000.0);
            this.abilityStatus = "Cooldown";
            this.revision++;
            return;
        }

        Matcher cdMsg = ABILITY_CHAT_COOLDOWN_PATTERN.matcher(raw);
        if (cdMsg.find()) {
            try {
                long sec = Long.parseLong(cdMsg.group(1));
                this.abilityReadyTimestampMs = System.currentTimeMillis() + (sec * 1_000L);
                this.abilityStatus = "Cooldown";
                this.revision++;
                return;
            } catch (NumberFormatException ignored) {
            }
        }

        Matcher ready = ABILITY_CHAT_READY_PATTERN.matcher(raw);
        if (ready.find()) {
            String candidate = ready.group(1).trim();
            if (isKnownAbilityName(candidate)) {
                this.abilityName = candidate;
                this.abilityStatus = "Gotowa";
                this.abilityReadyTimestampMs = 0L;
                this.revision++;
            }
        }
    }

    private long parseSacksHoverDelta(Component root) {
        long totalDelta = 0L;
        HoverEvent hover = root.getStyle().getHoverEvent();
        if (hover instanceof HoverEvent.ShowText showText) {
            String hoverStr = ChatFormatting.stripFormatting(showText.value().getString());
            if (hoverStr != null) {
                for (String line : hoverStr.split("\n")) {
                    Matcher m = SACK_CHAT_DELTA_PATTERN.matcher(line);
                    if (m.find()) {
                        long count = parseSignedLong(m.group(1));
                        String tier = m.group(2);
                        String gemType = m.group(3).toLowerCase(Locale.ROOT);
                        if (GEMSTONE_TYPES.contains(gemType)) {
                            totalDelta += count * tierMultiplier(tier);
                        }
                    }
                }
            }
        }
        for (Component sibling : root.getSiblings()) {
            totalDelta += parseSacksHoverDelta(sibling);
        }
        return totalDelta;
    }

    /**
     * Polls Tab List, Scoreboard, held tool Lore, Gemstone Sack GUI, and ability countdown.
     */
    public synchronized void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return;
        }
        long now = System.currentTimeMillis();

        // Update countdown tick every second if ability is cooling down
        if (this.abilityReadyTimestampMs > 0L) {
            long remainingSec = Math.max(0L, (this.abilityReadyTimestampMs - now + 999L) / 1_000L);
            if (remainingSec != lastAbilityTickSecond) {
                lastAbilityTickSecond = remainingSec;
                if (remainingSec == 0L) {
                    this.abilityReadyTimestampMs = 0L;
                    this.abilityStatus = "Gotowa";
                }
                this.revision++;
            }
        }

        if (now - lastPollTimestampMs < POLL_INTERVAL_MS) {
            return;
        }
        lastPollTimestampMs = now;

        long prevHash = computeStateHash();

        parseTabList(client);
        parseScoreboard(client.level);
        parseHeldItemLore(client.player.getMainHandItem());
        scanOpenGemstoneSack(client);

        if (computeStateHash() != prevHash) {
            revision++;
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

        for (PlayerInfo entry : connection.getOnlinePlayers()) {
            Component display = entry.getTabListDisplayName();
            if (display == null) {
                continue;
            }
            String line = ChatFormatting.stripFormatting(display.getString());
            if (line == null || line.isBlank()) {
                continue;
            }
            line = line.trim();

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
                    this.cold = parsedCold;
                }
            }

            Matcher abilityMatcher = ABILITY_TAB_PATTERN.matcher(line);
            if (abilityMatcher.find()) {
                this.abilityName = abilityMatcher.group(1).trim();
                String status = abilityMatcher.group(2) != null ? abilityMatcher.group(2) : abilityMatcher.group(3);
                if (status != null) {
                    String trimmed = status.trim();
                    if (trimmed.equalsIgnoreCase("Available") || trimmed.equalsIgnoreCase("Ready")) {
                        // Only clear local timer if it wasn't just triggered within the last 3s
                        if (System.currentTimeMillis() > this.abilityReadyTimestampMs - 3_000L
                                || this.abilityReadyTimestampMs == 0L) {
                            this.abilityStatus = "Gotowa";
                            this.abilityReadyTimestampMs = 0L;
                        }
                    } else if (trimmed.endsWith("s")) {
                        try {
                            long sec = Long.parseLong(trimmed.substring(0, trimmed.length() - 1));
                            long serverReadyAt = System.currentTimeMillis() + sec * 1_000L;
                            // Sync if no active local timer or server differs by > 2s
                            if (this.abilityReadyTimestampMs == 0L
                                    || Math.abs(this.abilityReadyTimestampMs - serverReadyAt) > 2_000L) {
                                this.abilityReadyTimestampMs = serverReadyAt;
                            }
                            this.abilityStatus = "Cooldown";
                        } catch (NumberFormatException ignored) {
                            this.abilityStatus = trimmed;
                        }
                    } else {
                        this.abilityStatus = trimmed;
                    }
                }
            }
        }
    }

    private void parseScoreboard(ClientLevel level) {
        Scoreboard scoreboard = level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) {
            return;
        }

        boolean foundHeat = false;
        for (ScoreHolder holder : scoreboard.getTrackedPlayers()) {
            if (!scoreboard.listPlayerScores(holder).containsKey(objective)) {
                continue;
            }
            PlayerTeam team = scoreboard.getPlayersTeam(holder.getScoreboardName());
            String rawLine = team != null
                    ? team.getPlayerPrefix().getString() + holder.getScoreboardName() + team.getPlayerSuffix().getString()
                    : holder.getScoreboardName();
            String line = ChatFormatting.stripFormatting(rawLine);
            if (line == null || line.isBlank()) {
                continue;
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
                    this.cold = parsedCold;
                }
            }
        }

        if (!foundHeat) {
            this.heat = Double.NaN;
        }
    }

    private void parseHeldItemLore(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            this.fuelCurrent = -1L;
            this.fuelMax = -1L;
            this.breakingPower = -1;
            this.detectedLoreDrillCdrPct = -1;
            return;
        }

        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            this.fuelCurrent = -1L;
            this.fuelMax = -1L;
            this.breakingPower = -1;
            this.detectedLoreDrillCdrPct = -1;
            return;
        }

        long foundFuelCur = -1L;
        long foundFuelMax = -1L;
        int foundBp = -1;
        int foundCdrPct = -1;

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

            if (this.abilityName.isEmpty()) {
                Matcher abMatcher = ABILITY_LORE_PATTERN.matcher(line);
                if (abMatcher.find()) {
                    String candidate = abMatcher.group(1).trim();
                    if (isKnownAbilityName(candidate)) {
                        this.abilityName = candidate;
                        if (this.abilityStatus.isEmpty()) {
                            this.abilityStatus = "Gotowa";
                        }
                    }
                }
            }
        }

        this.fuelCurrent = foundFuelCur;
        this.fuelMax = foundFuelMax;
        this.breakingPower = foundBp;
        this.detectedLoreDrillCdrPct = foundCdrPct;
    }

    /**
     * Computes effective Pickaxe Ability cooldown combining Drill CDR and Sky Mall (-20%).
     */
    public double getEffectiveCooldownSeconds(String ability) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        double base = getBaseAbilityCooldown(ability, cfg);

        int drillPct = this.detectedLoreDrillCdrPct >= 0
                ? this.detectedLoreDrillCdrPct
                : cfg.getDrillAbilityCooldownPct();
        boolean skyMall = cfg.isSkyMallCooldownEnabled();

        double factor;
        if (cfg.isAdditiveCooldownStacking()) {
            int totalPct = drillPct + (skyMall ? 20 : 0);
            factor = Math.max(0.10, 1.0 - (totalPct / 100.0));
        } else {
            // Hypixel SkyBlock multiplicative stacking: e.g. 0.90 * 0.80 = 0.72 (-28%)
            factor = (1.0 - (drillPct / 100.0)) * (skyMall ? 0.80 : 1.0);
        }
        return base * factor;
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
        return 120.0; // Mining Speed Boost, Sheer Force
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
        h = 31L * h + Double.doubleToLongBits(heat);
        h = 31L * h + fuelCurrent;
        h = 31L * h + fuelMax;
        h = 31L * h + breakingPower;
        h = 31L * h + detectedLoreDrillCdrPct;
        h = 31L * h + abilityReadyTimestampMs;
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
                resolvedAbilityStatus = "Gotowa";
            }
        } else if (resolvedAbilityStatus.equals("Gotowa")) {
            resolvedAbilityStatus = String.format(Locale.ROOT, "Gotowa (CD %.1fs)", effectiveCdSec);
        }

        return new Snapshot(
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
                heat,
                abilityName,
                resolvedAbilityStatus,
                effectiveCdSec,
                fuelCurrent,
                fuelMax,
                breakingPower,
                revision
        );
    }

    public record Snapshot(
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
            double heat,
            String abilityName,
            String abilityStatus,
            double effectiveCooldownSec,
            long fuelCurrent,
            long fuelMax,
            int breakingPower,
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
