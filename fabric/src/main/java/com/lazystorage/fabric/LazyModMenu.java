package com.lazystorage.fabric;

import com.lazystorage.client.LazyConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Mod Menu's config button opens the mod's settings screen. Only loaded when Mod Menu is installed. */
public final class LazyModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return LazyConfigScreen::new;
    }
}
