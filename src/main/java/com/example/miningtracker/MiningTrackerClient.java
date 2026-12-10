package com.example.miningtracker;

import com.example.miningtracker.command.MiningTrackerCommand;
import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.storage.StatsStorage;
import com.example.miningtracker.tracking.MiningTrackerManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

/**
 * Client entrypoint for the Mining Tracker Fabric mod.
 */
public final class MiningTrackerClient implements ClientModInitializer {
    public static final String MOD_ID = "miningtracker";
    public static final Identifier HUD_ELEMENT_ID = Identifier.fromNamespaceAndPath(MOD_ID, "mining_stats_hud");

    @Override
    public void onInitializeClient() {
        MiningTrackerConfig config = MiningTrackerConfig.load();
        StatsStorage storage = new StatsStorage();
        MiningTrackerManager manager = MiningTrackerManager.initialize(config, storage);
        MiningHudOverlay hudOverlay = new MiningHudOverlay(config, manager);

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, HUD_ELEMENT_ID, hudOverlay);
        MiningTrackerCommand.register(manager);

        ClientLifecycleEvents.CLIENT_STARTED.register(client -> manager.loadFromStorage());
        ClientTickEvents.END_CLIENT_TICK.register(client -> manager.tickAutoSave());
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> manager.forceSaveSync());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> manager.shutdown());
    }
}
