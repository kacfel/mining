package com.example.miningtracker.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes container GUI screen origin coordinates in Minecraft 26.2 for slot overlay solvers.
 */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int miningtracker$getLeftPos();

    @Accessor("topPos")
    int miningtracker$getTopPos();
}
