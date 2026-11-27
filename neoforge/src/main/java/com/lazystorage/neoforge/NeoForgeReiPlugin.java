package com.lazystorage.neoforge;

import com.lazystorage.integration.rei.LazyReiPlugin;
import me.shedaniel.rei.forge.REIPluginClient;

/** Lets REI on NeoForge find {@link LazyReiPlugin} (Fabric uses the {@code rei_client} entrypoint). */
@REIPluginClient
public class NeoForgeReiPlugin extends LazyReiPlugin {
}
