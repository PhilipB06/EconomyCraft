package com.reazip.economycraft.util;

import net.minecraft.SharedConstants;

final class VersionCompat {
    private VersionCompat() {}

    static String minecraftVersion() {
        return SharedConstants.getCurrentVersion().getName();
    }
}
