package com.Infinity.Nexus.Cables.config;

import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class CableConfig {
    public static final ModConfigSpec SPEC;

    private static final Map<CableType, ModConfigSpec.ConfigValue<List<? extends Integer>>> HOPS = new EnumMap<>(CableType.class);
    private static final Map<CableType, ModConfigSpec.ConfigValue<List<? extends Integer>>> TICKS = new EnumMap<>(CableType.class);
    private static final Map<CableType, ModConfigSpec.ConfigValue<List<? extends Integer>>> TRANSFER_AMOUNT = new EnumMap<>(CableType.class);
    private static final Map<CableType, ModConfigSpec.ConfigValue<List<? extends Integer>>> OPERATIONS_PER_CYCLE = new EnumMap<>(CableType.class);
    private static final Map<CableType, List<TierDefaults>> DEFAULTS = createDefaults();
    private static final List<Double> ENTITY_WIDTH_DEFAULTS = List.of(1.0D, 1.5D, 2.5D, 4.0D);
    private static final List<Double> ENTITY_HEIGHT_DEFAULTS = List.of(2.0D, 2.5D, 3.0D, 4.0D);
    private static final List<Integer> ENTITY_SCAN_RADIUS_DEFAULTS = List.of(1, 1, 1, 1);

    private static ModConfigSpec.ConfigValue<List<? extends Double>> entityMaxWidth;
    private static ModConfigSpec.ConfigValue<List<? extends Double>> entityMaxHeight;
    private static ModConfigSpec.BooleanValue entityExtractOnlyConnectedBlock;
    private static ModConfigSpec.ConfigValue<List<? extends Integer>> entityExtractScanRadius;
    private static ModConfigSpec.ConfigValue<List<? extends String>> entityBlockedEntities;
    private static ModConfigSpec.BooleanValue entityTransferBosses;
    private static ModConfigSpec.BooleanValue entityTransferPlayers;
    private static ModConfigSpec.BooleanValue entityTransferNamed;

    private static List<? extends String> cachedBlockedRaw;
    private static Set<Identifier> cachedBlocked = Set.of();


    private static final ModConfigSpec.BooleanValue CAULDRON_FLUID_INTERACTION;
    private static final ModConfigSpec.BooleanValue BEEHIVE_HONEY_INTERACTION;
    private static final ModConfigSpec.BooleanValue COVERS_ENABLED;
    private static final ModConfigSpec.BooleanValue AUTO_RECONNECT_RETRY;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        for (CableType type : CableType.COMMON) {
            String typeName = type.name().toLowerCase(Locale.ROOT);
            List<TierDefaults> defaults = DEFAULTS.get(type);
            builder.comment("Settings for " + typeName + " cables. Arrays are indexed by tier: [T1, T2, T3, T4].")
                    .push(typeName);

            HOPS.put(type, builder
                    .comment("Maximum network distance in cable hops per tier.")
                    .defineList("hops", hops(defaults),
                            value -> value instanceof Integer i && i > 0));

            TICKS.put(type, builder
                    .comment("Ticks between transfer cycles per tier.")
                    .defineList("ticks", ticks(defaults),
                            value -> value instanceof Integer i && i > 0));

            if (type != CableType.REDSTONE) {
                TRANSFER_AMOUNT.put(type, builder
                        .comment("Maximum amount transferred per operation per tier (items, mB, FE or chemical units depending on the cable type).")
                        .defineList("transferAmount", transferAmounts(defaults),
                                value -> value instanceof Integer i && i > 0));

                OPERATIONS_PER_CYCLE.put(type, builder
                        .comment("Transfer operations executed per cycle per tier.")
                        .defineList("operationsPerCycle", operationsPerCycle(defaults),
                                value -> value instanceof Integer i && i > 0));
            }

            if (type == CableType.ENTITY) {
                entityMaxWidth = builder
                        .comment("Maximum entity width in blocks allowed through this entity cable tier.")
                        .defineList("maxWidth", ENTITY_WIDTH_DEFAULTS,
                                value -> value instanceof Number n && n.doubleValue() > 0.0D);

                entityMaxHeight = builder
                        .comment("Maximum entity height in blocks allowed through this entity cable tier.")
                        .defineList("maxHeight", ENTITY_HEIGHT_DEFAULTS,
                                value -> value instanceof Number n && n.doubleValue() > 0.0D);

                entityExtractOnlyConnectedBlock = builder
                        .comment("Only extract entities standing in the connected block cell (including water and occupied cells).",
                                "Disable this to use extractScanRadius for nearby pickup.")
                        .define("extractOnlyConnectedBlock", true);

                entityExtractScanRadius = builder
                        .comment("Entity scan radius per tier when extractOnlyConnectedBlock is false.",
                                "0 scans only the adjacent air block; 1 scans a 3x3x3 area around it.")
                        .defineList("extractScanRadius", ENTITY_SCAN_RADIUS_DEFAULTS,
                                value -> value instanceof Integer i && i >= 0);

                entityBlockedEntities = builder
                        .comment("Entity IDs that never move through entity cables.",
                                "Use namespace:path entries, for example minecraft:zombie.")
                        .defineListAllowEmpty("blockedEntities", List.of(),
                                value -> value instanceof String s && !s.isBlank());

                entityTransferBosses = builder
                        .comment("Allow boss entities through entity cables.")
                        .define("transferBosses", true);

                entityTransferPlayers = builder
                        .comment("Allow players through entity cables.")
                        .define("transferPlayers", true);

                entityTransferNamed = builder
                        .comment("Allow entities with a custom name through entity cables.")
                        .define("transferNamed", true);
            }

            builder.pop();
        }

        builder.comment("Interactions with blocks that require special handling.")
                .push("features");

        CAULDRON_FLUID_INTERACTION = builder
                .comment("Allow fluid cables to move fluids into and out of cauldrons. Only fluids with a bucket item are allowed.")
                .define("cauldronFluidInteraction", true);

        BEEHIVE_HONEY_INTERACTION = builder
                .comment("Allow item cables to extract honeycomb from beehives and bee nests, one honeycomb per honey level.")
                .define("beehiveHoneyInteraction", true);

        COVERS_ENABLED = builder
                .comment("Allow players to copy blocks into facades and apply them to cables. Existing facades can still be removed.")
                .define("coversEnabled", true);

        AUTO_RECONNECT_RETRY = builder
                .comment("Periodically re-check disconnected cable faces next to non-cable blocks, so cables reconnect when capabilities become available later, for example on multiblock members without block entities.",
                        "Disable to only update connections on block or neighbor changes.")
                .define("autoReconnectRetry", true);

        builder.pop();

        SPEC = builder.build();
    }

    private CableConfig() {}

    public static int ticks(CableType cableType, CableType channel, CableTier tier) {
        CableType configType = configType(cableType, channel);
        return valueAt(TICKS.get(configType), tier, defaultsFor(configType, tier).ticks());
    }

    public static int transferAmount(CableType cableType, CableType channel, CableTier tier) {
        CableType configType = configType(cableType, channel);
        return valueAt(TRANSFER_AMOUNT.get(configType), tier, defaultsFor(configType, tier).transferAmount());
    }

    public static int operationsPerTick(CableType cableType, CableType channel, CableTier tier) {
        CableType configType = configType(cableType, channel);
        return valueAt(OPERATIONS_PER_CYCLE.get(configType), tier, defaultsFor(configType, tier).operationsPerCycle());
    }

    public static int hops(CableType cableType, CableType channel, CableTier tier) {
        CableType configType = configType(cableType, channel);
        return valueAt(HOPS.get(configType), tier, defaultsFor(configType, tier).hops());
    }

    public static int maxHops(CableType cableType, CableTier tier) {
        if (cableType != CableType.UNIVERSAL) {
            return hops(cableType, cableType, tier);
        }

        int max = 0;
        for (CableType channel : CableType.TRANSFER) {
            max = Math.max(max, hops(cableType, channel, tier));
        }
        return max;
    }

    public static double entityMaxWidth(CableTier tier) {
        return valueAtDouble(entityMaxWidth, tier, defaultAt(ENTITY_WIDTH_DEFAULTS, tier));
    }

    public static double entityMaxHeight(CableTier tier) {
        return valueAtDouble(entityMaxHeight, tier, defaultAt(ENTITY_HEIGHT_DEFAULTS, tier));
    }

    public static boolean entityExtractOnlyConnectedBlock() {
        return entityExtractOnlyConnectedBlock.get();
    }

    public static int entityExtractScanRadius(CableTier tier) {
        return Math.max(0, valueAt(entityExtractScanRadius, tier, 1));
    }

    public static boolean entityBlocked(Identifier id) {
        List<? extends String> raw = entityBlockedEntities.get();
        if (raw != cachedBlockedRaw) {
            cachedBlockedRaw = raw;
            Set<Identifier> parsed = new HashSet<>();
            for (String value : raw) {
                try {
                    parsed.add(value.contains(":")
                            ? Identifier.parse(value)
                            : Identifier.fromNamespaceAndPath("minecraft", value));
                } catch (RuntimeException ignored) {
                }
            }
            cachedBlocked = Set.copyOf(parsed);
        }
        return cachedBlocked.contains(id);
    }

    public static boolean entityTransferBosses() {
        return entityTransferBosses.get();
    }

    public static boolean entityTransferPlayers() {
        return entityTransferPlayers.get();
    }

    public static boolean entityTransferNamed() {
        return entityTransferNamed.get();
    }

    public static boolean cauldronFluidInteraction() {
        return CAULDRON_FLUID_INTERACTION.get();
    }

    public static boolean beehiveHoneyInteraction() {
        return BEEHIVE_HONEY_INTERACTION.get();
    }

    public static boolean coversEnabled() {
        return COVERS_ENABLED.get();
    }

    public static boolean autoReconnectRetry() {
        return AUTO_RECONNECT_RETRY.get();
    }

    private static CableType configType(CableType cableType, CableType channel) {
        if (cableType == CableType.UNIVERSAL) {
            return channel == CableType.UNIVERSAL ? CableType.ITEM : channel;
        }
        return cableType;
    }

    private static int valueAt(ModConfigSpec.ConfigValue<List<? extends Integer>> value, CableTier tier, int fallback) {
        if (value == null) return fallback;

        List<? extends Integer> list = value.get();
        int index = tier.ordinal();
        if (index >= list.size()) return fallback;

        Integer result = list.get(index);
        return result != null ? result : fallback;
    }

    private static double valueAtDouble(ModConfigSpec.ConfigValue<List<? extends Double>> value, CableTier tier, double fallback) {
        if (value == null) return fallback;

        List<? extends Double> list = value.get();
        int index = tier.ordinal();
        if (index >= list.size()) return fallback;

        Double result = list.get(index);
        return result != null ? result : fallback;
    }

    private static double defaultAt(List<Double> defaults, CableTier tier) {
        int index = Math.min(Math.max(tier.ordinal(), 0), defaults.size() - 1);
        return defaults.get(index);
    }

    private static TierDefaults defaultsFor(CableType type, CableTier tier) {
        List<TierDefaults> defaults = DEFAULTS.get(type);
        if (defaults == null || defaults.isEmpty()) return new TierDefaults(20, 8, 1, 64);

        int index = Math.min(Math.max(tier.ordinal(), 0), defaults.size() - 1);
        return defaults.get(index);
    }

    private static List<Integer> hops(List<TierDefaults> defaults) {
        return defaults.stream().map(TierDefaults::hops).toList();
    }

    private static List<Integer> ticks(List<TierDefaults> defaults) {
        return defaults.stream().map(TierDefaults::ticks).toList();
    }

    private static List<Integer> transferAmounts(List<TierDefaults> defaults) {
        return defaults.stream().map(TierDefaults::transferAmount).toList();
    }

    private static List<Integer> operationsPerCycle(List<TierDefaults> defaults) {
        return defaults.stream().map(TierDefaults::operationsPerCycle).toList();
    }

    private static Map<CableType, List<TierDefaults>> createDefaults() {
        Map<CableType, List<TierDefaults>> defaults = new EnumMap<>(CableType.class);

        defaults.put(CableType.ITEM, List.of(
                new TierDefaults(20, 8, 1, 64),
                new TierDefaults(15, 16, 1, 64),
                new TierDefaults(10, 32, 1, 64),
                new TierDefaults(5, 64, 1, 64)));

        defaults.put(CableType.FLUID, List.of(
                new TierDefaults(20, 1000, 1, 64),
                new TierDefaults(15, 2000, 1, 64),
                new TierDefaults(10, 4000, 1, 64),
                new TierDefaults(5, 8000, 1, 64)));

        defaults.put(CableType.ENERGY, List.of(
                new TierDefaults(20, 1000, 1, 64),
                new TierDefaults(15, 4000, 1, 64),
                new TierDefaults(10, 16000, 1, 64),
                new TierDefaults(5, 64000, 1, 64)));

        defaults.put(CableType.REDSTONE, List.of(
                new TierDefaults(20, 0, 1, 64),
                new TierDefaults(15, 0, 1, 64),
                new TierDefaults(10, 0, 1, 64),
                new TierDefaults(5, 0, 1, 64)));

        defaults.put(CableType.GAS, List.of(
                new TierDefaults(20, 1000, 1, 64),
                new TierDefaults(15, 2000, 1, 64),
                new TierDefaults(10, 4000, 1, 64),
                new TierDefaults(5, 8000, 1, 64)));

        defaults.put(CableType.ENTITY, List.of(
                new TierDefaults(20, 1, 1, 64),
                new TierDefaults(15, 2, 1, 64),
                new TierDefaults(10, 4, 1, 64),
                new TierDefaults(5, 8, 1, 64)));

        return defaults;
    }

    private record TierDefaults(int ticks, int transferAmount, int operationsPerCycle, int hops) {}
}
