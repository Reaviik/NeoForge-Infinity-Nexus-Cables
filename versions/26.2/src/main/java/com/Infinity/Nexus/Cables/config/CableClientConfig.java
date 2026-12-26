package com.Infinity.Nexus.Cables.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class CableClientConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue RENDER_CABLE_UNDER_FACADE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Client-side rendering options.").push("rendering");

        RENDER_CABLE_UNDER_FACADE = builder
                .comment("Render the cable model underneath facades.",
                        "Disable to show only the facade when a cable is covered.")
                .define("renderCableUnderFacade", true);

        builder.pop();

        SPEC = builder.build();
    }

    private CableClientConfig() {}

    public static boolean renderCableUnderFacade() {
        return RENDER_CABLE_UNDER_FACADE.get();
    }
}
