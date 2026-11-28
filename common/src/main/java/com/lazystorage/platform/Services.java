package com.lazystorage.platform;

import com.lazystorage.LazyStorage;
import com.lazystorage.platform.services.IPlatformHelper;

import java.util.ServiceLoader;

/**
 * Loader-specific services for common code, found with Java's {@link ServiceLoader}: each loader lists its
 * implementation in {@code META-INF/services/com.lazystorage.platform.services.IPlatformHelper}.
 */
public final class Services {

    /** The running loader's {@link IPlatformHelper} (NeoForge or Fabric). */
    public static final IPlatformHelper PLATFORM = load(IPlatformHelper.class);

    private Services() {
    }

    private static <T> T load(Class<T> clazz) {

        final T loadedService = ServiceLoader.load(clazz)
                .findFirst()
                .orElseThrow(() -> new NullPointerException("Failed to load service for " + clazz.getName()));
        LazyStorage.LOG.debug("Loaded {} for service {}", loadedService, clazz);
        return loadedService;
    }
}