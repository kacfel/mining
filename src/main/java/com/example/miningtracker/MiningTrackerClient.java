package com.example.miningtracker;

import com.example.miningtracker.command.MiningTrackerCommand;
import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.config.MiningTrackerGuiScreen;
import com.example.miningtracker.hud.HudEditorScreen;
import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.render.MiningWaypointRenderer;
import com.example.miningtracker.skyblock.BazaarPriceService;
import com.example.miningtracker.skyblock.FossilExcavatorSolver;
import com.example.miningtracker.skyblock.MiningRouteManager;
import com.example.miningtracker.storage.SessionHistoryStorage;
import com.example.miningtracker.storage.StatsStorage;
import com.example.miningtracker.tracking.MiningTrackerManager;
import com.example.miningtracker.tracking.SkyblockMiningStats;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

/**
 * Client entrypoint for the Mining Tracker Fabric mod.
 */
public final class MiningTrackerClient implements ClientModInitializer {
    public static final String MOD_ID = "miningtracker";
    public static final Identifier HUD_ELEMENT_ID = Identifier.fromNamespaceAndPath(MOD_ID, "mining_stats_hud");

    private static MiningHudOverlay hudOverlay;
    private static KeyMapping openGuiKey;
    private static volatile boolean openGuiPending;
    private static volatile boolean openHudEditorPending;

    public static MiningHudOverlay getHudOverlay() {
        return hudOverlay;
    }

    public static void requestOpenGui() {
        openGuiPending = true;
    }

    public static void requestOpenHudEditor() {
        openHudEditorPending = true;
    }

    @Override
    public void onInitializeClient() {
        MiningTrackerConfig config = MiningTrackerConfig.load();
        StatsStorage storage = new StatsStorage();
        MiningTrackerManager manager = MiningTrackerManager.initialize(config, storage);
        SkyblockMiningStats skyblockStats = SkyblockMiningStats.getInstance();
        MiningRouteManager routeManager = MiningRouteManager.getInstance();
        BazaarPriceService bazaarService = BazaarPriceService.getInstance();
        SessionHistoryStorage.getInstance();

        hudOverlay = new MiningHudOverlay(config, manager, skyblockStats);

        openGuiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.miningtracker.open_gui",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                KeyMapping.Category.MISC
        ));

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, HUD_ELEMENT_ID, hudOverlay);
        MiningWaypointRenderer.register();
        MiningTrackerCommand.register(config, manager);

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof AbstractContainerScreen<?> containerScreen
                    && FossilExcavatorSolver.isFossilExcavatorScreen(containerScreen)) {
                ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickProgress) ->
                        FossilExcavatorSolver.renderOverlay(containerScreen, graphics));
            }
        });

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide() && level.getBlockState(hitResult.getBlockPos()).is(Blocks.CHEST)) {
                routeManager.removeNearestPowderChest(hitResult.getBlockPos());
            }
            return InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide()
                    && hand == InteractionHand.MAIN_HAND
                    && MiningTrackerManager.isMiningTool(player.getMainHandItem())) {
                manager.recordMiningAttempt(null);
            }
            return InteractionResult.PASS;
        });

        ClientReceiveMessageEvents.ALLOW_GAME.register(skyblockStats::handleGameMessage);

        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            manager.loadFromStorage();
            bazaarService.tickRefreshIfNeeded();
        });
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
            manager.onWorldJoin();
            skyblockStats.onWorldJoin();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> manager.forceSaveSync());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> manager.shutdown());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openGuiPending && client.gui.screen() == null) {
                openGuiPending = false;
                client.gui.setScreen(new MiningTrackerGuiScreen(null));
            } else if (openHudEditorPending && client.gui.screen() == null) {
                openHudEditorPending = false;
                client.gui.setScreen(new HudEditorScreen(null));
            }

            while (openGuiKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new MiningTrackerGuiScreen(null));
                }
            }

            if (client.player != null && client.level != null) {
                if (client.options.keyAttack.isDown()) {
                    if (client.hitResult instanceof BlockHitResult blockHit
                            && blockHit.getType() == HitResult.Type.BLOCK) {
                        manager.recordMiningAttempt(blockHit.getBlockPos());
                    } else {
                        manager.recordToolSwing(client.player.getMainHandItem());
                    }
                }
                routeManager.tick(client.player);
            }

            skyblockStats.tick(client);
            bazaarService.tickRefreshIfNeeded();
            manager.tickAutoSave();
        });
    }
}
