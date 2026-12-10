package com.example.miningtracker.skyblock;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fetches live product prices from the public Hypixel SkyBlock Bazaar v2 API (no API key required).
 */
public final class BazaarPriceService {
    private static final Logger LOGGER = LoggerFactory.getLogger("miningtracker");
    private static final URI BAZAAR_URI = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
    private static final long REFRESH_INTERVAL_MS = 5L * 60L * 1_000L;

    private static BazaarPriceService instance;

    private final HttpClient httpClient;
    private final Map<String, PricePair> prices = new ConcurrentHashMap<>();
    private final AtomicBoolean fetching = new AtomicBoolean(false);

    private volatile long lastUpdatedTimestampMs = 0L;
    private volatile String statusText = "Nie pobrano";

    private BazaarPriceService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    public static synchronized BazaarPriceService getInstance() {
        if (instance == null) {
            instance = new BazaarPriceService();
        }
        return instance;
    }

    public void tickRefreshIfNeeded() {
        if (!MiningTrackerConfig.getInstance().isUseBazaarPrices()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (lastUpdatedTimestampMs == 0L || (now - lastUpdatedTimestampMs) >= REFRESH_INTERVAL_MS) {
            refreshAsync();
        }
    }

    public void refreshAsync() {
        if (!fetching.compareAndSet(false, true)) {
            return;
        }
        statusText = "Pobieranie...";

        HttpRequest request = HttpRequest.newBuilder(BAZAAR_URI)
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "MiningTracker-Fabric/1.2")
                .GET()
                .build();

        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) {
                        statusText = "Błąd HTTP " + response.statusCode();
                        return;
                    }
                    parseResponse(response.body());
                })
                .exceptionally(ex -> {
                    LOGGER.warn("Nie udalo sie pobrac cen z Hypixel Bazaar API", ex);
                    statusText = "Brak połączenia";
                    return null;
                })
                .whenComplete((ignored, err) -> fetching.set(false));
    }

    private void parseResponse(String body) {
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (!root.has("success") || !root.get("success").getAsBoolean()) {
                statusText = "Błąd API Hypixela";
                return;
            }
            JsonObject products = root.getAsJsonObject("products");
            if (products == null) {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : products.entrySet()) {
                String id = entry.getKey();
                if (!isRelevantMiningProduct(id)) {
                    continue;
                }
                JsonObject productObj = entry.getValue().getAsJsonObject();
                JsonObject quick = productObj.getAsJsonObject("quick_status");
                if (quick == null) {
                    continue;
                }
                double instantSell = quick.has("sellPrice") ? quick.get("sellPrice").getAsDouble() : 0.0;
                double sellOffer = quick.has("buyPrice") ? quick.get("buyPrice").getAsDouble() : 0.0;
                prices.put(id, new PricePair(instantSell, sellOffer));
            }

            lastUpdatedTimestampMs = System.currentTimeMillis();
            statusText = "Aktualne (" + prices.size() + " poz.)";
        } catch (Exception e) {
            LOGGER.warn("Blad parsowania odpowiedzi Hypixel Bazaar API", e);
            statusText = "Błąd parsowania";
        }
    }

    private static boolean isRelevantMiningProduct(String id) {
        return id.endsWith("_GEM")
                || id.equals("MITHRIL_ORE")
                || id.equals("ENCHANTED_MITHRIL")
                || id.equals("PURE_MITHRIL")
                || id.equals("TITANIUM_ORE")
                || id.equals("ENCHANTED_TITANIUM")
                || id.equals("HARD_STONE")
                || id.equals("ENCHANTED_HARD_STONE")
                || id.equals("GLACITE")
                || id.equals("ENCHANTED_GLACITE")
                || id.equals("UMBER")
                || id.equals("ENCHANTED_UMBER")
                || id.equals("TUNGSTEN")
                || id.equals("ENCHANTED_TUNGSTEN")
                || id.equals("COAL")
                || id.equals("ENCHANTED_COAL")
                || id.equals("IRON_INGOT")
                || id.equals("ENCHANTED_IRON")
                || id.equals("GOLD_INGOT")
                || id.equals("ENCHANTED_GOLD")
                || id.equals("DIAMOND")
                || id.equals("ENCHANTED_DIAMOND")
                || id.equals("EMERALD")
                || id.equals("ENCHANTED_EMERALD")
                || id.equals("INK_SACK:4")
                || id.equals("ENCHANTED_LAPIS_LAZULI")
                || id.equals("REDSTONE")
                || id.equals("ENCHANTED_REDSTONE")
                || id.equals("QUARTZ")
                || id.equals("ENCHANTED_QUARTZ")
                || id.equals("OBSIDIAN")
                || id.equals("ENCHANTED_OBSIDIAN")
                || id.equals("COBBLESTONE")
                || id.equals("ENCHANTED_COBBLESTONE")
                || id.equals("NETHERRACK")
                || id.equals("END_STONE")
                || id.equals("SULPHUR_ORE");
    }

    /**
     * Returns the live price of 1 Flawed Gemstone of the given type (e.g. "ruby", "jasper"),
     * or falls back to {@code fallbackPrice} if Bazaar prices are disabled/unavailable.
     */
    public double getFlawedGemstonePrice(String gemType, int fallbackPrice) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (!cfg.isUseBazaarPrices() || prices.isEmpty()) {
            return fallbackPrice;
        }
        String key = "FLAWED_" + gemType.toUpperCase(java.util.Locale.ROOT) + "_GEM";
        PricePair pair = prices.get(key);
        if (pair == null) {
            // Try Fine / 80 if Flawed missing
            PricePair fine = prices.get("FINE_" + gemType.toUpperCase(java.util.Locale.ROOT) + "_GEM");
            if (fine != null) {
                double p = cfg.isBazaarUseSellOffer() ? fine.sellOffer() : fine.instantSell();
                if (p > 0.0) {
                    return Math.max(fallbackPrice, p / 80.0);
                }
            }
            return fallbackPrice;
        }
        double val = cfg.isBazaarUseSellOffer() ? pair.sellOffer() : pair.instantSell();
        return val > 0.0 ? Math.max(fallbackPrice, val) : fallbackPrice;
    }

    /**
     * Returns average Flawed price across common Crystal Hollows gemstones when only sack rough deltas are known.
     */
    public double getAverageFlawedGemPrice(int fallbackPrice) {
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (!cfg.isUseBazaarPrices() || prices.isEmpty()) {
            return fallbackPrice;
        }
        String[] common = {"RUBY", "AMBER", "SAPPHIRE", "JADE", "AMETHYST", "TOPAZ"};
        double sum = 0.0;
        int count = 0;
        for (String gem : common) {
            double p = getFlawedGemstonePrice(gem, 0);
            if (p > 0.0) {
                sum += p;
                count++;
            }
        }
        return count > 0 ? Math.max(fallbackPrice, sum / count) : fallbackPrice;
    }

    /**
     * Returns the live Bazaar price (Instant Sell or Sell Offer depending on config)
     * for any tracked Mining / Dwarven product ID (e.g. "MITHRIL_ORE", "ENCHANTED_UMBER").
     */
    public double getProductPrice(String productId, double fallback) {
        if (productId == null || productId.isEmpty()) {
            return fallback;
        }
        MiningTrackerConfig cfg = MiningTrackerConfig.getInstance();
        if (!cfg.isUseBazaarPrices() || prices.isEmpty()) {
            return fallback;
        }
        PricePair pair = prices.get(productId);
        if (pair == null) {
            return fallback;
        }
        double val = cfg.isBazaarUseSellOffer() ? pair.sellOffer() : pair.instantSell();
        return val > 0.0 ? val : fallback;
    }

    public String getStatusText() {
        return statusText;
    }

    public boolean hasPrices() {
        return !prices.isEmpty();
    }

    private record PricePair(double instantSell, double sellOffer) {
    }
}
