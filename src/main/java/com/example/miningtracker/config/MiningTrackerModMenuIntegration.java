package com.example.miningtracker.config;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Integrates the YACL settings screen with ModMenu.
 */
public final class MiningTrackerModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return MiningTrackerConfigScreen::create;
    }
}
