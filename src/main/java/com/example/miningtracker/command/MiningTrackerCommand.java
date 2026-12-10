package com.example.miningtracker.command;

import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.tracking.MiningTrackerManager;
import com.mojang.brigadier.Command;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Registers client-side {@code /miningtracker} commands for resetting session and total statistics.
 */
public final class MiningTrackerCommand {
    private MiningTrackerCommand() {
    }

    public static void register(MiningTrackerManager manager) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(
                        ClientCommands.literal("miningtracker")
                                .then(ClientCommands.literal("reset")
                                        .then(ClientCommands.literal("session")
                                                .executes(context -> {
                                                    manager.resetSession();
                                                    MiningHudOverlay.invalidateCache();
                                                    context.getSource().sendFeedback(
                                                            Component.literal("[MiningTracker] Zresetowano statystyki bieżącej sesji.")
                                                                    .withStyle(ChatFormatting.GREEN)
                                                    );
                                                    return Command.SINGLE_SUCCESS;
                                                }))
                                        .then(ClientCommands.literal("total")
                                                .executes(context -> {
                                                    context.getSource().sendFeedback(
                                                            Component.literal("[MiningTracker] Aby wyzerować wszystkie statystyki, wpisz: /miningtracker reset total confirm")
                                                                    .withStyle(ChatFormatting.YELLOW)
                                                    );
                                                    return Command.SINGLE_SUCCESS;
                                                })
                                                .then(ClientCommands.literal("confirm")
                                                        .executes(context -> {
                                                            manager.resetTotalAndSave();
                                                            MiningHudOverlay.invalidateCache();
                                                            context.getSource().sendFeedback(
                                                                    Component.literal("[MiningTracker] Wyzerowano całkowity licznik wykopanych bloków.")
                                                                            .withStyle(ChatFormatting.RED)
                                                            );
                                                            return Command.SINGLE_SUCCESS;
                                                        }))))
                )
        );
    }
}
