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
                                    Component.literal("[MiningTracker] HUD: " + (next ? "WŁĄCZONY" : "WYŁĄCZONY"))
                                            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED)
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(ClientCommands.literal("bazaar")
                        .executes(context -> {
                            BazaarPriceService.getInstance().refreshAsync();
                            context.getSource().sendFeedback(
                                    Component.literal("[MiningTracker] Pobieranie aktualnych cen z Hypixel Bazaar API...")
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
                                        Component.literal("[MiningTracker] Zapisano 1. promień kompasu. Przejdź kilka bloków w bok i wpisz /mt compass ponownie.")
                                                .withStyle(ChatFormatting.YELLOW)
                                );
                            } else if (res.status() == 2 && res.pos() != null) {
                                context.getSource().sendFeedback(
                                        Component.literal("[MiningTracker] Wyznaczono cel struktury: " + res.pos().getX() + ", " + res.pos().getY() + ", " + res.pos().getZ())
                                                .withStyle(ChatFormatting.GREEN)
                                );
                            } else {
                                context.getSource().sendFeedback(
                                        Component.literal("[MiningTracker] Promienie zbyt równoległe — zapisano nowy 1. promień, odejdź bardziej w bok.")
                                                .withStyle(ChatFormatting.RED)
                                );
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(ClientCommands.literal("clear")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().clearStructureMarkers();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Wyczyszczono markery kompasu i struktur.")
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
                                                Component.literal("[MiningTracker] Zaimportowano trasę ze schowka (" + count + " pkt).")
                                                        .withStyle(ChatFormatting.GREEN)
                                        );
                                    } else {
                                        context.getSource().sendFeedback(
                                                Component.literal("[MiningTracker] Schowek nie zawiera poprawnej trasy (JSON / Base64 / XYZ).")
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
                                            Component.literal("[MiningTracker] Dodano waypoint pod stopami.")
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
                                                    Component.literal("[MiningTracker] Dodano waypoint: " + name)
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
                                            Component.literal("[MiningTracker] Trasa 3D: " + (next ? "WŁĄCZONA" : "WYŁĄCZONA"))
                                                    .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("clear")
                                .executes(context -> {
                                    MiningRouteManager.getInstance().clearRoute();
                                    MiningHudOverlay.invalidateCache();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Wyczyszczono trasę.")
                                                    .withStyle(ChatFormatting.YELLOW)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("export")
                                .executes(context -> {
                                    MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                                    routeMgr.exportToClipboard();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Skopiowano trasę \"" + routeMgr.getActiveRouteName()
                                                            + "\" (" + routeMgr.getSnapshot().waypoints().size() + " pkt) do schowka.")
                                                    .withStyle(ChatFormatting.GREEN)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(ClientCommands.literal("list")
                                .executes(context -> {
                                    MiningRouteManager routeMgr = MiningRouteManager.getInstance();
                                    context.getSource().sendFeedback(
                                            Component.literal("[MiningTracker] Profile tras: "
                                                            + String.join(", ", routeMgr.getRouteNames())
                                                            + " (aktywny: " + routeMgr.getActiveRouteName() + ")")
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
                                                    Component.literal("[MiningTracker] Zapisano trasę jako profil: " + name)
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
                                                            ? "[MiningTracker] Przełączono na profil trasy: " + name
                                                            : "[MiningTracker] Nie znaleziono profilu trasy: " + name)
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
                                                            ? "[MiningTracker] Usunięto profil trasy: " + name
                                                            : "[MiningTracker] Nie można usunąć profilu (brak nazwy lub to jedyny profil).")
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
                                            Component.literal("[MiningTracker] Zresetowano statystyki bieżącej sesji (zapisano do historii).")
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
