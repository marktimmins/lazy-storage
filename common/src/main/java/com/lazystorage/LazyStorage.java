package com.lazystorage;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entry point shared by every loader. Loader-specific entry points call {@link #init()} and
 * wire {@link com.lazystorage.registry.ModRegistry} into their registration system.
 */
public final class LazyStorage {

    public static final String MOD_ID = "lazystorage";
    public static final String MOD_NAME = "Lazy Storage";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_NAME);

    private LazyStorage() {
    }

    public static void init() {
        LOG.info("{} initialising", MOD_NAME);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
