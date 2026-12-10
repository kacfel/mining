package com.example.miningtracker.command;

import com.example.miningtracker.MiningTrackerClient;
import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.tracking.MiningTrackerManager;
import com.example.miningtracker.tracking.SkyblockMiningStats;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Registers client-side {@code /miningtracker} (and {@code /mt}) commands.
 */
public final class MiningTrackerCommand {
    private MiningTrackerCommand() {
    }

    public static void register(MiningTrackerConfig config, MiningTrackerManager manager) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            dispatcher.register(buildRootCommand("miningtracker", config, manager));
            dispatcher.register(buildRootCommand("mt", config, manager));
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildRootCommand(
            String literal,
            MiningTrackerConfig config,
            MiningTrackerManager manager
    ) {
        return ClientCommands.literal(literal)
                .executes(context -> {
                    MiningTrackerClient.requestOpenGui();
                    return Command.SINGLE_SUCCESS;
                })
                .then(ClientCommands.literal("gui")
                        .executes(context -> {
                            MiningTrackerClient.requestOpenGui();
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("config")
                        .executes(context -> {
                            MiningTrackerClient.requestOpenGui();
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("hud")
                        .executes(context -> {
                            MiningTrackerClient.requestOpenHudEditor();
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("toggle")
                        .executes(context -> {
                            boolean next = !config.isHudEnabled();
                            config.setHudEnabled(next);
                            config.save();
                            MiningHudOverlay.invalidateCache();
                            context.getSource().sendFeedback(
                                    Component.literal("[MiningTracker] HUD: " + (next ? "WŁĄCZONY" : "WYŁĄCZONY"))
                                            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED)
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("reset")
                        .then(ClientCommands.literal("session")
                                .executes(context -> {
                                    manager.resetSession();
                                    SkyblockMiningStats.getInstance().resetSessionTracking();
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
                                        }))));
    }
}
