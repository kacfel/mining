package com.example.miningtracker.mixin;

import com.example.miningtracker.tracking.MiningTrackerManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tracks active mining targets and intercepts local block destruction in {@link MultiPlayerGameMode}.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private BlockState miningtracker$pendingBreakState;

    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void miningtracker$onStartDestroyBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        MiningTrackerManager.getInstance().recordMiningAttempt(pos);
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"))
    private void miningtracker$onContinueDestroyBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        MiningTrackerManager.getInstance().recordMiningAttempt(pos);
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void miningtracker$captureBlockState(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        this.miningtracker$pendingBreakState = (this.minecraft.level != null)
                ? this.minecraft.level.getBlockState(pos)
                : null;
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void miningtracker$onDestroyBlockReturn(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState brokenState = this.miningtracker$pendingBreakState;
        this.miningtracker$pendingBreakState = null;

        if (cir.getReturnValueZ() && brokenState != null && this.minecraft.player != null) {
            MiningTrackerManager.getInstance().onLocalBlockBroken(this.minecraft.player, pos, brokenState);
        }
    }
}
