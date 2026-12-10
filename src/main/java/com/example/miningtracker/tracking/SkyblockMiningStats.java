package com.example.miningtracker.tracking;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Live parser for Hypixel SkyBlock mining statistics from the Tab List widgets,
 * sidebar Scoreboard, held tool Lore ({@link DataComponents#LORE}), and chat messages.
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
    private static final Pattern ABILITY_CHAT_USED_PATTERN = Pattern.compile("You used your (.+?) Pickaxe Ability!");
    private static final Pattern ABILITY_CHAT_READY_PATTERN = Pattern.compile("(.+?) is now available!");

    private static final Pattern FUEL_LORE_PATTERN = Pattern.compile("Fuel:\\s*([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
    private static final Pattern BREAKING_POWER_PATTERN = Pattern.compile("Breaking Power\\s+(\\d+)");

    private static final long POLL_INTERVAL_MS = 500L;

    private static SkyblockMiningStats instance;

    private long lastPollTimestampMs = 0L;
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
        this.abilityStatus = "";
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

        Matcher used = ABILITY_CHAT_USED_PATTERN.matcher(raw);
        if (used.find()) {
            this.abilityName = used.group(1).trim();
            this.abilityStatus = "Cooldown";
            this.abilityReadyTimestampMs = System.currentTimeMillis() + 120_000L;
            this.revision++;
            return;
        }

        Matcher ready = ABILITY_CHAT_READY_PATTERN.matcher(raw);
        if (ready.find()) {
            String candidate = ready.group(1).trim();
            if (candidate.contains("Mining") || candidate.contains("Pickobulus")
                    || candidate.contains("Maniac") || candidate.contains("Vein")) {
                this.abilityName = candidate;
                this.abilityStatus = "Gotowa";
                this.abilityReadyTimestampMs = 0L;
                this.revision++;
            }
        }
    }

    /**
     * Polls Tab List, Scoreboard, and held tool Lore at most twice per second.
     */
    public synchronized void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastPollTimestampMs < POLL_INTERVAL_MS) {
            return;
        }
        lastPollTimestampMs = now;

        long prevHash = computeStateHash();

        parseTabList(client);
        parseScoreboard(client.level);
        parseHeldItemLore(client.player.getMainHandItem());

        if (computeStateHash() != prevHash) {
            revision++;
        }
    }

    private void parseTabList(Minecraft client) {
        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            return;
        }

        boolean foundCold = false;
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
                    foundCold = true;
                }
            }

            Matcher abilityMatcher = ABILITY_TAB_PATTERN.matcher(line);
            if (abilityMatcher.find()) {
                this.abilityName = abilityMatcher.group(1).trim();
                String status = abilityMatcher.group(2) != null ? abilityMatcher.group(2) : abilityMatcher.group(3);
                if (status != null) {
                    String trimmed = status.trim();
                    if (trimmed.equalsIgnoreCase("Available") || trimmed.equalsIgnoreCase("Ready")) {
                        this.abilityStatus = "Gotowa";
                    } else {
                        this.abilityStatus = trimmed;
                    }
                }
            }
        }

        if (!foundCold && !Double.isNaN(this.cold)) {
            // Keep scoreboard fallback if present
        }
    }

    private void parseScoreboard(ClientLevel level) {
        Scoreboard scoreboard = level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) {
            return;
        }

        boolean foundHeat = false;
        boolean foundCold = false;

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
                    foundCold = true;
                }
            }
        }

        if (!foundHeat) {
            this.heat = Double.NaN;
        }
        if (!foundCold && Double.isNaN(this.cold)) {
            this.cold = Double.NaN;
        }
    }

    private void parseHeldItemLore(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            this.fuelCurrent = -1L;
            this.fuelMax = -1L;
            this.breakingPower = -1;
            return;
        }

        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            this.fuelCurrent = -1L;
            this.fuelMax = -1L;
            this.breakingPower = -1;
            return;
        }

        long foundFuelCur = -1L;
        long foundFuelMax = -1L;
        int foundBp = -1;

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
        }

        this.fuelCurrent = foundFuelCur;
        this.fuelMax = foundFuelMax;
        this.breakingPower = foundBp;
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

        String resolvedAbilityStatus = abilityStatus;
        if (resolvedAbilityStatus.equals("Cooldown") && abilityReadyTimestampMs > 0L) {
            long remaining = (abilityReadyTimestampMs - System.currentTimeMillis()) / 1_000L;
            resolvedAbilityStatus = remaining > 0 ? remaining + "s" : "Gotowa";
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
            long fuelCurrent,
            long fuelMax,
            int breakingPower,
            long revision
    ) {
        public boolean hasAnyPrimaryStat() {
            return miningSpeed >= 0 || miningFortune >= 0 || pristine >= 0;
        }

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
