package com.example.miningtracker.mixin;

import com.example.miningtracker.skyblock.MiningRouteManager;
import com.example.miningtracker.tracking.MiningTrackerManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts server-side block updates to count custom mining breaks on Hypixel SkyBlock
 * (gemstones, mithril, titanium, hard stone, glacite, umber, tungsten, vanilla ores, etc.).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void miningtracker$onBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            return;
        }
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        if (level == null || player == null) {
            return;
        }

        BlockPos pos = packet.getPos();
        BlockState oldState = level.getBlockState(pos);
        BlockState newState = packet.getBlockState();
        MiningTrackerManager.getInstance().onServerBlockUpdate(player, pos, oldState, newState);
        MiningRouteManager.getInstance().onBlockStateUpdate(pos, newState, player.blockPosition());
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void miningtracker$onChunkBlocksUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            return;
        }
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        if (level == null || player == null) {
            return;
        }

        MiningTrackerManager manager = MiningTrackerManager.getInstance();
        MiningRouteManager routeManager = MiningRouteManager.getInstance();
        BlockPos playerPos = player.blockPosition();
        packet.runUpdates((pos, newState) -> {
            BlockState oldState = level.getBlockState(pos);
            manager.onServerBlockUpdate(player, pos, oldState, newState);
            routeManager.onBlockStateUpdate(pos, newState, playerPos);
        });
    }
}
