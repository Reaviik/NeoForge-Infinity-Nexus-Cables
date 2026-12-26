package com.Infinity.Nexus.Cables.components;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStackTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record FaceConfig(
    Direction face,
    ItemChannel item,
    FluidChannel fluid,
    EnergyChannel energy,
    RedstoneChannel redstone,
    GasChannel gas,
    EntityChannel entity
) {
    public static final Identifier AIR = Identifier.fromNamespaceAndPath("minecraft", "air");

    public enum Mode {
        INSERT, EXTRACT, DISABLED;
        public static final Codec<Mode> CODEC = enumCodec(Mode.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, Mode> STREAM_CODEC = enumStreamCodec(Mode.class);
    }

    public enum Distribution {
        NEAREST, RANDOM, ROUND_ROBIN;
        public static final Codec<Distribution> CODEC = enumCodec(Distribution.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, Distribution> STREAM_CODEC = enumStreamCodec(Distribution.class);
    }

    public enum SignalMode {
        IGNORED, HIGH, LOW;
        public static final Codec<SignalMode> CODEC = enumCodec(SignalMode.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, SignalMode> STREAM_CODEC = enumStreamCodec(SignalMode.class);
    }

    public enum Comparator {
        DIRECT, EQUAL, NOT_EQUAL, GREATER, GREATER_OR_EQUAL, LESS, LESS_OR_EQUAL;
        public static final Codec<Comparator> CODEC = enumCodec(Comparator.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, Comparator> STREAM_CODEC = enumStreamCodec(Comparator.class);
    }

    public enum Transform {
        DIRECT, NEGATE, PULSE, FLIP;
        public static final Codec<Transform> CODEC = enumCodec(Transform.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, Transform> STREAM_CODEC = enumStreamCodec(Transform.class);
    }

    public interface Filter {
        int MAX_ENTRIES = 256;

        boolean enabled();

        boolean inverted();

        boolean hasEntry();

        int entryCount();

        Identifier tag();
    }

    private static <T> List<T> mergeLegacy(List<T> values, Optional<T> legacy) {
        if (legacy.isEmpty()) {
            return values;
        }

        List<T> merged = new ArrayList<>(values.size() + 1);
        merged.addAll(values);
        merged.add(legacy.get());
        return merged;
    }

    private static List<Identifier> mergeLegacyIdentifier(List<Identifier> values, Optional<Identifier> legacy) {
        if (legacy.isEmpty() || AIR.equals(legacy.get())) {
            return values;
        }

        List<Identifier> merged = new ArrayList<>(values.size() + 1);
        merged.addAll(values);
        merged.add(legacy.get());
        return merged;
    }

    private static int readEntryCount(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > Filter.MAX_ENTRIES) {
            throw new IllegalArgumentException("Invalid filter entry count: " + count);
        }
        return count;
    }

    private static <E extends Enum<E>> Codec<E> enumCodec(Class<E> type) {
        return Codec.STRING.xmap(name -> Enum.valueOf(type, name), Enum::name);
    }

    private static <E extends Enum<E>> StreamCodec<RegistryFriendlyByteBuf, E> enumStreamCodec(Class<E> type) {
        return StreamCodec.of((buf, value) -> buf.writeUtf(value.name()), buf -> Enum.valueOf(type, buf.readUtf()));
    }

    public static final Codec<Identifier> IDENTIFIER_CODEC = Codec.STRING.xmap(
            s -> s.contains(":") ? Identifier.parse(s) : Identifier.fromNamespaceAndPath("minecraft", s),
            Identifier::toString
    );

    public record ItemFilter(
        boolean enabled,
        boolean inverted,
        List<ItemStackTemplate> items,
        Identifier tag,
        boolean nbtMatch,
        boolean ignoreDurability
    ) implements Filter {
        public static final ItemFilter DEFAULT = new ItemFilter(false, false, List.of(), AIR, false, false);

        public static final Codec<ItemFilter> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", false).forGetter(ItemFilter::enabled),
                Codec.BOOL.optionalFieldOf("inverted", false).forGetter(ItemFilter::inverted),
                Codec.list(ItemStackTemplate.CODEC).optionalFieldOf("items", List.of()).forGetter(ItemFilter::items),
                ItemStackTemplate.CODEC.optionalFieldOf("item")
                        .forGetter(filter -> Optional.<ItemStackTemplate>empty()),
                IDENTIFIER_CODEC.optionalFieldOf("tag", AIR).forGetter(ItemFilter::tag),
                Codec.BOOL.optionalFieldOf("nbtMatch", false).forGetter(ItemFilter::nbtMatch),
                Codec.BOOL.optionalFieldOf("ignoreDurability", false).forGetter(ItemFilter::ignoreDurability)
        ).apply(instance, (enabled, inverted, items, legacyItem, tag, nbtMatch, ignoreDurability) ->
                new ItemFilter(enabled, inverted, mergeLegacy(items, legacyItem), tag, nbtMatch, ignoreDurability)));

        public static final StreamCodec<RegistryFriendlyByteBuf, ItemFilter> STREAM_CODEC = StreamCodec.of(
                (buf, f) -> {
                    buf.writeBoolean(f.enabled());
                    buf.writeBoolean(f.inverted());
                    buf.writeVarInt(f.items().size());
                    for (ItemStackTemplate item : f.items()) {
                        ItemStackTemplate.STREAM_CODEC.encode(buf, item);
                    }
                    buf.writeIdentifier(f.tag());
                    buf.writeBoolean(f.nbtMatch());
                    buf.writeBoolean(f.ignoreDurability());
                },
                (buf) -> {
                    boolean enabled = buf.readBoolean();
                    boolean inverted = buf.readBoolean();
                    int count = readEntryCount(buf);
                    List<ItemStackTemplate> items = new ArrayList<>(count);
                    for (int index = 0; index < count; index++) {
                        items.add(ItemStackTemplate.STREAM_CODEC.decode(buf));
                    }
                    Identifier tag = buf.readIdentifier();
                    boolean nbtMatch = buf.readBoolean();
                    boolean ignoreDurability = buf.readBoolean();
                    return new ItemFilter(enabled, inverted, items, tag, nbtMatch, ignoreDurability);
                }
        );

        public ItemFilter {
            items = items == null ? List.of() : items.stream()
                    .filter(Objects::nonNull)
                    .map(template -> template.withCount(1))
                    .distinct()
                    .limit(Filter.MAX_ENTRIES)
                    .toList();
            tag = tag == null ? AIR : tag;
        }

        public boolean hasEntry() {
            return !items.isEmpty() || !AIR.equals(tag);
        }

        @Override
        public int entryCount() {
            return items.size();
        }

        public ItemFilter withEnabled(boolean value) {
            return new ItemFilter(value, inverted, items, tag, nbtMatch, ignoreDurability);
        }

        public ItemFilter withInverted(boolean value) {
            return new ItemFilter(enabled, value, items, tag, nbtMatch, ignoreDurability);
        }

        public ItemFilter withItems(List<ItemStackTemplate> value) {
            return new ItemFilter(enabled, inverted, value, tag, nbtMatch, ignoreDurability);
        }

        public ItemFilter withAddedItem(ItemStackTemplate value) {
            if (value == null || items.size() >= Filter.MAX_ENTRIES) {
                return this;
            }

            ItemStackTemplate template = value.withCount(1);
            if (items.contains(template)) {
                return this;
            }

            List<ItemStackTemplate> updated = new ArrayList<>(items.size() + 1);
            updated.addAll(items);
            updated.add(template);
            return withItems(updated);
        }

        public ItemFilter withAddedItem(ItemStack value) {
            return value.isEmpty()
                    ? this
                    : withAddedItem(ItemStackTemplate.fromNonEmptyStack(value.copyWithCount(1)));
        }

        public ItemFilter withoutItem(int index) {
            if (index < 0 || index >= items.size()) {
                return this;
            }

            List<ItemStackTemplate> updated = new ArrayList<>(items);
            updated.remove(index);
            return withItems(updated);
        }

        public ItemFilter withTag(Identifier value) {
            return new ItemFilter(enabled, inverted, items, value, nbtMatch, ignoreDurability);
        }

        public ItemFilter withNbtMatch(boolean value) {
            return new ItemFilter(enabled, inverted, items, tag, value, ignoreDurability);
        }

        public ItemFilter withIgnoreDurability(boolean value) {
            return new ItemFilter(enabled, inverted, items, tag, nbtMatch, value);
        }
    }

    public record FluidFilter(
        boolean enabled,
        boolean inverted,
        List<FluidStackTemplate> fluids,
        Identifier tag
    ) implements Filter {
        public static final FluidFilter DEFAULT = new FluidFilter(false, false, List.of(), AIR);

        public static final Codec<FluidFilter> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", false).forGetter(FluidFilter::enabled),
                Codec.BOOL.optionalFieldOf("inverted", false).forGetter(FluidFilter::inverted),
                Codec.list(FluidStackTemplate.CODEC).optionalFieldOf("fluids", List.of()).forGetter(FluidFilter::fluids),
                FluidStackTemplate.CODEC.optionalFieldOf("fluid")
                        .forGetter(filter -> Optional.<FluidStackTemplate>empty()),
                IDENTIFIER_CODEC.optionalFieldOf("tag", AIR).forGetter(FluidFilter::tag)
        ).apply(instance, (enabled, inverted, fluids, legacyFluid, tag) ->
                new FluidFilter(enabled, inverted, mergeLegacy(fluids, legacyFluid), tag)));

        public static final StreamCodec<RegistryFriendlyByteBuf, FluidFilter> STREAM_CODEC = StreamCodec.of(
                (buf, f) -> {
                    buf.writeBoolean(f.enabled());
                    buf.writeBoolean(f.inverted());
                    buf.writeVarInt(f.fluids().size());
                    for (FluidStackTemplate fluid : f.fluids()) {
                        FluidStackTemplate.STREAM_CODEC.encode(buf, fluid);
                    }
                    buf.writeIdentifier(f.tag());
                },
                (buf) -> {
                    boolean enabled = buf.readBoolean();
                    boolean inverted = buf.readBoolean();
                    int count = readEntryCount(buf);
                    List<FluidStackTemplate> fluids = new ArrayList<>(count);
                    for (int index = 0; index < count; index++) {
                        fluids.add(FluidStackTemplate.STREAM_CODEC.decode(buf));
                    }
                    Identifier tag = buf.readIdentifier();
                    return new FluidFilter(enabled, inverted, fluids, tag);
                }
        );

        public FluidFilter {
            fluids = fluids == null ? List.of() : fluids.stream()
                    .filter(Objects::nonNull)
                    .map(template -> template.withAmount(FluidInstance.BUCKET_VOLUME))
                    .distinct()
                    .limit(Filter.MAX_ENTRIES)
                    .toList();
            tag = tag == null ? AIR : tag;
        }

        public boolean hasEntry() {
            return !fluids.isEmpty() || !AIR.equals(tag);
        }

        @Override
        public int entryCount() {
            return fluids.size();
        }

        public FluidFilter withEnabled(boolean value) {
            return new FluidFilter(value, inverted, fluids, tag);
        }

        public FluidFilter withInverted(boolean value) {
            return new FluidFilter(enabled, value, fluids, tag);
        }

        public FluidFilter withFluids(List<FluidStackTemplate> value) {
            return new FluidFilter(enabled, inverted, value, tag);
        }

        public FluidFilter withAddedFluid(FluidStackTemplate value) {
            if (value == null || fluids.size() >= Filter.MAX_ENTRIES) {
                return this;
            }

            FluidStackTemplate template = value.withAmount(FluidInstance.BUCKET_VOLUME);
            if (fluids.contains(template)) {
                return this;
            }

            List<FluidStackTemplate> updated = new ArrayList<>(fluids.size() + 1);
            updated.addAll(fluids);
            updated.add(template);
            return withFluids(updated);
        }

        public FluidFilter withoutFluid(int index) {
            if (index < 0 || index >= fluids.size()) {
                return this;
            }

            List<FluidStackTemplate> updated = new ArrayList<>(fluids);
            updated.remove(index);
            return withFluids(updated);
        }

        public FluidFilter withTag(Identifier value) {
            return new FluidFilter(enabled, inverted, fluids, value);
        }
    }

    public record GasFilter(
        boolean enabled,
        boolean inverted,
        List<Identifier> gases,
        Identifier tag
    ) implements Filter {
        public static final GasFilter DEFAULT = new GasFilter(false, false, List.of(), AIR);

        public static final Codec<GasFilter> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", false).forGetter(GasFilter::enabled),
                Codec.BOOL.optionalFieldOf("inverted", false).forGetter(GasFilter::inverted),
                Codec.list(IDENTIFIER_CODEC).optionalFieldOf("gases", List.of()).forGetter(GasFilter::gases),
                IDENTIFIER_CODEC.optionalFieldOf("gas")
                        .forGetter(filter -> Optional.<Identifier>empty()),
                IDENTIFIER_CODEC.optionalFieldOf("tag", AIR).forGetter(GasFilter::tag)
        ).apply(instance, (enabled, inverted, gases, legacyGas, tag) ->
                new GasFilter(enabled, inverted, mergeLegacyIdentifier(gases, legacyGas), tag)));

        public static final StreamCodec<RegistryFriendlyByteBuf, GasFilter> STREAM_CODEC = StreamCodec.of(
                (buf, f) -> {
                    buf.writeBoolean(f.enabled());
                    buf.writeBoolean(f.inverted());
                    buf.writeVarInt(f.gases().size());
                    for (Identifier gas : f.gases()) {
                        buf.writeIdentifier(gas);
                    }
                    buf.writeIdentifier(f.tag());
                },
                (buf) -> {
                    boolean enabled = buf.readBoolean();
                    boolean inverted = buf.readBoolean();
                    int count = readEntryCount(buf);
                    List<Identifier> gases = new ArrayList<>(count);
                    for (int index = 0; index < count; index++) {
                        gases.add(buf.readIdentifier());
                    }
                    Identifier tag = buf.readIdentifier();
                    return new GasFilter(enabled, inverted, gases, tag);
                }
        );

        public GasFilter {
            gases = gases == null ? List.of() : gases.stream()
                    .filter(Objects::nonNull)
                    .filter(gas -> !AIR.equals(gas))
                    .distinct()
                    .limit(Filter.MAX_ENTRIES)
                    .toList();
            tag = tag == null ? AIR : tag;
        }

        public boolean hasEntry() {
            return !gases.isEmpty() || !AIR.equals(tag);
        }

        @Override
        public int entryCount() {
            return gases.size();
        }

        public GasFilter withEnabled(boolean value) {
            return new GasFilter(value, inverted, gases, tag);
        }

        public GasFilter withInverted(boolean value) {
            return new GasFilter(enabled, value, gases, tag);
        }

        public GasFilter withGases(List<Identifier> value) {
            return new GasFilter(enabled, inverted, value, tag);
        }

        public GasFilter withGas(Identifier value) {
            return withAddedGas(value);
        }

        public GasFilter withAddedGas(Identifier value) {
            if (value == null || AIR.equals(value) || gases.size() >= Filter.MAX_ENTRIES) {
                return this;
            }
            if (gases.contains(value)) {
                return this;
            }

            List<Identifier> updated = new ArrayList<>(gases.size() + 1);
            updated.addAll(gases);
            updated.add(value);
            return withGases(updated);
        }

        public GasFilter withoutGas(int index) {
            if (index < 0 || index >= gases.size()) {
                return this;
            }

            List<Identifier> updated = new ArrayList<>(gases);
            updated.remove(index);
            return withGases(updated);
        }

        public GasFilter withTag(Identifier value) {
            return new GasFilter(enabled, inverted, gases, value);
        }
    }

    public enum MobGroup {
        ALL, PASSIVE, HOSTILE;
        public static final Codec<MobGroup> CODEC = enumCodec(MobGroup.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, MobGroup> STREAM_CODEC = enumStreamCodec(MobGroup.class);
    }

    public enum AgeGroup {
        ALL, BABY, ADULT;
        public static final Codec<AgeGroup> CODEC = enumCodec(AgeGroup.class);
        public static final StreamCodec<RegistryFriendlyByteBuf, AgeGroup> STREAM_CODEC = enumStreamCodec(AgeGroup.class);
    }

    public record EntityFilter(
        boolean enabled,
        boolean inverted,
        List<Identifier> entities,
        Identifier tag,
        MobGroup mobGroup,
        AgeGroup ageGroup
    ) implements Filter {
        public static final EntityFilter DEFAULT =
                new EntityFilter(false, false, List.of(), AIR, MobGroup.ALL, AgeGroup.ALL);

        public static final Codec<EntityFilter> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", false).forGetter(EntityFilter::enabled),
                Codec.BOOL.optionalFieldOf("inverted", false).forGetter(EntityFilter::inverted),
                Codec.list(IDENTIFIER_CODEC).optionalFieldOf("entities", List.of()).forGetter(EntityFilter::entities),
                IDENTIFIER_CODEC.optionalFieldOf("entity")
                        .forGetter(filter -> Optional.<Identifier>empty()),
                IDENTIFIER_CODEC.optionalFieldOf("tag", AIR).forGetter(EntityFilter::tag),
                MobGroup.CODEC.optionalFieldOf("mobGroup", MobGroup.ALL).forGetter(EntityFilter::mobGroup),
                AgeGroup.CODEC.optionalFieldOf("ageGroup", AgeGroup.ALL).forGetter(EntityFilter::ageGroup)
        ).apply(instance, (enabled, inverted, entities, legacyEntity, tag, mobGroup, ageGroup) ->
                new EntityFilter(enabled, inverted, mergeLegacyIdentifier(entities, legacyEntity),
                        tag, mobGroup, ageGroup)));

        public static final StreamCodec<RegistryFriendlyByteBuf, EntityFilter> STREAM_CODEC = StreamCodec.of(
                (buf, f) -> {
                    buf.writeBoolean(f.enabled());
                    buf.writeBoolean(f.inverted());
                    buf.writeVarInt(f.entities().size());
                    for (Identifier entity : f.entities()) {
                        buf.writeIdentifier(entity);
                    }
                    buf.writeIdentifier(f.tag());
                    MobGroup.STREAM_CODEC.encode(buf, f.mobGroup());
                    AgeGroup.STREAM_CODEC.encode(buf, f.ageGroup());
                },
                (buf) -> {
                    boolean enabled = buf.readBoolean();
                    boolean inverted = buf.readBoolean();
                    int count = readEntryCount(buf);
                    List<Identifier> entities = new ArrayList<>(count);
                    for (int index = 0; index < count; index++) {
                        entities.add(buf.readIdentifier());
                    }
                    Identifier tag = buf.readIdentifier();
                    return new EntityFilter(enabled, inverted, entities, tag,
                            MobGroup.STREAM_CODEC.decode(buf), AgeGroup.STREAM_CODEC.decode(buf));
                }
        );

        public EntityFilter {
            entities = entities == null ? List.of() : entities.stream()
                    .filter(Objects::nonNull)
                    .filter(entity -> !AIR.equals(entity))
                    .distinct()
                    .limit(Filter.MAX_ENTRIES)
                    .toList();
            tag = tag == null ? AIR : tag;
            mobGroup = mobGroup == null ? MobGroup.ALL : mobGroup;
            ageGroup = ageGroup == null ? AgeGroup.ALL : ageGroup;
        }

        public boolean hasEntry() {
            return !entities.isEmpty() || !AIR.equals(tag);
        }

        @Override
        public int entryCount() {
            return entities.size();
        }

        public EntityFilter withEnabled(boolean value) {
            return new EntityFilter(value, inverted, entities, tag, mobGroup, ageGroup);
        }

        public EntityFilter withInverted(boolean value) {
            return new EntityFilter(enabled, value, entities, tag, mobGroup, ageGroup);
        }

        public EntityFilter withEntities(List<Identifier> value) {
            return new EntityFilter(enabled, inverted, value, tag, mobGroup, ageGroup);
        }

        public EntityFilter withEntity(Identifier value) {
            return withAddedEntity(value);
        }

        public EntityFilter withAddedEntity(Identifier value) {
            if (value == null || AIR.equals(value) || entities.size() >= Filter.MAX_ENTRIES) {
                return this;
            }
            if (entities.contains(value)) {
                return this;
            }

            List<Identifier> updated = new ArrayList<>(entities.size() + 1);
            updated.addAll(entities);
            updated.add(value);
            return withEntities(updated);
        }

        public EntityFilter withoutEntity(int index) {
            if (index < 0 || index >= entities.size()) {
                return this;
            }

            List<Identifier> updated = new ArrayList<>(entities);
            updated.remove(index);
            return withEntities(updated);
        }

        public EntityFilter withTag(Identifier value) {
            return new EntityFilter(enabled, inverted, entities, value, mobGroup, ageGroup);
        }

        public EntityFilter withMobGroup(MobGroup value) {
            return new EntityFilter(enabled, inverted, entities, tag, value, ageGroup);
        }

        public EntityFilter withAgeGroup(AgeGroup value) {
            return new EntityFilter(enabled, inverted, entities, tag, mobGroup, value);
        }
    }


    public record ItemChannel(
        boolean enabled,
        Mode mode,
        Distribution dist,
        SignalMode signal,
        int maxAmount,
        int keepHere,
        int keepAmount,
        String slots,
        ItemFilter filter
    ) {
        public static final ItemChannel DEFAULT =
                new ItemChannel(true, Mode.INSERT, Distribution.NEAREST, SignalMode.IGNORED, 0, 0, 0, "",
                        ItemFilter.DEFAULT);

        public static final Codec<ItemChannel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ItemChannel::enabled),
                Mode.CODEC.optionalFieldOf("mode", Mode.INSERT).forGetter(ItemChannel::mode),
                Distribution.CODEC.optionalFieldOf("dist", Distribution.NEAREST).forGetter(ItemChannel::dist),
                SignalMode.CODEC.optionalFieldOf("signal", SignalMode.IGNORED).forGetter(ItemChannel::signal),
                Codec.INT.optionalFieldOf("maxAmount", 0).forGetter(ItemChannel::maxAmount),
                Codec.INT.optionalFieldOf("keepHere", 0).forGetter(ItemChannel::keepHere),
                Codec.INT.optionalFieldOf("keepAmount", 0).forGetter(ItemChannel::keepAmount),
                Codec.STRING.optionalFieldOf("slots", "").forGetter(ItemChannel::slots),
                ItemFilter.CODEC.optionalFieldOf("filter", ItemFilter.DEFAULT).forGetter(ItemChannel::filter)
        ).apply(instance, ItemChannel::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ItemChannel> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBoolean(c.enabled());
                    buf.writeEnum(c.mode());
                    buf.writeEnum(c.dist());
                    buf.writeEnum(c.signal());
                    buf.writeInt(c.maxAmount());
                    buf.writeInt(c.keepHere());
                    buf.writeInt(c.keepAmount());
                    buf.writeUtf(c.slots(), 128);
                    ItemFilter.STREAM_CODEC.encode(buf, c.filter());
                },
                buf -> new ItemChannel(buf.readBoolean(), buf.readEnum(Mode.class), buf.readEnum(Distribution.class),
                        buf.readEnum(SignalMode.class), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(128),
                        ItemFilter.STREAM_CODEC.decode(buf))
        );

        public ItemChannel {
            mode = mode == null ? Mode.INSERT : mode;
            if (mode == Mode.DISABLED) {
                enabled = false;
            } else if (!enabled) {
                mode = Mode.DISABLED;
            }
            dist = dist == null ? Distribution.NEAREST : dist;
            signal = signal == null ? SignalMode.IGNORED : signal;
            maxAmount = Math.max(0, maxAmount);
            keepHere = Math.max(0, keepHere);
            keepAmount = Math.max(0, keepAmount);
            slots = slots == null ? "" : slots.trim();
            slots = slots.length() > 128 ? slots.substring(0, 128) : slots;
            filter = filter == null ? ItemFilter.DEFAULT : filter;
        }

        public ItemChannel withEnabled(boolean value) {
            return new ItemChannel(value, (value && mode == Mode.DISABLED) ? Mode.INSERT : mode, dist, signal,
                    maxAmount, keepHere, keepAmount, slots, filter);
        }

        public ItemChannel withMode(Mode value) {
            return new ItemChannel(value != Mode.DISABLED, value, dist, signal, maxAmount, keepHere, keepAmount, slots,
                    filter);
        }

        public ItemChannel withDist(Distribution value) {
            return new ItemChannel(enabled, mode, value, signal, maxAmount, keepHere, keepAmount, slots, filter);
        }

        public ItemChannel withSignal(SignalMode value) {
            return new ItemChannel(enabled, mode, dist, value, maxAmount, keepHere, keepAmount, slots, filter);
        }

        public ItemChannel withMaxAmount(int value) {
            return new ItemChannel(enabled, mode, dist, signal, value, keepHere, keepAmount, slots, filter);
        }

        public ItemChannel withKeepHere(int value) {
            return new ItemChannel(enabled, mode, dist, signal, maxAmount, value, keepAmount, slots, filter);
        }

        public ItemChannel withKeepAmount(int value) {
            return new ItemChannel(enabled, mode, dist, signal, maxAmount, keepHere, value, slots, filter);
        }

        public ItemChannel withSlots(String value) {
            return new ItemChannel(enabled, mode, dist, signal, maxAmount, keepHere, keepAmount, value, filter);
        }

        public ItemChannel withFilter(ItemFilter value) {
            return new ItemChannel(enabled, mode, dist, signal, maxAmount, keepHere, keepAmount, slots, value);
        }
    }

    public record FluidChannel(
        boolean enabled,
        Mode mode,
        Distribution dist,
        SignalMode signal,
        int maxAmount,
        int keepHere,
        int keepAmount,
        String slots,
        FluidFilter filter
    ) {
        public static final FluidChannel DEFAULT =
                new FluidChannel(true, Mode.INSERT, Distribution.NEAREST, SignalMode.IGNORED, 0, 0, 0, "",
                        FluidFilter.DEFAULT);

        public static final Codec<FluidChannel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(FluidChannel::enabled),
                Mode.CODEC.optionalFieldOf("mode", Mode.INSERT).forGetter(FluidChannel::mode),
                Distribution.CODEC.optionalFieldOf("dist", Distribution.NEAREST).forGetter(FluidChannel::dist),
                SignalMode.CODEC.optionalFieldOf("signal", SignalMode.IGNORED).forGetter(FluidChannel::signal),
                Codec.INT.optionalFieldOf("maxAmount", 0).forGetter(FluidChannel::maxAmount),
                Codec.INT.optionalFieldOf("keepHere", 0).forGetter(FluidChannel::keepHere),
                Codec.INT.optionalFieldOf("keepAmount", 0).forGetter(FluidChannel::keepAmount),
                Codec.STRING.optionalFieldOf("slots", "").forGetter(FluidChannel::slots),
                FluidFilter.CODEC.optionalFieldOf("filter", FluidFilter.DEFAULT).forGetter(FluidChannel::filter)
        ).apply(instance, FluidChannel::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, FluidChannel> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBoolean(c.enabled());
                    buf.writeEnum(c.mode());
                    buf.writeEnum(c.dist());
                    buf.writeEnum(c.signal());
                    buf.writeInt(c.maxAmount());
                    buf.writeInt(c.keepHere());
                    buf.writeInt(c.keepAmount());
                    buf.writeUtf(c.slots(), 128);
                    FluidFilter.STREAM_CODEC.encode(buf, c.filter());
                },
                buf -> new FluidChannel(buf.readBoolean(), buf.readEnum(Mode.class), buf.readEnum(Distribution.class),
                        buf.readEnum(SignalMode.class), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(128),
                        FluidFilter.STREAM_CODEC.decode(buf))
        );

        public FluidChannel {
            mode = mode == null ? Mode.INSERT : mode;
            if (mode == Mode.DISABLED) {
                enabled = false;
            } else if (!enabled) {
                mode = Mode.DISABLED;
            }
            dist = dist == null ? Distribution.NEAREST : dist;
            signal = signal == null ? SignalMode.IGNORED : signal;
            maxAmount = Math.max(0, maxAmount);
            keepHere = Math.max(0, keepHere);
            keepAmount = Math.max(0, keepAmount);
            slots = slots == null ? "" : slots.trim();
            slots = slots.length() > 128 ? slots.substring(0, 128) : slots;
            filter = filter == null ? FluidFilter.DEFAULT : filter;
        }

        public FluidChannel withEnabled(boolean value) {
            return new FluidChannel(value, (value && mode == Mode.DISABLED) ? Mode.INSERT : mode, dist, signal,
                    maxAmount, keepHere, keepAmount, slots, filter);
        }

        public FluidChannel withMode(Mode value) {
            return new FluidChannel(value != Mode.DISABLED, value, dist, signal, maxAmount, keepHere, keepAmount, slots,
                    filter);
        }

        public FluidChannel withDist(Distribution value) {
            return new FluidChannel(enabled, mode, value, signal, maxAmount, keepHere, keepAmount, slots, filter);
        }

        public FluidChannel withSignal(SignalMode value) {
            return new FluidChannel(enabled, mode, dist, value, maxAmount, keepHere, keepAmount, slots, filter);
        }

        public FluidChannel withMaxAmount(int value) {
            return new FluidChannel(enabled, mode, dist, signal, value, keepHere, keepAmount, slots, filter);
        }

        public FluidChannel withKeepHere(int value) {
            return new FluidChannel(enabled, mode, dist, signal, maxAmount, value, keepAmount, slots, filter);
        }

        public FluidChannel withKeepAmount(int value) {
            return new FluidChannel(enabled, mode, dist, signal, maxAmount, keepHere, value, slots, filter);
        }

        public FluidChannel withSlots(String value) {
            return new FluidChannel(enabled, mode, dist, signal, maxAmount, keepHere, keepAmount, value, filter);
        }

        public FluidChannel withFilter(FluidFilter value) {
            return new FluidChannel(enabled, mode, dist, signal, maxAmount, keepHere, keepAmount, slots, value);
        }
    }

    public record GasChannel(
        boolean enabled,
        Mode mode,
        Distribution dist,
        SignalMode signal,
        int maxAmount,
        GasFilter filter
    ) {
        public static final GasChannel DEFAULT =
                new GasChannel(true, Mode.INSERT, Distribution.NEAREST, SignalMode.IGNORED, 0, GasFilter.DEFAULT);

        public static final Codec<GasChannel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(GasChannel::enabled),
                Mode.CODEC.optionalFieldOf("mode", Mode.INSERT).forGetter(GasChannel::mode),
                Distribution.CODEC.optionalFieldOf("dist", Distribution.NEAREST).forGetter(GasChannel::dist),
                SignalMode.CODEC.optionalFieldOf("signal", SignalMode.IGNORED).forGetter(GasChannel::signal),
                Codec.INT.optionalFieldOf("maxAmount", 0).forGetter(GasChannel::maxAmount),
                GasFilter.CODEC.optionalFieldOf("filter", GasFilter.DEFAULT).forGetter(GasChannel::filter)
        ).apply(instance, GasChannel::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, GasChannel> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBoolean(c.enabled());
                    buf.writeEnum(c.mode());
                    buf.writeEnum(c.dist());
                    buf.writeEnum(c.signal());
                    buf.writeInt(c.maxAmount());
                    GasFilter.STREAM_CODEC.encode(buf, c.filter());
                },
                buf -> new GasChannel(buf.readBoolean(), buf.readEnum(Mode.class), buf.readEnum(Distribution.class),
                        buf.readEnum(SignalMode.class), buf.readInt(), GasFilter.STREAM_CODEC.decode(buf))
        );

        public GasChannel {
            mode = mode == null ? Mode.INSERT : mode;
            if (mode == Mode.DISABLED) {
                enabled = false;
            } else if (!enabled) {
                mode = Mode.DISABLED;
            }
            dist = dist == null ? Distribution.NEAREST : dist;
            signal = signal == null ? SignalMode.IGNORED : signal;
            maxAmount = Math.max(0, maxAmount);
            filter = filter == null ? GasFilter.DEFAULT : filter;
        }

        public GasChannel withEnabled(boolean value) {
            return new GasChannel(value, (value && mode == Mode.DISABLED) ? Mode.INSERT : mode, dist, signal,
                    maxAmount, filter);
        }

        public GasChannel withMode(Mode value) {
            return new GasChannel(value != Mode.DISABLED, value, dist, signal, maxAmount, filter);
        }

        public GasChannel withDist(Distribution value) {
            return new GasChannel(enabled, mode, value, signal, maxAmount, filter);
        }

        public GasChannel withSignal(SignalMode value) {
            return new GasChannel(enabled, mode, dist, value, maxAmount, filter);
        }

        public GasChannel withMaxAmount(int value) {
            return new GasChannel(enabled, mode, dist, signal, value, filter);
        }

        public GasChannel withFilter(GasFilter value) {
            return new GasChannel(enabled, mode, dist, signal, maxAmount, value);
        }
    }

    public record EntityChannel(
        boolean enabled,
        Mode mode,
        Distribution dist,
        SignalMode signal,
        int maxAmount,
        int keepHere,
        int keepAmount,
        int categories,
        EntityFilter filter
    ) {
        public enum Category {
            PLAYER("player", 1),
            MOB("mob", 1 << 1),
            ITEM("item", 1 << 2),
            XP("xp", 1 << 3);

            public static final int ALL = PLAYER.mask | MOB.mask | ITEM.mask | XP.mask;

            private final String key;
            private final int mask;

            Category(String key, int mask) {
                this.key = key;
                this.mask = mask;
            }

            public int mask() {
                return mask;
            }

            public boolean isEnabled(int categories) {
                return (categories & mask) != 0;
            }

            public int set(int categories, boolean value) {
                return value ? categories | mask : categories & ~mask;
            }

            public String translationKey() {
                return "jade.infinity_nexus_cables.category." + key;
            }
        }

        public static final int DEFAULT_CATEGORIES = Category.ALL;
        public static final EntityChannel DEFAULT =
                new EntityChannel(true, Mode.INSERT, Distribution.NEAREST, SignalMode.IGNORED, 0, 0, 0,
                        DEFAULT_CATEGORIES, EntityFilter.DEFAULT);

        public static final Codec<EntityChannel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(EntityChannel::enabled),
                Mode.CODEC.optionalFieldOf("mode", Mode.INSERT).forGetter(EntityChannel::mode),
                Distribution.CODEC.optionalFieldOf("dist", Distribution.NEAREST).forGetter(EntityChannel::dist),
                SignalMode.CODEC.optionalFieldOf("signal", SignalMode.IGNORED).forGetter(EntityChannel::signal),
                Codec.INT.optionalFieldOf("maxAmount", 0).forGetter(EntityChannel::maxAmount),
                Codec.INT.optionalFieldOf("keepHere", 0).forGetter(EntityChannel::keepHere),
                Codec.INT.optionalFieldOf("keepAmount", 0).forGetter(EntityChannel::keepAmount),
                Codec.INT.optionalFieldOf("categories", DEFAULT_CATEGORIES).forGetter(EntityChannel::categories),
                EntityFilter.CODEC.optionalFieldOf("filter", EntityFilter.DEFAULT).forGetter(EntityChannel::filter)
        ).apply(instance, EntityChannel::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, EntityChannel> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBoolean(c.enabled());
                    buf.writeEnum(c.mode());
                    buf.writeEnum(c.dist());
                    buf.writeEnum(c.signal());
                    buf.writeInt(c.maxAmount());
                    buf.writeInt(c.keepHere());
                    buf.writeInt(c.keepAmount());
                    buf.writeInt(c.categories());
                    EntityFilter.STREAM_CODEC.encode(buf, c.filter());
                },
                buf -> new EntityChannel(buf.readBoolean(), buf.readEnum(Mode.class), buf.readEnum(Distribution.class),
                        buf.readEnum(SignalMode.class), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                        EntityFilter.STREAM_CODEC.decode(buf))
        );

        public EntityChannel {
            mode = mode == null ? Mode.INSERT : mode;
            if (mode == Mode.DISABLED) {
                enabled = false;
            } else if (!enabled) {
                mode = Mode.DISABLED;
            }
            dist = dist == null ? Distribution.NEAREST : dist;
            signal = signal == null ? SignalMode.IGNORED : signal;
            maxAmount = Math.max(0, maxAmount);
            keepHere = Math.max(0, keepHere);
            keepAmount = Math.max(0, keepAmount);
            categories &= Category.ALL;
            filter = filter == null ? EntityFilter.DEFAULT : filter;
        }

        public EntityChannel withEnabled(boolean value) {
            return new EntityChannel(value, (value && mode == Mode.DISABLED) ? Mode.INSERT : mode, dist, signal,
                    maxAmount, keepHere, keepAmount, categories, filter);
        }

        public EntityChannel withMode(Mode value) {
            return new EntityChannel(value != Mode.DISABLED, value, dist, signal, maxAmount, keepHere, keepAmount,
                    categories, filter);
        }

        public EntityChannel withDist(Distribution value) {
            return new EntityChannel(enabled, mode, value, signal, maxAmount, keepHere, keepAmount, categories, filter);
        }

        public EntityChannel withSignal(SignalMode value) {
            return new EntityChannel(enabled, mode, dist, value, maxAmount, keepHere, keepAmount, categories, filter);
        }

        public EntityChannel withMaxAmount(int value) {
            return new EntityChannel(enabled, mode, dist, signal, value, keepHere, keepAmount, categories, filter);
        }

        public EntityChannel withKeepHere(int value) {
            return new EntityChannel(enabled, mode, dist, signal, maxAmount, value, keepAmount, categories, filter);
        }

        public EntityChannel withKeepAmount(int value) {
            return new EntityChannel(enabled, mode, dist, signal, maxAmount, keepHere, value, categories, filter);
        }

        public EntityChannel withCategories(int value) {
            return new EntityChannel(enabled, mode, dist, signal, maxAmount, keepHere, keepAmount, value, filter);
        }

        public EntityChannel withCategory(Category category, boolean value) {
            return withCategories(category.set(categories, value));
        }

        public EntityChannel withFilter(EntityFilter value) {
            return new EntityChannel(enabled, mode, dist, signal, maxAmount, keepHere, keepAmount, categories, value);
        }
    }

    public record EnergyChannel(
        boolean enabled,
        Mode mode,
        Distribution dist,
        SignalMode signal,
        int maxAmount
    ) {
        public static final EnergyChannel DEFAULT =
                new EnergyChannel(true, Mode.INSERT, Distribution.NEAREST, SignalMode.IGNORED, 0);

        public static final Codec<EnergyChannel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(EnergyChannel::enabled),
                Mode.CODEC.optionalFieldOf("mode", Mode.INSERT).forGetter(EnergyChannel::mode),
                Distribution.CODEC.optionalFieldOf("dist", Distribution.NEAREST).forGetter(EnergyChannel::dist),
                SignalMode.CODEC.optionalFieldOf("signal", SignalMode.IGNORED).forGetter(EnergyChannel::signal),
                Codec.INT.optionalFieldOf("maxAmount", 0).forGetter(EnergyChannel::maxAmount)
        ).apply(instance, EnergyChannel::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, EnergyChannel> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBoolean(c.enabled());
                    buf.writeEnum(c.mode());
                    buf.writeEnum(c.dist());
                    buf.writeEnum(c.signal());
                    buf.writeInt(c.maxAmount());
                },
                buf -> new EnergyChannel(buf.readBoolean(), buf.readEnum(Mode.class), buf.readEnum(Distribution.class),
                        buf.readEnum(SignalMode.class), buf.readInt())
        );

        public EnergyChannel {
            mode = mode == null ? Mode.INSERT : mode;
            if (mode == Mode.DISABLED) {
                enabled = false;
            } else if (!enabled) {
                mode = Mode.DISABLED;
            }
            dist = dist == null ? Distribution.NEAREST : dist;
            signal = signal == null ? SignalMode.IGNORED : signal;
            maxAmount = Math.max(0, maxAmount);
        }

        public EnergyChannel withEnabled(boolean value) {
            return new EnergyChannel(value, (value && mode == Mode.DISABLED) ? Mode.INSERT : mode, dist, signal,
                    maxAmount);
        }

        public EnergyChannel withMode(Mode value) {
            return new EnergyChannel(value != Mode.DISABLED, value, dist, signal, maxAmount);
        }

        public EnergyChannel withDist(Distribution value) {
            return new EnergyChannel(enabled, mode, value, signal, maxAmount);
        }

        public EnergyChannel withSignal(SignalMode value) {
            return new EnergyChannel(enabled, mode, dist, value, maxAmount);
        }

        public EnergyChannel withMaxAmount(int value) {
            return new EnergyChannel(enabled, mode, dist, signal, value);
        }
    }

    public record RedstoneChannel(
        boolean enabled,
        Mode mode,
        int maxAmount,
        Comparator comparator,
        Transform transform
    ) {
        public static final RedstoneChannel DEFAULT =
                new RedstoneChannel(true, Mode.INSERT, 0, Comparator.DIRECT, Transform.DIRECT);

        public static final Codec<RedstoneChannel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(RedstoneChannel::enabled),
                Mode.CODEC.optionalFieldOf("mode", Mode.INSERT).forGetter(RedstoneChannel::mode),
                Codec.INT.optionalFieldOf("maxAmount", 0).forGetter(RedstoneChannel::maxAmount),
                Comparator.CODEC.optionalFieldOf("comparator", Comparator.DIRECT).forGetter(RedstoneChannel::comparator),
                Transform.CODEC.optionalFieldOf("transform", Transform.DIRECT).forGetter(RedstoneChannel::transform)
        ).apply(instance, RedstoneChannel::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneChannel> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBoolean(c.enabled());
                    buf.writeEnum(c.mode());
                    buf.writeInt(c.maxAmount());
                    buf.writeEnum(c.comparator());
                    buf.writeEnum(c.transform());
                },
                buf -> new RedstoneChannel(buf.readBoolean(), buf.readEnum(Mode.class), buf.readInt(),
                        buf.readEnum(Comparator.class), buf.readEnum(Transform.class))
        );

        public RedstoneChannel {
            mode = mode == null ? Mode.INSERT : mode;
            if (mode == Mode.DISABLED) {
                enabled = false;
            } else if (!enabled) {
                mode = Mode.DISABLED;
            }
            maxAmount = Math.max(0, maxAmount);
            comparator = comparator == null ? Comparator.DIRECT : comparator;
            transform = transform == null ? Transform.DIRECT : transform;
        }

        public int filterSignal(int signal) {
            int value = maxAmount;
            return switch (comparator) {
                case DIRECT -> value > 0 ? Math.min(signal, value) : signal;
                case EQUAL -> signal == value ? signal : 0;
                case NOT_EQUAL -> signal != value ? signal : 0;
                case GREATER -> signal > value ? signal : 0;
                case GREATER_OR_EQUAL -> signal >= value ? signal : 0;
                case LESS -> signal < value ? signal : 0;
                case LESS_OR_EQUAL -> signal <= value ? signal : 0;
            };
        }

        public RedstoneChannel withEnabled(boolean value) {
            return new RedstoneChannel(value, (value && mode == Mode.DISABLED) ? Mode.INSERT : mode, maxAmount,
                    comparator, transform);
        }

        public RedstoneChannel withMode(Mode value) {
            return new RedstoneChannel(value != Mode.DISABLED, value, maxAmount, comparator, transform);
        }

        public RedstoneChannel withMaxAmount(int value) {
            return new RedstoneChannel(enabled, mode, value, comparator, transform);
        }

        public RedstoneChannel withComparator(Comparator value) {
            return new RedstoneChannel(enabled, mode, maxAmount, value, transform);
        }

        public RedstoneChannel withTransform(Transform value) {
            return new RedstoneChannel(enabled, mode, maxAmount, comparator, value);
        }
    }

    public static final Codec<FaceConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("face").forGetter(fc -> fc.face().name()),
            ItemChannel.CODEC.optionalFieldOf("item", ItemChannel.DEFAULT).forGetter(FaceConfig::item),
            FluidChannel.CODEC.optionalFieldOf("fluid", FluidChannel.DEFAULT).forGetter(FaceConfig::fluid),
            EnergyChannel.CODEC.optionalFieldOf("energy", EnergyChannel.DEFAULT).forGetter(FaceConfig::energy),
            RedstoneChannel.CODEC.optionalFieldOf("redstone", RedstoneChannel.DEFAULT).forGetter(FaceConfig::redstone),
            GasChannel.CODEC.optionalFieldOf("gas", GasChannel.DEFAULT).forGetter(FaceConfig::gas),
            EntityChannel.CODEC.optionalFieldOf("entity", EntityChannel.DEFAULT).forGetter(FaceConfig::entity)
    ).apply(instance, (face, item, fluid, energy, redstone, gas, entity) ->
            new FaceConfig(Direction.valueOf(face), item, fluid, energy, redstone, gas, entity)
    ));

    public static final StreamCodec<RegistryFriendlyByteBuf, FaceConfig> STREAM_CODEC = StreamCodec.of(
            (buf, fc) -> {
                buf.writeEnum(fc.face());
                ItemChannel.STREAM_CODEC.encode(buf, fc.item());
                FluidChannel.STREAM_CODEC.encode(buf, fc.fluid());
                EnergyChannel.STREAM_CODEC.encode(buf, fc.energy());
                RedstoneChannel.STREAM_CODEC.encode(buf, fc.redstone());
                GasChannel.STREAM_CODEC.encode(buf, fc.gas());
                EntityChannel.STREAM_CODEC.encode(buf, fc.entity());
            },
            (buf) -> {
                Direction face = buf.readEnum(Direction.class);
                ItemChannel item = ItemChannel.STREAM_CODEC.decode(buf);
                FluidChannel fluid = FluidChannel.STREAM_CODEC.decode(buf);
                EnergyChannel energy = EnergyChannel.STREAM_CODEC.decode(buf);
                RedstoneChannel redstone = RedstoneChannel.STREAM_CODEC.decode(buf);
                GasChannel gas = GasChannel.STREAM_CODEC.decode(buf);
                EntityChannel entity = EntityChannel.STREAM_CODEC.decode(buf);

                return new FaceConfig(face, item, fluid, energy, redstone, gas, entity);
            }
    );

    public FaceConfig {
        item = item == null ? ItemChannel.DEFAULT : item;
        fluid = fluid == null ? FluidChannel.DEFAULT : fluid;
        energy = energy == null ? EnergyChannel.DEFAULT : energy;
        redstone = redstone == null ? RedstoneChannel.DEFAULT : redstone;
        gas = gas == null ? GasChannel.DEFAULT : gas;
        entity = entity == null ? EntityChannel.DEFAULT : entity;
    }

    public static FaceConfig empty(Direction face) {
        return new FaceConfig(face, ItemChannel.DEFAULT, FluidChannel.DEFAULT, EnergyChannel.DEFAULT, RedstoneChannel.DEFAULT,
                GasChannel.DEFAULT, EntityChannel.DEFAULT);
    }

    public boolean hasTransferExtract() {
        return (item.enabled() && item.mode() == Mode.EXTRACT)
                || (fluid.enabled() && fluid.mode() == Mode.EXTRACT)
                || (energy.enabled() && energy.mode() == Mode.EXTRACT)
                || (gas.enabled() && gas.mode() == Mode.EXTRACT)
                || (entity.enabled() && entity.mode() == Mode.EXTRACT);
    }

    public boolean hasExtract() {
        return hasTransferExtract() || (redstone.enabled() && redstone.mode() == Mode.EXTRACT);
    }

    public boolean isDisabled() {
        return item.mode() == Mode.DISABLED
                || fluid.mode() == Mode.DISABLED
                || energy.mode() == Mode.DISABLED
                || redstone.mode() == Mode.DISABLED
                || gas.mode() == Mode.DISABLED
                || entity.mode() == Mode.DISABLED;
    }

    public FaceConfig withItem(ItemChannel value) {
        return new FaceConfig(face, value, fluid, energy, redstone, gas, entity);
    }

    public FaceConfig withFluid(FluidChannel value) {
        return new FaceConfig(face, item, value, energy, redstone, gas, entity);
    }

    public FaceConfig withEnergy(EnergyChannel value) {
        return new FaceConfig(face, item, fluid, value, redstone, gas, entity);
    }

    public FaceConfig withRedstone(RedstoneChannel value) {
        return new FaceConfig(face, item, fluid, energy, value, gas, entity);
    }

    public FaceConfig withGas(GasChannel value) {
        return new FaceConfig(face, item, fluid, energy, redstone, value, entity);
    }

    public FaceConfig withEntity(EntityChannel value) {
        return new FaceConfig(face, item, fluid, energy, redstone, gas, value);
    }
}

