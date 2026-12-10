package com.example.miningtracker.command;

import com.example.miningtracker.MiningTrackerClient;
import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.skyblock.BazaarPriceService;
import com.example.miningtracker.skyblock.MiningRouteManager;
import com.example.miningtracker.tracking.MiningTrackerManager;
import com.example.miningtracker.tracking.SkyblockMiningStats;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Registers client-side {@code /miningtracker} and {@code /mt} commands.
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
                                    Component.literal("[MiningTracker] HUD: " + (next ? "ENABLED" : "DISABLED"))
                                            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED)
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("bazaar")
                        .executes(context -> {
                            BazaarPriceService.getInstance().refreshAsync();
                            context.getSource().sendFeedback(
                                    Component.literal("[MiningTracker] Fetching live prices from Hypixel Bazaar API...")
                                            .withStyle(ChatFormatting.AQUA)
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("compass")
                        .executes(context -> {
                            MiningRouteManager.TriangulationResult res =
                                    MiningRouteManager.getInstance().recordCompassRay(context.getSource().getPlayer());
                            if (res.status() == 1) {
                                context.getSource().sendFeedback(
                                        Component.literal("[MiningTracker] Saved 1st compass ray. Move sideways and run /mt compass again.")
                                                .withStyle(ChatFormatting.YELLOW)
                                );
                            } else if (res.status() == 2 && res.pos() != null) {
                                context.getSource().sendFeedback(
                                        Component.literal("[MiningTracker] Triangulated structure: " + res.pos().getX() + ", " + res.pos().getY() + ", " + res.pos().getZ())
                                                .withStyle(ChatFormatting.GREEN)
                                );
                            } else {
                                context.getSource().sendFeedback(
                                        Component.literal("[MiningTracker] Rays too parallel - saved new 1st ray, step further sideways.")
                                                .withStyle(ChatFormatting.RED)
                                );
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(ClientCommands.literal("clear")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().clearStructureMarkers();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Cleared compass and structure markers.")
                                                    .withStyle(ChatFormatting.GRAY)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(ClientCommands.literal("route")
                        .then(ClientCommands.literal("import")
                                .executes(context -> {
                                    int count = MiningRouteManager.getInstance().importFromClipboard();
                                    MiningHudOverlay.invalidateCache();
                                    if (count > 0) {
                                        context.getSource().sendFeedback(
                                                Component.literal("[MiningTracker] Imported route from clipboard (" + count + " pts).")
                                                        .withStyle(ChatFormatting.GREEN)
                                        );
                                    } else {
                                        context.getSource().sendFeedback(
                                                Component.literal("[MiningTracker] Clipboard does not contain a valid route (JSON / Base64 / XYZ).")
                                                        .withStyle(ChatFormatting.RED)
                                        );
                                    }
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("add")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().addWaypointAtPlayer(context.getSource().getPlayer(), null);
                                    MiningHudOverlay.invalidateCache();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Added waypoint at player position.")
                                                    .withStyle(ChatFormatting.GREEN)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            String name = StringArgumentType.getString(context, "name");
                                            MiningRouteManager.getInstance().addWaypointAtPlayer(context.getSource().getPlayer(), name);
                                            MiningHudOverlay.invalidateCache();
                                            context.getSource().sendFeedback(
                                                    Component.literal("[MiningTracker] Added waypoint: " + name)
                                                            .withStyle(ChatFormatting.GREEN)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(ClientCommands.literal("next")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().nextWaypoint();
                                    MiningHudOverlay.invalidateCache();
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("prev")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().prevWaypoint();
                                    MiningHudOverlay.invalidateCache();
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("toggle")
                                .executes(context -> {
                                    boolean next = !config.isRouteEnabled();
                                    config.setRouteEnabled(next);
                                    config.save();
                                    MiningHudOverlay.invalidateCache();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] 3D Route: " + (next ? "ENABLED" : "DISABLED"))
                                                    .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("clear")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().clearRoute();
                                    MiningHudOverlay.invalidateCache();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Cleared route.")
                                                    .withStyle(ChatFormatting.YELLOW)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("export")
                                .executes(context -> {
                                    MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                                    routeMgr.exportToClipboard();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Copied route \"" + routeMgr.getActiveRouteName()
                                                            + "\" (" + routeMgr.getSnapshot().waypoints().size() + " pts) to clipboard.")
                                                    .withStyle(ChatFormatting.GREEN)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("list")
                                .executes(context -> {
                                    MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Route profiles: "
                                                            + String.join(", ", routeMgr.getRouteNames())
                                                            + " (active: " + routeMgr.getActiveRouteName() + ")")
                                                    .withStyle(ChatFormatting.AQUA)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("save")
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            String name = StringArgumentType.getString(context, "name");
                                            MiningRouteManager.getInstance().saveCurrentAs(name);
                                            MiningHudOverlay.invalidateCache();
                                            context.getSource().sendFeedback(
                                                    Component.literal("[MiningTracker] Saved route profile: " + name)
                                                            .withStyle(ChatFormatting.GREEN)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(ClientCommands.literal("load")
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            String name = StringArgumentType.getString(context, "name");
                                            boolean ok = MiningRouteManager.getInstance().switchRoute(name);
                                            MiningHudOverlay.invalidateCache();
                                            context.getSource().sendFeedback(
                                                    Component.literal(ok
                                                            ? "[MiningTracker] Switched to route profile: " + name
                                                            : "[MiningTracker] Route profile not found: " + name)
                                                            .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(ClientCommands.literal("delete")
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            String name = StringArgumentType.getString(context, "name");
                                            boolean ok = MiningRouteManager.getInstance().deleteRoute(name);
                                            MiningHudOverlay.invalidateCache();
                                            context.getSource().sendFeedback(
                                                    Component.literal(ok
                                                            ? "[MiningTracker] Deleted route profile: " + name
                                                            : "[MiningTracker] Cannot delete profile (not found or last profile).")
                                                            .withStyle(ok ? ChatFormatting.YELLOW : ChatFormatting.RED)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        }))))
                .then(ClientCommands.literal("reset")
                        .then(ClientCommands.literal("session")
                                .executes(context -> {
                                    manager.resetSession();
                                    SkyblockMiningStats.getInstance().resetSessionTracking();
                                    MiningHudOverlay.invalidateCache();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Reset current session counters (saved to history).")
                                                    .withStyle(ChatFormatting.GREEN)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("total")
                                .executes(context -> {
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] To zero all lifetime stats, run: /miningtracker reset total confirm")
                                                    .withStyle(ChatFormatting.YELLOW)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(ClientCommands.literal("confirm")
                                        .executes(context -> {
                                            manager.resetTotalAndSave();
                                            MiningHudOverlay.invalidateCache();
                                            context.getSource().sendFeedback(
                                                    Component.literal("[MiningTracker] Reset total blocks mined counter to 0.")
                                                            .withStyle(ChatFormatting.RED)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        }))));
    }
}
