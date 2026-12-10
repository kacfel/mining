package com.example.miningtracker.config;

import com.example.miningtracker.hud.MiningHudOverlay;
import com.example.miningtracker.tracking.MiningTrackerManager;
import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.FloatSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import dev.isxander.yacl3.api.utils.OptionUtils;
import dev.isxander.yacl3.gui.YACLScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Builds the YACL configuration screen with HUD, Prediction, and two-step Reset sections.
 */
public final class MiningTrackerConfigScreen {
    private MiningTrackerConfigScreen() {
    }

    public static Screen create(Screen parent) {
        return create(parent, false);
    }

    private static Screen create(Screen parent, boolean confirmTotalReset) {
        MiningTrackerConfig config = MiningTrackerConfig.getInstance();
        MiningTrackerManager manager = MiningTrackerManager.getInstance();

        OptionGroup hudGroup = OptionGroup.createBuilder()
                .name(Component.literal("HUD"))
                .description(OptionDescription.createBuilder()
                        .text(Component.literal("Ustawienia wyswietlania nakladki statystyk kopania."))
                        .build())
                .option(Option.<Boolean>createBuilder()
                        .name(Component.literal("Włącz HUD"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Pokazuje lub ukrywa nakładkę statystyk kopania na ekranie."))
                                .build())
                        .binding(true, config::isHudEnabled, config::setHudEnabled)
                        .controller(TickBoxControllerBuilder::create)
                        .build())
                .option(Option.<Integer>createBuilder()
                        .name(Component.literal("Pozycja X"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Poziome przesunięcie nakładki HUD w pikselach."))
                                .build())
                        .binding(10, config::getHudX, config::setHudX)
                        .controller(opt -> IntegerSliderControllerBuilder.create(opt)
                                .range(0, 1920)
                                .step(1))
                        .build())
                .option(Option.<Integer>createBuilder()
                        .name(Component.literal("Pozycja Y"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Pionowe przesunięcie nakładki HUD w pikselach."))
                                .build())
                        .binding(10, config::getHudY, config::setHudY)
                        .controller(opt -> IntegerSliderControllerBuilder.create(opt)
                                .range(0, 1080)
                                .step(1))
                        .build())
                .option(Option.<Float>createBuilder()
                        .name(Component.literal("Skala HUD"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Skala tekstu i tła nakładki HUD (0.5x - 2.0x)."))
                                .build())
                        .binding(1.0f, config::getHudScale, config::setHudScale)
                        .controller(opt -> FloatSliderControllerBuilder.create(opt)
                                .range(MiningTrackerConfig.MIN_HUD_SCALE, MiningTrackerConfig.MAX_HUD_SCALE)
                                .step(0.05f)
                                .formatValue(value -> Component.literal(String.format(Locale.ROOT, "%.2fx", value))))
                        .build())
                .option(Option.<Boolean>createBuilder()
                        .name(Component.literal("Cień czcionki"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Dodaje cień pod tekstem na nakładce HUD."))
                                .build())
                        .binding(true, config::isTextShadow, config::setTextShadow)
                        .controller(TickBoxControllerBuilder::create)
                        .build())
                .option(Option.<Boolean>createBuilder()
                        .name(Component.literal("Półprzezroczyste tło"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Rysuje ciemne półprzezroczyste tło pod statystykami HUD."))
                                .build())
                        .binding(true, config::isDrawBackground, config::setDrawBackground)
                        .controller(TickBoxControllerBuilder::create)
                        .build())
                .build();

        OptionGroup predictionGroup = OptionGroup.createBuilder()
                .name(Component.literal("Predykcja"))
                .description(OptionDescription.createBuilder()
                        .text(Component.literal("Parametry algorytmu BPH, detekcji AFK oraz filtrowania narzedzi."))
                        .build())
                .option(Option.<Integer>createBuilder()
                        .name(Component.literal("Próg AFK"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Maksymalna przerwa między blokami (2s - 30s) zaliczana jako aktywne kopanie."))
                                .build())
                        .binding(5_000, config::getIdleThresholdMs, config::setIdleThresholdMs)
                        .controller(opt -> IntegerSliderControllerBuilder.create(opt)
                                .range(MiningTrackerConfig.MIN_IDLE_THRESHOLD_MS, MiningTrackerConfig.MAX_IDLE_THRESHOLD_MS)
                                .step(500)
                                .formatValue(ms -> Component.literal(String.format(Locale.ROOT, "%.1f s", ms / 1000.0))))
                        .build())
                .option(Option.<Boolean>createBuilder()
                        .name(Component.literal("Tylko narzędzia górnicze"))
                        .description(OptionDescription.createBuilder()
                                .text(Component.literal("Zlicza bloki tylko wtedy, gdy gracz trzyma narzędzie (komponent TOOL lub kilof/łopata/siekiera)."))
                                .build())
                        .binding(false, config::isRequireMiningTool, config::setRequireMiningTool)
                        .controller(TickBoxControllerBuilder::create)
                        .build())
                .build();

        ButtonOption resetSessionButton = ButtonOption.createBuilder()
                .name(Component.literal("Resetuj bieżącą sesję"))
                .description(OptionDescription.createBuilder()
                        .text(Component.literal("Natychmiast zeruje licznik bloków sesji oraz stoper aktywnego kopania."))
                        .build())
                .text(Component.literal("Resetuj sesję"))
                .action((yaclScreen, option) -> {
                    manager.resetSession();
                    MiningHudOverlay.invalidateCache();
                })
                .build();

        ButtonOption resetTotalButton = buildTotalResetButton(parent, config, manager, confirmTotalReset);

        OptionGroup resetGroup = OptionGroup.createBuilder()
                .name(Component.literal("Reset"))
                .description(OptionDescription.createBuilder()
                        .text(Component.literal("Zerowanie licznikow sesji lub wszystkich zapisanych statystyk."))
                        .build())
                .option(resetSessionButton)
                .option(resetTotalButton)
                .build();

        return YetAnotherConfigLib.createBuilder()
                .title(Component.literal("Mining Tracker"))
                .category(ConfigCategory.createBuilder()
                        .name(Component.literal("Ustawienia"))
                        .group(hudGroup)
                        .group(predictionGroup)
                        .group(resetGroup)
                        .build())
                .save(() -> {
                    config.save();
                    MiningHudOverlay.invalidateCache();
                })
                .build()
                .generateScreen(parent);
    }

    private static ButtonOption buildTotalResetButton(
            Screen parent,
            MiningTrackerConfig config,
            MiningTrackerManager manager,
            boolean confirmTotalReset
    ) {
        if (!confirmTotalReset) {
            return ButtonOption.createBuilder()
                    .name(Component.literal("Resetuj całkowity licznik"))
                    .description(OptionDescription.createBuilder()
                            .text(Component.literal("Zeruje łączną liczbę wykopanych bloków i nadpisuje plik mining_stats.json. Wymaga drugiego kliknięcia dla potwierdzenia."))
                            .build())
                    .text(Component.literal("Wyzeruj łącznie"))
                    .action((yaclScreen, option) -> {
                        applyAndSavePending(yaclScreen, config);
                        Minecraft.getInstance().gui.setScreen(create(parent, true));
                    })
                    .build();
        }

        return ButtonOption.createBuilder()
                .name(Component.literal("UWAGA: Potwierdź reset całkowity!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .description(OptionDescription.createBuilder()
                        .text(Component.literal("Kliknij ponownie, aby nieodwracalnie wyzerować całkowity licznik bloków i nadpisać plik JSON.")
                                .withStyle(ChatFormatting.RED))
                        .build())
                .text(Component.literal("KLIKNIJ, ABY WYZEROWAĆ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .action((yaclScreen, option) -> {
                    applyAndSavePending(yaclScreen, config);
                    manager.resetTotalAndSave();
                    MiningHudOverlay.invalidateCache();
                    Minecraft.getInstance().gui.setScreen(create(parent, false));
                })
                .build();
    }

    private static void applyAndSavePending(YACLScreen yaclScreen, MiningTrackerConfig config) {
        if (yaclScreen.pendingChanges()) {
            OptionUtils.forEachOptions(yaclScreen.config, Option::applyValue);
            config.save();
            MiningHudOverlay.invalidateCache();
        }
    }
}
