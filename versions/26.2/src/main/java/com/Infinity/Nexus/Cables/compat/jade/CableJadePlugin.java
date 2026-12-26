package com.Infinity.Nexus.Cables.compat.jade;

import com.Infinity.Nexus.Cables.CableEventHandler;
import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

import java.util.Locale;

@WailaPlugin
public final class CableJadePlugin implements IWailaPlugin {
    private static final Identifier CABLE_UID =
            Identifier.fromNamespaceAndPath(InfinityNexusCables.MOD_ID, "cable");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(new CableComponentProvider(), CableBlock.class);
    }

    private static final class CableComponentProvider implements IBlockComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!(accessor.getBlockEntity() instanceof CableBlockEntity cable)) {
                return;
            }

            tooltip.add(Component.translatable("jade.infinity_nexus_cables.tier", cable.getCableTier().name())
                    .withStyle(ChatFormatting.GOLD));

            Direction faceDir = CableEventHandler.resolveTargetFace(accessor.getBlockState(),
                    accessor.getPosition(), accessor.getHitResult());
            if (faceDir == null || !accessor.getBlockState().getValue(CableBlock.getProperty(faceDir))) {
                return;
            }

            FaceConfig face = cable.getFaceConfig(faceDir);
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.face",
                            Component.translatable("jade.infinity_nexus_cables.direction."
                                    + faceDir.getSerializedName()))
                    .withStyle(ChatFormatting.GRAY));

            boolean details = accessor.showDetails();
            switch (cable.getCableType()) {
                case ITEM -> addChannel(tooltip, "item", face.item().enabled(), face.item().mode(), face.item().dist(),
                        face.item().signal(), face.item().maxAmount(), face.item().keepHere(),
                        face.item().keepAmount(), face.item().slots(), itemFilter(face.item().filter()), true);
                case FLUID -> addChannel(tooltip, "fluid", face.fluid().enabled(), face.fluid().mode(),
                        face.fluid().dist(), face.fluid().signal(), face.fluid().maxAmount(),
                        face.fluid().keepHere(), face.fluid().keepAmount(), face.fluid().slots(),
                        fluidFilter(face.fluid().filter()), true);
                case ENERGY -> addChannel(tooltip, "energy", face.energy().enabled(), face.energy().mode(),
                        face.energy().dist(), face.energy().signal(), face.energy().maxAmount(), 0, 0, "", null, true);
                case REDSTONE -> addRedstone(tooltip, face.redstone().enabled(), face.redstone().mode(),
                        face.redstone().maxAmount(), face.redstone().comparator(), face.redstone().transform(), true);
                case GAS -> addChannel(tooltip, "gas", face.gas().enabled(), face.gas().mode(), face.gas().dist(),
                        face.gas().signal(), face.gas().maxAmount(), 0, 0, "", gasFilter(face.gas().filter()), true);
                case ENTITY -> addEntity(tooltip, face.entity(), true);
                case UNIVERSAL -> {
                    addChannel(tooltip, "item", face.item().enabled(), face.item().mode(), face.item().dist(),
                            face.item().signal(), face.item().maxAmount(), face.item().keepHere(),
                            face.item().keepAmount(), face.item().slots(), itemFilter(face.item().filter()), details);
                    addChannel(tooltip, "fluid", face.fluid().enabled(), face.fluid().mode(), face.fluid().dist(),
                            face.fluid().signal(), face.fluid().maxAmount(), face.fluid().keepHere(),
                            face.fluid().keepAmount(), face.fluid().slots(),
                            fluidFilter(face.fluid().filter()), details);
                    addChannel(tooltip, "energy", face.energy().enabled(), face.energy().mode(), face.energy().dist(),
                            face.energy().signal(), face.energy().maxAmount(), 0, 0, "", null, details);
                    addRedstone(tooltip, face.redstone().enabled(), face.redstone().mode(),
                            face.redstone().maxAmount(), face.redstone().comparator(), face.redstone().transform(),
                            details);
                    addChannel(tooltip, "gas", face.gas().enabled(), face.gas().mode(), face.gas().dist(),
                            face.gas().signal(), face.gas().maxAmount(), 0, 0, "",
                            gasFilter(face.gas().filter()), details);
                    addEntity(tooltip, face.entity(), details);
                }
            }
        }

        @Override
        public Identifier getUid() {
            return CABLE_UID;
        }
    }

    private static void addChannel(ITooltip tooltip, String channel, boolean enabled, FaceConfig.Mode mode,
                                   FaceConfig.Distribution distribution, FaceConfig.SignalMode signal,
                                   int maxAmount, int keepHere, int keepAmount, String slots, Component filter,
                                   boolean details) {
        MutableComponent line = Component.translatable("jade.infinity_nexus_cables.channel." + channel)
                .withStyle(ChatFormatting.AQUA);
        if (!enabled) {
            tooltip.add(line.append(": ")
                    .append(Component.translatable("jade.infinity_nexus_cables.disabled")
                            .withStyle(ChatFormatting.DARK_GRAY)));
            return;
        }

        line.append(": ").append(value(mode.name()));
        if (mode == FaceConfig.Mode.EXTRACT) {
            line.append(" / ").append(value(distribution.name()));
        }
        tooltip.add(line);

        if (!details) {
            return;
        }
        if (signal != FaceConfig.SignalMode.IGNORED) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.signal", value(signal.name()))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (maxAmount > 0) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.limit", maxAmount)
                    .withStyle(ChatFormatting.GRAY));
        }
        if (keepHere > 0) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.keep_here", keepHere)
                    .withStyle(ChatFormatting.GRAY));
        }
        if (keepAmount > 0) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.keep", keepAmount)
                    .withStyle(ChatFormatting.GRAY));
        }
        if (slots != null && !slots.isBlank()) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.slots", slots)
                    .withStyle(ChatFormatting.GRAY));
        }
        if (filter != null) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.filter", filter)
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private static void addEntity(ITooltip tooltip, FaceConfig.EntityChannel channel, boolean details) {
        MutableComponent line = Component.translatable("jade.infinity_nexus_cables.channel.entity")
                .withStyle(ChatFormatting.AQUA);
        if (!channel.enabled()) {
            tooltip.add(line.append(": ")
                    .append(Component.translatable("jade.infinity_nexus_cables.disabled")
                            .withStyle(ChatFormatting.DARK_GRAY)));
            return;
        }

        line.append(": ").append(value(channel.mode().name()));
        if (channel.mode() == FaceConfig.Mode.EXTRACT) {
            line.append(" / ").append(value(channel.dist().name()));
        }
        tooltip.add(line);

        if (!details) {
            return;
        }
        if (channel.signal() != FaceConfig.SignalMode.IGNORED) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.signal", value(channel.signal().name()))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (channel.maxAmount() > 0) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.limit", channel.maxAmount())
                    .withStyle(ChatFormatting.GRAY));
        }
        if (channel.keepHere() > 0) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.keep_here", channel.keepHere())
                    .withStyle(ChatFormatting.GRAY));
        }
        if (channel.keepAmount() > 0) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.keep", channel.keepAmount())
                    .withStyle(ChatFormatting.GRAY));
        }

        MutableComponent categories = Component.empty();
        boolean firstCategory = true;
        for (FaceConfig.EntityChannel.Category category : FaceConfig.EntityChannel.Category.values()) {
            if (!category.isEnabled(channel.categories())) continue;
            if (!firstCategory) categories.append(", ");
            categories.append(Component.translatable(category.translationKey()));
            firstCategory = false;
        }
        tooltip.add(Component.translatable("jade.infinity_nexus_cables.categories", categories)
                .withStyle(ChatFormatting.GRAY));

        FaceConfig.EntityFilter entityFilter = channel.filter();
        if (entityFilter.mobGroup() != FaceConfig.MobGroup.ALL) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.mob_group",
                            value(entityFilter.mobGroup().name()))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (entityFilter.ageGroup() != FaceConfig.AgeGroup.ALL) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.age_group",
                            value(entityFilter.ageGroup().name()))
                    .withStyle(ChatFormatting.GRAY));
        }

        Component filter = entityFilter(entityFilter);
        if (filter != null) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.filter", filter)
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private static void addRedstone(ITooltip tooltip, boolean enabled, FaceConfig.Mode mode, int maxAmount,
                                    FaceConfig.Comparator comparator, FaceConfig.Transform transform,
                                    boolean details) {
        MutableComponent line = Component.translatable("jade.infinity_nexus_cables.channel.redstone")
                .withStyle(ChatFormatting.AQUA);
        if (!enabled) {
            tooltip.add(line.append(": ")
                    .append(Component.translatable("jade.infinity_nexus_cables.disabled")
                            .withStyle(ChatFormatting.DARK_GRAY)));
            return;
        }

        tooltip.add(line.append(": ").append(value(mode.name())));
        if (!details) {
            return;
        }
        if (maxAmount > 0) {
            String key = comparator == FaceConfig.Comparator.DIRECT
                    ? "jade.infinity_nexus_cables.limit"
                    : "jade.infinity_nexus_cables.threshold";
            tooltip.add(Component.translatable(key, maxAmount).withStyle(ChatFormatting.GRAY));
        }
        if (comparator != FaceConfig.Comparator.DIRECT) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.comparator", value(comparator.name()))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (transform != FaceConfig.Transform.DIRECT) {
            tooltip.add(Component.translatable("jade.infinity_nexus_cables.transform", value(transform.name()))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private static Component itemFilter(FaceConfig.ItemFilter filter) {
        if (!filter.enabled()) {
            return null;
        }

        MutableComponent line = filterState(filter.inverted());
        if (!FaceConfig.AIR.equals(filter.tag())) {
            return line.append(" ").append(Component.literal("#" + filter.tag()).withStyle(ChatFormatting.GRAY));
        }
        if (!filter.items().isEmpty()) {
            return line.append(" ").append(filter.items().getFirst().create().getHoverName())
                    .append(entryCount(filter.items().size()));
        }
        return line.append(" ").append(anyEntry());
    }

    private static Component fluidFilter(FaceConfig.FluidFilter filter) {
        if (!filter.enabled()) {
            return null;
        }

        MutableComponent line = filterState(filter.inverted());
        if (!FaceConfig.AIR.equals(filter.tag())) {
            return line.append(" ").append(Component.literal("#" + filter.tag()).withStyle(ChatFormatting.GRAY));
        }
        if (!filter.fluids().isEmpty()) {
            return line.append(" ").append(filter.fluids().getFirst().create().getHoverName())
                    .append(entryCount(filter.fluids().size()));
        }
        return line.append(" ").append(anyEntry());
    }

    private static Component entityFilter(FaceConfig.EntityFilter filter) {
        if (!filter.enabled()) {
            return null;
        }

        MutableComponent line = filterState(filter.inverted());
        if (!FaceConfig.AIR.equals(filter.tag())) {
            return line.append(" ").append(Component.literal("#" + filter.tag()).withStyle(ChatFormatting.GRAY));
        }
        if (!filter.entities().isEmpty()) {
            return line.append(" ").append(Component.literal(filter.entities().getFirst().toString())
                    .withStyle(ChatFormatting.GRAY))
                    .append(entryCount(filter.entities().size()));
        }
        return line.append(" ").append(anyEntry());
    }

    private static Component gasFilter(FaceConfig.GasFilter filter) {
        if (!filter.enabled()) {
            return null;
        }

        MutableComponent line = filterState(filter.inverted());
        if (!FaceConfig.AIR.equals(filter.tag())) {
            return line.append(" ").append(Component.literal("#" + filter.tag()).withStyle(ChatFormatting.GRAY));
        }
        if (!filter.gases().isEmpty()) {
            return line.append(" ").append(Component.literal(filter.gases().getFirst().toString())
                    .withStyle(ChatFormatting.GRAY))
                    .append(entryCount(filter.gases().size()));
        }
        return line.append(" ").append(anyEntry());
    }

    private static Component entryCount(int size) {
        return size > 1
                ? Component.literal(" +" + (size - 1)).withStyle(ChatFormatting.DARK_GRAY)
                : Component.empty();
    }

    private static MutableComponent filterState(boolean inverted) {
        return Component.translatable(inverted
                ? "jade.infinity_nexus_cables.filter.deny"
                : "jade.infinity_nexus_cables.filter.allow")
                .withStyle(inverted ? ChatFormatting.RED : ChatFormatting.GREEN);
    }

    private static Component anyEntry() {
        return Component.translatable("jade.infinity_nexus_cables.filter.any")
                .withStyle(ChatFormatting.DARK_GRAY);
    }

    private static Component value(String value) {
        return Component.literal(value.toLowerCase(Locale.ROOT).replace('_', ' '))
                .withStyle(ChatFormatting.WHITE);
    }
}
