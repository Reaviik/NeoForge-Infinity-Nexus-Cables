package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.InfinityNexusCables;
import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.components.SlotSelection;
import com.Infinity.Nexus.Cables.networking.HopsRequestPacket;
import com.Infinity.Nexus.Cables.networking.HopsResponsePacket;
import com.Infinity.Nexus.Cables.networking.SetFaceConfigPacket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidStackTemplate;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;

public class CableConfigScreen extends Screen {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "textures/gui/cables_gui.png");

    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 166;
    private static final int GRID_LEFT = 8;
    private static final int GRID_TOP = 9;
    private static final int GRID_PITCH = 20;
    private static final int BUTTON_SIZE = 18;
    private static final int FIELD_LEFT = 71;
    private static final int FIELD_WIDTH = 96;
    private static final int FIELD_GAP = 2;
    private static final int AMOUNT_FIELD_WIDTH = (FIELD_WIDTH - 3 * FIELD_GAP) / 4;
    private static final int FIELD_HEIGHT = 18;
    private static final int SLOT_SIZE = 18;
    private static final int INVENTORY_LEFT = 7;
    private static final int INVENTORY_TOP = 83;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int INVENTORY_ROWS = 4;
    private static final int HOTBAR_OFFSET = 4;
    private static final int TAB_HEIGHT = 14;
    private static final int PAGINATION_TOP = GRID_TOP + 3 * GRID_PITCH;
    private static final int PAGINATION_HEIGHT = 12;
    private static final int FACE_BUTTON_LEFT = 162;
    private static final int FACE_BUTTON_TOP = -10;
    private static final int FACE_BUTTON_WIDTH = 8;
    private static final int FACE_BUTTON_HEIGHT = 9;
    private static final int HOPS_COLUMNS = 4;
    private static final int HOPS_COLUMN_GAP = 2;
    private static final int HOPS_PANEL_WIDTH =
            HOPS_COLUMNS * BUTTON_SIZE + (HOPS_COLUMNS - 1) * HOPS_COLUMN_GAP + 4;
    private static final int HOPS_PANEL_GAP = 4;
    private static final int HOPS_VISIBLE_ROWS = 7;
    private static final int HOPS_PANEL_BG = 0xDD10151C;
    private static final int HOPS_PANEL_LINE = 0xFF2A3340;
    private static final int FILTER_PIN_SIZE = 3;
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final int ERROR_TEXT_COLOR = 0xFFFF5555;
    private static final int SLOT_BORDER = 0xFF373737;
    private static final int SLOT_FILL = 0xFF494949;
    private static final int SLOT_HOVER = 0x40FFFFFF;
    private static final int SLOT_READY_BORDER = 0xFF55FF55;
    private static final int HIGHLIGHT_BORDER = 0xFF55AA55;
    private static final int DISABLED_OVERLAY = 0x99000000;
    private static final long TAG_SAVE_DELAY_MS = 300L;

    private record IconButton(Button button, Supplier<ItemStack> icon, Supplier<Component> text,
                              Supplier<Boolean> highlight) {}

    private record FilterListEntry(ItemStack icon, Component text, Component tooltip) {}

    private enum Page { ITEM, FLUID, ENERGY, REDSTONE, GAS, ENTITY }

    private final CableBlockEntity blockEntity;
    private final BlockPos blockPos;
    private final List<IconButton> iconButtons = new ArrayList<>();
    private Direction face;

    private FaceConfig config;
    private Page currentPage = Page.ITEM;
    private List<Page> pages = List.of(Page.ITEM);
    private Button filterToggle;
    private Button durabilityButton;
    private Button faceButton;
    private Button hopsButton;
    private EditBox tagBox;
    private ItemStack pendingFilter = ItemStack.EMPTY;
    private boolean loading;
    private boolean tagSavePending;
    private long tagSaveAt;
    private int leftPos;
    private int topPos;
    private int filterSlotX = -1;
    private int filterSlotY = -1;
    private int filterPinX = -1;
    private int filterPinY = -1;
    private boolean showFilter;
    private int filterScroll;
    private boolean shiftDown;
    private boolean showHops;
    private boolean hopsLoading;
    private int hopsCurrent;
    private int hopsMax;
    private int hopsScroll;
    private List<HopsResponsePacket.Destination> hopsDestinations = List.of();

    public CableConfigScreen(CableBlockEntity blockEntity, Direction face) {
        super(Component.literal("Cable Config"));
        this.blockEntity = blockEntity;
        this.face = face;
        this.blockPos = blockEntity.getBlockPos();
        this.config = blockEntity.getFaceConfig(face);
    }

    @Override
    public void tick() {
        super.tick();
        if (tagSavePending && System.currentTimeMillis() >= tagSaveAt) {
            save();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (tagSavePending) {
            save();
        }
        super.onClose();
    }

    @Override
    protected void init() {
        CableType type = blockEntity.getCableType();
        boolean universal = type == CableType.UNIVERSAL;

        pages = universal ? List.of(Page.values()) : List.of(Page.valueOf(type.name()));
        if (!pages.contains(currentPage)) {
            currentPage = pages.getFirst();
        }

        if (showHops && !canShowHops()) {
            clearHops();
        }
        if (showFilter && !canShowFilter()) {
            clearFilter();
        }

        int panelWidth = showHops || showFilter ? HOPS_PANEL_WIDTH + HOPS_PANEL_GAP : 0;
        leftPos = (width - GUI_WIDTH + panelWidth) / 2;
        topPos = (height - GUI_HEIGHT) / 2;

        iconButtons.clear();
        filterToggle = null;
        durabilityButton = null;
        faceButton = null;
        hopsButton = null;
        tagBox = null;
        filterSlotX = -1;
        filterSlotY = -1;
        filterPinX = -1;
        filterPinY = -1;

        switch (currentPage) {
            case ITEM -> initItemPage();
            case FLUID -> initFluidPage();
            case ENERGY -> initEnergyPage();
            case REDSTONE -> initRedstonePage();
            case GAS -> initGasPage();
            case ENTITY -> initEntityPage();
        }

        if (pages.size() > 1) {
            initPagination();
        }

        initFaceButton();
        initHopsPanel();
        initFilterPanel();
    }

    private void initItemPage() {
        addModeButton(() -> config.item().mode(), value -> config = config.withItem(config.item().withMode(value)));
        addSignalButton(() -> config.item().signal(), value -> config = config.withItem(config.item().withSignal(value)));
        if (config.item().mode() == FaceConfig.Mode.EXTRACT) {
            addDistributionButton(() -> config.item().dist(), value -> config = config.withItem(config.item().withDist(value)));
        }

        addFilterButtons(Page.ITEM);
        addTagField(Page.ITEM);
        addAmountField(FIELD_LEFT, AMOUNT_FIELD_WIDTH, config.item().maxAmount(), "Size",
                "Item max amount (0 = unlimited)", value -> config.withItem(config.item().withMaxAmount(value)));
        EditBox keepHereField = addAmountField(FIELD_LEFT + AMOUNT_FIELD_WIDTH + FIELD_GAP, AMOUNT_FIELD_WIDTH,
                config.item().keepHere(), "Here",
                "Item keep here (0 = disabled)"
                        + "\nKeeps this amount in the source when extracting",
                value -> config.withItem(config.item().withKeepHere(value)));
        if (config.item().mode() != FaceConfig.Mode.EXTRACT) {
            keepHereField.setEditable(false);
        }
        addAmountField(FIELD_LEFT + 2 * (AMOUNT_FIELD_WIDTH + FIELD_GAP), AMOUNT_FIELD_WIDTH,
                config.item().keepAmount(), "Dest",
                "Item keep destination (0 = disabled)"
                        + "\nStops inserting an item once the target holds this amount"
                        + "\nOn extract faces it applies to every target",
                value -> config.withItem(config.item().withKeepAmount(value)));
        addSlotsField(FIELD_LEFT + 3 * (AMOUNT_FIELD_WIDTH + FIELD_GAP), AMOUNT_FIELD_WIDTH,
                config.item().slots(), value -> config.withItem(config.item().withSlots(value)));
        initFilterSlot();
    }

    private void initFluidPage() {
        addModeButton(() -> config.fluid().mode(), value -> config = config.withFluid(config.fluid().withMode(value)));
        addSignalButton(() -> config.fluid().signal(), value -> config = config.withFluid(config.fluid().withSignal(value)));
        if (config.fluid().mode() == FaceConfig.Mode.EXTRACT) {
            addDistributionButton(() -> config.fluid().dist(), value -> config = config.withFluid(config.fluid().withDist(value)));
        }

        addFilterButtons(Page.FLUID);
        addTagField(Page.FLUID);
        addAmountField(FIELD_LEFT, AMOUNT_FIELD_WIDTH, config.fluid().maxAmount(), "Size",
                "Fluid max amount (0 = unlimited)", value -> config.withFluid(config.fluid().withMaxAmount(value)));
        EditBox keepHereField = addAmountField(FIELD_LEFT + AMOUNT_FIELD_WIDTH + FIELD_GAP, AMOUNT_FIELD_WIDTH,
                config.fluid().keepHere(), "Here",
                "Fluid keep here (0 = disabled)"
                        + "\nKeeps this amount in the source when extracting",
                value -> config.withFluid(config.fluid().withKeepHere(value)));
        if (config.fluid().mode() != FaceConfig.Mode.EXTRACT) {
            keepHereField.setEditable(false);
        }
        addAmountField(FIELD_LEFT + 2 * (AMOUNT_FIELD_WIDTH + FIELD_GAP), AMOUNT_FIELD_WIDTH,
                config.fluid().keepAmount(), "Dest",
                "Fluid keep destination (0 = disabled)"
                        + "\nStops inserting a fluid once the target holds this amount"
                        + "\nOn extract faces it applies to every target",
                value -> config.withFluid(config.fluid().withKeepAmount(value)));
        addSlotsField(FIELD_LEFT + 3 * (AMOUNT_FIELD_WIDTH + FIELD_GAP), AMOUNT_FIELD_WIDTH,
                config.fluid().slots(), value -> config.withFluid(config.fluid().withSlots(value)));
        initFilterSlot();
    }

    private void initGasPage() {
        addModeButton(() -> config.gas().mode(), value -> config = config.withGas(config.gas().withMode(value)));
        addSignalButton(() -> config.gas().signal(), value -> config = config.withGas(config.gas().withSignal(value)));
        if (config.gas().mode() == FaceConfig.Mode.EXTRACT) {
            addDistributionButton(() -> config.gas().dist(), value -> config = config.withGas(config.gas().withDist(value)));
        }

        addFilterButtons(Page.GAS);
        addTagField(Page.GAS);
        addAmountField(config.gas().maxAmount(), "Max amount (0 = unlimited)",
                "Gas max amount (0 = unlimited)", value -> config.withGas(config.gas().withMaxAmount(value)));
    }

    private void initEntityPage() {
        addModeButton(() -> config.entity().mode(), value -> config = config.withEntity(config.entity().withMode(value)));
        addSignalButton(() -> config.entity().signal(), value -> config = config.withEntity(config.entity().withSignal(value)));
        if (config.entity().mode() == FaceConfig.Mode.EXTRACT) {
            addDistributionButton(() -> config.entity().dist(), value -> config = config.withEntity(config.entity().withDist(value)));
        }

        addFilterButtons(Page.ENTITY);
        addTagField(Page.ENTITY);
        addAmountField(FIELD_LEFT, AMOUNT_FIELD_WIDTH, config.entity().maxAmount(), "Max",
                "Entity max amount per operation (0 = network limit)",
                value -> config.withEntity(config.entity().withMaxAmount(value)));
        EditBox keepHereField = addAmountField(FIELD_LEFT + AMOUNT_FIELD_WIDTH + FIELD_GAP + 13, AMOUNT_FIELD_WIDTH,
                config.entity().keepHere(), "Here",
                "Entity keep here (0 = disabled)"
                        + "\nKeeps this many entities of each type in the source scan area when extracting",
                value -> config.withEntity(config.entity().withKeepHere(value)));
        if (config.entity().mode() != FaceConfig.Mode.EXTRACT) {
            keepHereField.setEditable(false);
        }
        addAmountField(FIELD_LEFT + 3 * (AMOUNT_FIELD_WIDTH  + FIELD_GAP) +2, AMOUNT_FIELD_WIDTH,
                config.entity().keepAmount(), "Dest",
                "Entity keep destination (0 = disabled)"
                        + "\nStops inserting a type once the target scan area holds this many"
                        + "\nOn extract faces it applies to every target"
                        + "\nCombined with the destination face value",
                value -> config.withEntity(config.entity().withKeepAmount(value)));

        FaceConfig.EntityChannel.Category[] categories = FaceConfig.EntityChannel.Category.values();
        for (int index = 0; index < categories.length; index++) {
            FaceConfig.EntityChannel.Category category = categories[index];
            int x = leftPos + FIELD_LEFT + index * GRID_PITCH;
            int y = topPos + GRID_TOP + 2 * GRID_PITCH;
            addIconButtonAt(x, y, BUTTON_SIZE, BUTTON_SIZE,
                    categoryTooltip(category),
                    () -> ItemStack.EMPTY,
                    () -> Component.literal(category.name().substring(0, 1)),
                    button -> {
                        FaceConfig.EntityChannel updated = config.entity().withCategory(category,
                                !category.isEnabled(config.entity().categories()));
                        config = config.withEntity(updated);
                        save();
                        button.setTooltip(Tooltip.create(categoryTooltip(category)));
                    },
                    () -> category.isEnabled(config.entity().categories()));
        }

        addMobGroupButton();
        addAgeGroupButton();
    }

    private void addMobGroupButton() {
        addIconButton(2, 0, mobGroupTooltip(), () -> ItemStack.EMPTY,
                () -> Component.literal(mobGroupLabel(config.entity().filter().mobGroup())),
                button -> {
                    FaceConfig.MobGroup[] values = FaceConfig.MobGroup.values();
                    FaceConfig.MobGroup next = values[(config.entity().filter().mobGroup().ordinal() + 1) % values.length];
                    config = config.withEntity(config.entity()
                            .withFilter(config.entity().filter().withMobGroup(next)));
                    save();
                    button.setTooltip(Tooltip.create(mobGroupTooltip()));
                },
                () -> config.entity().filter().mobGroup() != FaceConfig.MobGroup.ALL);
    }

    private void addAgeGroupButton() {
        addIconButton(2, 1, ageGroupTooltip(), () -> ItemStack.EMPTY,
                () -> Component.literal(ageGroupLabel(config.entity().filter().ageGroup())),
                button -> {
                    FaceConfig.AgeGroup[] values = FaceConfig.AgeGroup.values();
                    FaceConfig.AgeGroup next = values[(config.entity().filter().ageGroup().ordinal() + 1) % values.length];
                    config = config.withEntity(config.entity()
                            .withFilter(config.entity().filter().withAgeGroup(next)));
                    save();
                    button.setTooltip(Tooltip.create(ageGroupTooltip()));
                },
                () -> config.entity().filter().ageGroup() != FaceConfig.AgeGroup.ALL);
    }

    private void initEnergyPage() {
        addModeButton(() -> config.energy().mode(), value -> config = config.withEnergy(config.energy().withMode(value)));
        addSignalButton(() -> config.energy().signal(), value -> config = config.withEnergy(config.energy().withSignal(value)));
        if (config.energy().mode() == FaceConfig.Mode.EXTRACT) {
            addDistributionButton(() -> config.energy().dist(), value -> config = config.withEnergy(config.energy().withDist(value)));
        }

        addAmountField(config.energy().maxAmount(), "Max amount (0 = unlimited)",
                "Energy max amount (0 = unlimited)", value -> config.withEnergy(config.energy().withMaxAmount(value)));
    }

    private void initRedstonePage() {
        addModeButton(() -> config.redstone().mode(), value -> config = config.withRedstone(config.redstone().withMode(value)));

        addAmountField(config.redstone().maxAmount(), "Size / value",
                "DIRECT: caps the signal (0 = unlimited)"
                        + "\nComparators: compare the signal with this value"
                        + "\nINSERT: filters the network signal before sending"
                        + "\nEXTRACT: filters the signal read from the adjacent block",
                value -> config.withRedstone(config.redstone().withMaxAmount(value)));

        int y = topPos + GRID_TOP + 2 * GRID_PITCH;
        int x = leftPos + FIELD_LEFT + SLOT_SIZE + 4;

        addIconButtonAt(x, y, comparatorTooltip(config.redstone().comparator()),
                () -> config.redstone().comparator() == FaceConfig.Comparator.DIRECT
                        ? new ItemStack(Items.COMPARATOR)
                        : ItemStack.EMPTY,
                () -> comparatorLabel(config.redstone().comparator()),
                button -> {
                    FaceConfig.Comparator[] values = FaceConfig.Comparator.values();
                    FaceConfig.Comparator next = values[(config.redstone().comparator().ordinal() + 1) % values.length];
                    config = config.withRedstone(config.redstone().withComparator(next));
                    save();
                    button.setTooltip(Tooltip.create(comparatorTooltip(next)));
                }, null);

        addIconButtonAt(x + GRID_PITCH, y, transformTooltip(config.redstone().transform()),
                () -> new ItemStack(transformIcon(config.redstone().transform())),
                null,
                button -> {
                    FaceConfig.Transform[] values = FaceConfig.Transform.values();
                    FaceConfig.Transform next = values[(config.redstone().transform().ordinal() + 1) % values.length];
                    config = config.withRedstone(config.redstone().withTransform(next));
                    save();
                    button.setTooltip(Tooltip.create(transformTooltip(next)));
                }, () -> config.redstone().transform() != FaceConfig.Transform.DIRECT);
    }

    private void initFilterSlot() {
        filterSlotX = leftPos + FIELD_LEFT;
        filterSlotY = topPos + GRID_TOP + 2 * GRID_PITCH;
        filterPinX = filterSlotX + SLOT_SIZE - FILTER_PIN_SIZE;
        filterPinY = filterSlotY;
    }

    private void initPagination() {
        int index = pages.indexOf(currentPage);
        int y = topPos + PAGINATION_TOP;

        addRenderableWidget(Button.builder(Component.literal("<"), button -> {
                    currentPage = pages.get(Math.floorMod(index - 1, pages.size()));
                    rebuildWidgets();
                    reloadHops();
                })
                .bounds(leftPos + FIELD_LEFT, y + 2, BUTTON_SIZE, PAGINATION_HEIGHT)
                .build());

        addRenderableWidget(Button.builder(Component.literal(">"), button -> {
                    currentPage = pages.get((index + 1) % pages.size());
                    rebuildWidgets();
                    reloadHops();
                })
                .bounds(leftPos + FIELD_LEFT + FIELD_WIDTH - BUTTON_SIZE, y + 2, BUTTON_SIZE, PAGINATION_HEIGHT)
                .build());
    }

    private void initFaceButton() {
        faceButton = addRenderableWidget(new FaceSwitchButton(
                leftPos + FACE_BUTTON_LEFT,
                topPos + FACE_BUTTON_TOP,
                FACE_BUTTON_WIDTH,
                FACE_BUTTON_HEIGHT,
                Component.literal("Switch face"),
                button -> switchFace()));
        hopsButton = addRenderableWidget(new HopsInfoButton(
                leftPos + FACE_BUTTON_LEFT - 10,
                topPos + FACE_BUTTON_TOP,
                FACE_BUTTON_WIDTH,
                FACE_BUTTON_HEIGHT,
                Component.literal("Hops"),
                button -> toggleHops(),
                () -> showHops));
        refreshFaceButton();
    }

    private void refreshFaceButton() {
        if (faceButton == null) {
            return;
        }

        List<Direction> faces = configurableFaces();
        boolean canSwitch = !faces.isEmpty() && !(faces.size() == 1 && faces.getFirst() == face);
        faceButton.active = canSwitch;

        String current = label(face.getSerializedName());
        Component tooltip = canSwitch
                ? Component.literal("Face: " + current + "\nClick to configure "
                        + label(nextFace(faces).getSerializedName()))
                : Component.literal("Face: " + current + "\nNo other connected faces");
        faceButton.setTooltip(Tooltip.create(tooltip));

        if (hopsButton != null) {
            boolean canShow = canShowHops();
            hopsButton.active = canShow;
            if (!canShow && showHops) {
                clearHops();
            }
            String hopsHint = currentChannel() == CableType.REDSTONE
                    ? "List the redstone output connections in this network"
                    : "List the inserts recognized by this extract face";
            String hopsDisabledHint = currentChannel() == CableType.REDSTONE
                    ? "Available on extract faces of an active redstone channel"
                    : "Only available on extract faces";
            hopsButton.setTooltip(Tooltip.create(Component.literal(
                    "Hops\n" + (canShow ? hopsHint : hopsDisabledHint))));
        }
    }

    private void toggleHops() {
        if (!canShowHops()) {
            return;
        }

        showHops = !showHops;
        hopsScroll = 0;
        hopsDestinations = List.of();
        hopsCurrent = 0;
        hopsMax = 0;
        hopsLoading = showHops;
        if (showHops) {
            showFilter = false;
            requestHops();
        }
        rebuildWidgets();
    }

    private void clearHops() {
        showHops = false;
        hopsLoading = false;
        hopsCurrent = 0;
        hopsMax = 0;
        hopsScroll = 0;
        hopsDestinations = List.of();
    }

    private void reloadHops() {
        if (!showHops) {
            return;
        }

        hopsLoading = true;
        hopsScroll = 0;
        hopsCurrent = 0;
        hopsMax = 0;
        hopsDestinations = List.of();
        requestHops();
        rebuildWidgets();
    }

    private void requestHops() {
        HopsRequestPacket.sendToServer(blockPos, face, currentChannel());
    }

    public boolean matchesHops(BlockPos pos, Direction face, CableType channel) {
        return blockPos.equals(pos) && this.face == face && currentChannel() == channel;
    }

    public void applyHops(int currentHops, int maxHops, List<HopsResponsePacket.Destination> destinations) {
        if (!showHops) {
            return;
        }

        hopsCurrent = currentHops;
        hopsMax = maxHops;
        hopsDestinations = List.copyOf(destinations);
        hopsLoading = false;
        hopsScroll = Math.max(0, Math.min(hopsScroll, hopsMaxScroll()));
        rebuildWidgets();
    }

    private CableType currentChannel() {
        return CableType.valueOf(currentPage.name());
    }

    private boolean canShowHops() {
        CableType type = blockEntity.getCableType();
        CableType channel = currentChannel();
        if (channel == CableType.UNIVERSAL) {
            return false;
        }
        if (type != CableType.UNIVERSAL && type != channel) {
            return false;
        }

        return switch (channel) {
            case ITEM -> enabledForHops(type, config.item().enabled())
                    && config.item().mode() == FaceConfig.Mode.EXTRACT;
            case FLUID -> enabledForHops(type, config.fluid().enabled())
                    && config.fluid().mode() == FaceConfig.Mode.EXTRACT;
            case ENERGY -> enabledForHops(type, config.energy().enabled())
                    && config.energy().mode() == FaceConfig.Mode.EXTRACT;
            case REDSTONE -> enabledForHops(type, config.redstone().enabled())
                    && config.redstone().mode() == FaceConfig.Mode.EXTRACT;
            case GAS -> enabledForHops(type, config.gas().enabled())
                    && config.gas().mode() == FaceConfig.Mode.EXTRACT;
            case ENTITY -> enabledForHops(type, config.entity().enabled())
                    && config.entity().mode() == FaceConfig.Mode.EXTRACT;
            default -> false;
        };
    }

    private static boolean enabledForHops(CableType type, boolean enabled) {
        return type != CableType.UNIVERSAL || enabled;
    }

    private void initHopsPanel() {
        if (!showHops) {
            return;
        }

        int panelLeft = hopsPanelLeft();
        int start = hopsScroll * HOPS_COLUMNS;
        int end = Math.min(hopsDestinations.size(), start + HOPS_COLUMNS * HOPS_VISIBLE_ROWS);
        for (int index = start; index < end; index++) {
            HopsResponsePacket.Destination destination = hopsDestinations.get(index);
            int slot = index - start;
            int x = panelLeft + 2 + (slot % HOPS_COLUMNS) * (BUTTON_SIZE + HOPS_COLUMN_GAP);
            int y = topPos + GRID_TOP + (slot / HOPS_COLUMNS) * GRID_PITCH;
            addIconButtonAt(x, y, BUTTON_SIZE, BUTTON_SIZE,
                    Component.literal("Destination: " + destination.targetPos().toShortString()
                            + "\nHops: " + destination.distance()),
                    destination::icon,
                    () -> Component.literal("?"),
                    button -> selectHopsDestination(destination),
                    null);
        }
    }

    private int hopsMaxScroll() {
        int rows = (hopsDestinations.size() + HOPS_COLUMNS - 1) / HOPS_COLUMNS;
        return Math.max(0, rows - HOPS_VISIBLE_ROWS);
    }

    private int hopsPanelLeft() {
        return leftPos - HOPS_PANEL_WIDTH - HOPS_PANEL_GAP;
    }

    private boolean canShowFilter() {
        return switch (currentPage) {
            case ITEM, FLUID, GAS, ENTITY -> true;
            default -> false;
        };
    }

    private void toggleFilterPanel() {
        if (!canShowFilter()) {
            return;
        }

        showFilter = !showFilter;
        if (showFilter) {
            clearHops();
            filterScroll = Math.min(filterScroll, filterMaxScroll());
        }
        rebuildWidgets();
    }

    private void clearFilter() {
        showFilter = false;
        filterScroll = 0;
    }

    private void openFilterPanel(boolean scrollToEnd) {
        showFilter = true;
        clearHops();
        if (scrollToEnd) {
            filterScroll = filterMaxScroll();
        }
        rebuildWidgets();
    }

    private int filterMaxScroll() {
        int rows = (currentFilter().entryCount() + HOPS_COLUMNS - 1) / HOPS_COLUMNS;
        return Math.max(0, rows - HOPS_VISIBLE_ROWS);
    }

    private void initFilterPanel() {
        if (!showFilter) {
            return;
        }

        filterScroll = Math.max(0, Math.min(filterScroll, filterMaxScroll()));
        List<FilterListEntry> entries = filterListEntries();
        int panelLeft = hopsPanelLeft();
        int start = filterScroll * HOPS_COLUMNS;
        int end = Math.min(entries.size(), start + HOPS_COLUMNS * HOPS_VISIBLE_ROWS);
        for (int index = start; index < end; index++) {
            FilterListEntry entry = entries.get(index);
            int slot = index - start;
            int x = panelLeft + 2 + (slot % HOPS_COLUMNS) * (BUTTON_SIZE + HOPS_COLUMN_GAP);
            int y = topPos + GRID_TOP + (slot / HOPS_COLUMNS) * GRID_PITCH;
            int entryIndex = index;
            addIconButtonAt(x, y, BUTTON_SIZE, BUTTON_SIZE, entry.tooltip(),
                    () -> entry.icon(),
                    entry.text() != null ? () -> entry.text() : null,
                    button -> {
                        if (shiftDown) {
                            removeFilterEntry(entryIndex);
                        }
                    },
                    null);
        }
    }

    private List<FilterListEntry> filterListEntries() {
        return switch (currentPage) {
            case ITEM -> config.item().filter().items().stream()
                    .map(template -> {
                        ItemStack stack = template.create();
                        Component tooltip = stack.getHoverName().copy()
                                .append(Component.literal("\nShift-click to remove"));
                        return new FilterListEntry(stack, null, tooltip);
                    })
                    .toList();
            case FLUID -> config.fluid().filter().fluids().stream()
                    .map(template -> {
                        Item bucket = template.fluid().value().getBucket();
                        Component name = template.create().getHoverName();
                        if (bucket == Items.AIR) {
                            return new FilterListEntry(ItemStack.EMPTY, shortLabel(name.getString()), name.copy()
                                    .append(Component.literal("\nShift-click to remove")));
                        }
                        return new FilterListEntry(new ItemStack(bucket), null, name.copy()
                                .append(Component.literal("\nShift-click to remove")));
                    })
                    .toList();
            case GAS -> config.gas().filter().gases().stream()
                    .map(id -> new FilterListEntry(ItemStack.EMPTY, shortLabel(id.getPath()),
                            Component.literal(id.toString()).append(Component.literal("\nShift-click to remove"))))
                    .toList();
            case ENTITY -> config.entity().filter().entities().stream()
                    .map(id -> new FilterListEntry(ItemStack.EMPTY, shortLabel(id.getPath()),
                            Component.literal(id.toString()).append(Component.literal("\nShift-click to remove"))))
                    .toList();
            default -> List.of();
        };
    }

    private static Component shortLabel(String value) {
        return Component.literal(value.length() <= 3 ? value : value.substring(0, 3));
    }

    private void removeFilterEntry(int index) {
        switch (currentPage) {
            case ITEM -> {
                FaceConfig.ItemFilter updated = config.item().filter().withoutItem(index);
                if (updated.entryCount() == 0 && FaceConfig.AIR.equals(updated.tag())) {
                    updated = updated.withEnabled(false);
                }
                config = config.withItem(config.item().withFilter(updated));
            }
            case FLUID -> {
                FaceConfig.FluidFilter updated = config.fluid().filter().withoutFluid(index);
                if (updated.entryCount() == 0 && FaceConfig.AIR.equals(updated.tag())) {
                    updated = updated.withEnabled(false);
                }
                config = config.withFluid(config.fluid().withFilter(updated));
            }
            case GAS -> {
                FaceConfig.GasFilter updated = config.gas().filter().withoutGas(index);
                if (updated.entryCount() == 0 && FaceConfig.AIR.equals(updated.tag())) {
                    updated = updated.withEnabled(false);
                }
                config = config.withGas(config.gas().withFilter(updated));
            }
            case ENTITY -> {
                FaceConfig.EntityFilter updated = config.entity().filter().withoutEntity(index);
                if (updated.entryCount() == 0 && FaceConfig.AIR.equals(updated.tag())) {
                    updated = updated.withEnabled(false);
                }
                config = config.withEntity(config.entity().withFilter(updated));
            }
            default -> {
                return;
            }
        }

        filterScroll = Math.min(filterScroll, filterMaxScroll());
        save();
        updateFilterToggle();
        rebuildWidgets();
    }

    private void selectHopsDestination(HopsResponsePacket.Destination destination) {
        CableEventHandlerClient.showHopsTarget(destination.targetPos());
        Minecraft.getInstance().setScreenAndShow(null);
    }

    private void switchFace() {
        List<Direction> faces = configurableFaces();
        if (faces.isEmpty() || (faces.size() == 1 && faces.getFirst() == face)) {
            return;
        }

        if (tagSavePending) {
            save();
        }
        pendingFilter = ItemStack.EMPTY;
        face = nextFace(faces);
        config = blockEntity.getFaceConfig(face);
        clearHops();
        clearFilter();
        rebuildWidgets();
    }

    private Direction nextFace(List<Direction> faces) {
        int index = faces.indexOf(face);
        return faces.get((index + 1) % faces.size());
    }

    private List<Direction> configurableFaces() {
        BlockState state = blockEntity.getBlockState();
        List<Direction> faces = new ArrayList<>(6);

        for (Direction direction : Direction.values()) {
            boolean disabled = blockEntity.getFaceConfig(direction).isDisabled();
            if (!state.getValue(CableBlock.getProperty(direction)) && !disabled) {
                continue;
            }
            if (!disabled && blockEntity.getLevel() != null
                    && blockEntity.getLevel().getBlockState(blockPos.relative(direction)).getBlock() instanceof CableBlock) {
                continue;
            }
            faces.add(direction);
        }

        return faces;
    }

    private void addModeButton(Supplier<FaceConfig.Mode> getter, Consumer<FaceConfig.Mode> setter) {
        addIconButton(0, 0, modeTooltip(getter.get()),
                () -> new ItemStack(modeIcon(getter.get())),
                button -> {
                    FaceConfig.Mode[] values = FaceConfig.Mode.values();
                    FaceConfig.Mode next = values[(getter.get().ordinal() + 1) % values.length];
                    setter.accept(next);
                    save();
                    rebuildWidgets();
                }, null);
    }

    private void addSignalButton(Supplier<FaceConfig.SignalMode> getter, Consumer<FaceConfig.SignalMode> setter) {
        addIconButton(0, 1, signalTooltip(getter.get()), () -> new ItemStack(signalIcon(getter.get())), button -> {
            FaceConfig.SignalMode[] values = FaceConfig.SignalMode.values();
            FaceConfig.SignalMode next = values[(getter.get().ordinal() + 1) % values.length];
            setter.accept(next);
            save();
            button.setTooltip(Tooltip.create(signalTooltip(next)));
        }, null);
    }

    private void addDistributionButton(Supplier<FaceConfig.Distribution> getter, Consumer<FaceConfig.Distribution> setter) {
        addIconButton(0, 2, distributionTooltip(getter.get()), () -> new ItemStack(distributionIcon(getter.get())), button -> {
            FaceConfig.Distribution[] values = FaceConfig.Distribution.values();
            FaceConfig.Distribution next = values[(getter.get().ordinal() + 1) % values.length];
            setter.accept(next);
            save();
            button.setTooltip(Tooltip.create(distributionTooltip(next)));
        }, null);
    }

    private void addFilterButtons(Page page) {
        boolean itemPage = page == Page.ITEM;
        filterToggle = addIconButton(1, 1, filterTooltip(), () -> new ItemStack(Items.HOPPER), button -> {
            setFilterEnabled(!currentFilter().enabled());
            button.setTooltip(Tooltip.create(filterTooltip()));
        }, () -> currentFilter().enabled());

        addIconButton(1, 2, matchTooltip(page), () -> new ItemStack(Items.COMPARATOR), button -> {
            setFilterInverted(!currentFilter().inverted());
            button.setTooltip(Tooltip.create(matchTooltip(page)));
        }, () -> currentFilter().inverted());

        if (!itemPage) {
            return;
        }

        addIconButton(2, 0, nbtTooltip(), () -> new ItemStack(Items.NAME_TAG), button -> {
            config = config.withItem(config.item()
                    .withFilter(config.item().filter().withNbtMatch(!config.item().filter().nbtMatch())));
            save();
            button.setTooltip(Tooltip.create(nbtTooltip()));
            if (durabilityButton != null) {
                durabilityButton.active = config.item().filter().nbtMatch();
            }
        }, () -> config.item().filter().nbtMatch());

        durabilityButton = addIconButton(2, 1, durabilityTooltip(), () -> new ItemStack(Items.ANVIL), button -> {
            config = config.withItem(config.item()
                    .withFilter(config.item().filter().withIgnoreDurability(!config.item().filter().ignoreDurability())));
            save();
            button.setTooltip(Tooltip.create(durabilityTooltip()));
        }, () -> config.item().filter().ignoreDurability());
        durabilityButton.active = config.item().filter().nbtMatch();
    }

    private Button addIconButton(
            int column,
            int row,
            Component tooltip,
            Supplier<ItemStack> icon,
            Button.OnPress onPress,
            Supplier<Boolean> highlight) {
        return addIconButton(column, row, tooltip, icon, null, onPress, highlight);
    }

    private Button addIconButton(
            int column,
            int row,
            Component tooltip,
            Supplier<ItemStack> icon,
            Supplier<Component> text,
            Button.OnPress onPress,
            Supplier<Boolean> highlight) {
        return addIconButtonAt(leftPos + GRID_LEFT + column * GRID_PITCH,
                topPos + GRID_TOP + row * GRID_PITCH, tooltip, icon, text, onPress, highlight);
    }

    private Button addIconButtonAt(
            int x,
            int y,
            Component tooltip,
            Supplier<ItemStack> icon,
            Supplier<Component> text,
            Button.OnPress onPress,
            Supplier<Boolean> highlight) {
        return addIconButtonAt(x, y, BUTTON_SIZE, BUTTON_SIZE, tooltip, icon, text, onPress, highlight);
    }

    private Button addIconButtonAt(
            int x,
            int y,
            int width,
            int height,
            Component tooltip,
            Supplier<ItemStack> icon,
            Supplier<Component> text,
            Button.OnPress onPress,
            Supplier<Boolean> highlight) {
        Button button = addRenderableWidget(Button.builder(Component.empty(), onPress)
                .bounds(x, y, width, height)
                .tooltip(Tooltip.create(tooltip))
                .build());
        iconButtons.add(new IconButton(button, icon, text, highlight));
        return button;
    }

    private void addTagField(Page page) {
        String kind = switch (page) {
            case ITEM -> "Item";
            case FLUID -> "Fluid";
            case GAS -> "Gas";
            case ENTITY -> "Entity";
            default -> "Item";
        };
        String example = switch (page) {
            case ITEM -> "planks";
            case FLUID -> "water";
            case GAS -> "oxygen";
            case ENTITY -> "zombie";
            default -> "planks";
        };
        EditBox box = new EditBox(font, leftPos + FIELD_LEFT, topPos + GRID_TOP, FIELD_WIDTH, FIELD_HEIGHT,
                Component.literal(kind + " tag filter"));
        box.setMaxLength(128);
        if (page == Page.GAS) {
            box.setHint(Component.literal("Gas id or #tag (Enter)"));
            box.setTooltip(Tooltip.create(Component.literal("Gas filter"
                    + "\nType mekanism:oxygen and press Enter to add it to the list"
                    + "\nUse #tag for a tag filter"
                    + "\nShift-click an entry in the list to remove it")));
        } else if (page == Page.ENTITY) {
            box.setHint(Component.literal("Entity id or #tag (Enter)"));
            box.setTooltip(Tooltip.create(Component.literal("Entity filter"
                    + "\nType namespace:path and press Enter to add it to the list"
                    + "\nUse #tag for a tag filter"
                    + "\nShift-click an entry in the list to remove it")));
        } else {
            box.setHint(Component.literal("#tag"));
            box.setTooltip(Tooltip.create(Component.literal(kind
                    + " tag filter\nUse namespace:path or #tag (e.g. " + example + ")\nLeave empty to disable")));
        }
        loading = true;
        box.setValue(tagFieldValue(page));
        loading = false;
        box.setResponder(value -> {
            if (loading) {
                return;
            }

            if (page == Page.GAS && !value.trim().startsWith("#")) {
                box.setTextColor(parseGas(value) == null ? ERROR_TEXT_COLOR : TEXT_COLOR);
                return;
            }

            if (page == Page.ENTITY && !value.trim().startsWith("#")) {
                box.setTextColor(parseEntity(value) == null ? ERROR_TEXT_COLOR : TEXT_COLOR);
                return;
            }

            Identifier tag = parseTag(value);
            if (tag == null) {
                box.setTextColor(ERROR_TEXT_COLOR);
                return;
            }

            box.setTextColor(TEXT_COLOR);
            applyTag(tag);
        });
        addRenderableWidget(box);
        tagBox = box;

        if (page == Page.GAS || page == Page.ENTITY) {
            filterPinX = leftPos + FIELD_LEFT + FIELD_WIDTH - FILTER_PIN_SIZE;
            filterPinY = topPos + GRID_TOP;
        }
    }

    private String tagFieldValue(Page page) {
        FaceConfig.Filter filter = currentFilter();
        if (page == Page.GAS) {
            FaceConfig.GasFilter gas = config.gas().filter();
            return FaceConfig.AIR.equals(gas.tag()) ? "" : "#" + gas.tag();
        }
        if (page == Page.ENTITY) {
            FaceConfig.EntityFilter entity = config.entity().filter();
            return FaceConfig.AIR.equals(entity.tag()) ? "" : "#" + entity.tag();
        }
        return FaceConfig.AIR.equals(filter.tag()) ? "" : filter.tag().toString();
    }

    private EditBox addAmountField(int currentValue, String hint, String tooltip, IntFunction<FaceConfig> setter) {
        return addAmountField(FIELD_LEFT, FIELD_WIDTH, currentValue, hint, tooltip, setter);
    }

    private EditBox addAmountField(int x, int width, int currentValue, String hint, String tooltip,
                                   IntFunction<FaceConfig> setter) {
        EditBox box = new EditBox(font, leftPos + x, topPos + GRID_TOP + GRID_PITCH, width, FIELD_HEIGHT,
                Component.literal("Max amount"));
        box.setMaxLength(9);
        box.setHint(Component.literal(hint));
        box.setTooltip(Tooltip.create(Component.literal(tooltip)));
        loading = true;
        box.setValue(String.valueOf(currentValue));
        loading = false;
        box.setResponder(value -> {
            if (loading) {
                return;
            }
            if (!value.isEmpty() && !value.chars().allMatch(Character::isDigit)) {
                String digits = value.chars().filter(Character::isDigit).mapToObj(ch -> String.valueOf((char) ch)).reduce("", String::concat);
                if (!digits.equals(value)) {
                    box.setValue(digits);
                }
                return;
            }
            int amount;
            try {
                amount = value.isEmpty() ? 0 : Integer.parseInt(value);
            } catch (NumberFormatException ignored) {
                return;
            }
            config = setter.apply(amount);
            save();
        });
        addRenderableWidget(box);
        return box;
    }

    private EditBox addSlotsField(int x, int width, String currentValue, Function<String, FaceConfig> setter) {
        EditBox box = new EditBox(font, leftPos + x, topPos + GRID_TOP + GRID_PITCH, width, FIELD_HEIGHT,
                Component.literal("Slots"));
        box.setMaxLength(128);
        box.setTooltip(Tooltip.create(Component.literal("Slots to use (e.g. 1,3,4,6)"
                + "\nEmpty = all slots"
                + "\n1-based"
                + "\nExtract: source slots"
                + "\nInsert: destination slots")));
        loading = true;
        box.setValue(currentValue);
        loading = false;
        box.setResponder(value -> {
            if (loading || !SlotSelection.isValid(value)) {
                if (!loading) {
                    box.setTextColor(ERROR_TEXT_COLOR);
                }
                return;
            }

            box.setTextColor(TEXT_COLOR);
            config = setter.apply(value.trim());
            save();
        });
        addRenderableWidget(box);
        return box;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F,
                GUI_WIDTH, GUI_HEIGHT, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos + 2, topPos - TAB_HEIGHT,
                2.0F, 167.0F, 172, TAB_HEIGHT, 256, 256);
        if (showHops || showFilter) {
            int panelLeft = hopsPanelLeft();
            graphics.fill(panelLeft, topPos - TAB_HEIGHT,
                    panelLeft + HOPS_PANEL_WIDTH, topPos + GUI_HEIGHT, HOPS_PANEL_BG);
            graphics.outline(panelLeft, topPos - TAB_HEIGHT,
                    HOPS_PANEL_WIDTH, TAB_HEIGHT + GUI_HEIGHT, HOPS_PANEL_LINE);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);

        drawLabels(graphics);
        drawIconOverlays(graphics);
        drawHopsPanel(graphics);
        drawFilterPanel(graphics);
        drawPaginationLabel(graphics);
        drawFilterSlot(graphics, mouseX, mouseY);
        drawFilterPin(graphics, mouseX, mouseY);
        drawInventory(graphics, mouseX, mouseY);

        if (!pendingFilter.isEmpty()) {
            graphics.item(pendingFilter, mouseX - 8, mouseY - 8);
            graphics.itemDecorations(font, pendingFilter, mouseX - 8, mouseY - 8);
        }
    }

    private void drawLabels(GuiGraphicsExtractor graphics) {
        CableType type = blockEntity.getCableType();
        Component title = Component.literal(label(type.name()) + " Cable " + blockEntity.getCableTier()
                + " | " + face.getSerializedName());
        graphics.centeredText(font, title, leftPos + GUI_WIDTH / 2, topPos - TAB_HEIGHT + 4, TEXT_COLOR);
        graphics.text(font, Component.translatable("container.inventory"), leftPos + 8, topPos + 74, TEXT_COLOR);
    }

    private void drawIconOverlays(GuiGraphicsExtractor graphics) {
        for (IconButton iconButton : iconButtons) {
            Button button = iconButton.button();
            ItemStack icon = iconButton.icon() != null ? iconButton.icon().get() : ItemStack.EMPTY;
            if (!icon.isEmpty()) {
                graphics.fakeItem(icon, button.getX() + 1, button.getY() + 1);
            } else if (iconButton.text() != null) {
                Component text = iconButton.text().get();
                if (text != null) {
                    graphics.centeredText(font, text, button.getX() + button.getWidth() / 2,
                            button.getY() + (button.getHeight() - 8) / 2, TEXT_COLOR);
                }
            }
            if (!button.active) {
                graphics.fill(button.getX(), button.getY(),
                        button.getX() + button.getWidth(), button.getY() + button.getHeight(), DISABLED_OVERLAY);
            } else if (iconButton.highlight() != null && Boolean.TRUE.equals(iconButton.highlight().get())) {
                graphics.outline(button.getX(), button.getY(), button.getWidth(), button.getHeight(), HIGHLIGHT_BORDER);
            }
        }
    }

    private void drawHopsPanel(GuiGraphicsExtractor graphics) {
        if (!showHops) {
            return;
        }

        int panelLeft = hopsPanelLeft();
        Component title = hopsLoading
                ? Component.literal("Hops: -/-")
                : Component.literal("Hops: " + hopsCurrent + "/" + hopsMax);
        graphics.centeredText(font, title, panelLeft + HOPS_PANEL_WIDTH / 2,
                topPos - TAB_HEIGHT + 4, TEXT_COLOR);

        if (hopsDestinations.isEmpty()) {
            if (!hopsLoading) {
                Component empty = Component.literal(currentChannel() == CableType.REDSTONE
                        ? "No outputs" : "No inserts");
                graphics.centeredText(font, empty,
                        panelLeft + HOPS_PANEL_WIDTH / 2, topPos + GRID_TOP + 4, TEXT_COLOR);
            }
            return;
        }

        int totalRows = (hopsDestinations.size() + HOPS_COLUMNS - 1) / HOPS_COLUMNS;
        if (totalRows > HOPS_VISIBLE_ROWS) {
            int endRow = Math.min(totalRows, hopsScroll + HOPS_VISIBLE_ROWS);
            Component page = Component.literal((hopsScroll + 1) + "-" + endRow + "/" + totalRows);
            graphics.centeredText(font, page, panelLeft + HOPS_PANEL_WIDTH / 2,
                    topPos + GUI_HEIGHT - 10, TEXT_COLOR);
        }
    }

    private void drawFilterPanel(GuiGraphicsExtractor graphics) {
        if (!showFilter) {
            return;
        }

        int panelLeft = hopsPanelLeft();
        FaceConfig.Filter filter = currentFilter();
        String title = !FaceConfig.AIR.equals(filter.tag())
                ? "Filter: #" + filter.tag()
                : "Filter: " + filter.entryCount();
        graphics.centeredText(font, Component.literal(title), panelLeft + HOPS_PANEL_WIDTH / 2,
                topPos - TAB_HEIGHT + 4, TEXT_COLOR);

        if (filter.entryCount() == 0) {
            if (FaceConfig.AIR.equals(filter.tag())) {
                graphics.centeredText(font, Component.literal("No entries"),
                        panelLeft + HOPS_PANEL_WIDTH / 2, topPos + GRID_TOP + 4, TEXT_COLOR);
                Component hint = Component.literal(currentPage == Page.GAS || currentPage == Page.ENTITY
                        ? "Type an ID and press Enter"
                        : "Click an item and then the slot");
                graphics.centeredText(font, hint, panelLeft + HOPS_PANEL_WIDTH / 2,
                        topPos + GRID_TOP + 14, TEXT_COLOR);
            }
            return;
        }

        int totalRows = (filter.entryCount() + HOPS_COLUMNS - 1) / HOPS_COLUMNS;
        if (totalRows > HOPS_VISIBLE_ROWS) {
            int endRow = Math.min(totalRows, filterScroll + HOPS_VISIBLE_ROWS);
            Component page = Component.literal((filterScroll + 1) + "-" + endRow + "/" + totalRows);
            graphics.centeredText(font, page, panelLeft + HOPS_PANEL_WIDTH / 2,
                    topPos + GUI_HEIGHT - 10, TEXT_COLOR);
        }
    }

    private void drawPaginationLabel(GuiGraphicsExtractor graphics) {
        if (pages.size() <= 1) {
            return;
        }
        Component label = Component.literal(label(currentPage.name()));
        graphics.centeredText(font, label, leftPos + FIELD_LEFT + FIELD_WIDTH / 2,
                topPos + PAGINATION_TOP + 4, TEXT_COLOR);
    }

    private void drawInventory(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Inventory inventory = getPlayerInventory();

        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int column = 0; column < INVENTORY_COLUMNS; column++) {
                int slotX = leftPos + INVENTORY_LEFT + column * SLOT_SIZE;
                int slotY = topPos + INVENTORY_TOP + row * SLOT_SIZE + (row == 3 ? HOTBAR_OFFSET : 0);
                boolean hovered = inside(mouseX, mouseY, slotX, slotY, SLOT_SIZE, SLOT_SIZE);
                if (hovered) {
                    graphics.fill(slotX + 1, slotY + 1, slotX + SLOT_SIZE - 1, slotY + SLOT_SIZE - 1, SLOT_HOVER);
                }

                if (inventory == null) {
                    continue;
                }

                ItemStack stack = inventory.getItem(inventorySlotIndex(row, column));
                if (stack.isEmpty()) {
                    continue;
                }

                graphics.item(stack, slotX + 1, slotY + 1);
                graphics.itemDecorations(font, stack, slotX + 1, slotY + 1);
                if (hovered) {
                    graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
                }
            }
        }
    }

    private void drawFilterSlot(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!isFilterSlotVisible()) {
            return;
        }

        boolean hovered = inside(mouseX, mouseY, filterSlotX, filterSlotY, SLOT_SIZE, SLOT_SIZE);
        boolean ready = !pendingFilter.isEmpty();
        drawSlot(graphics, filterSlotX, filterSlotY, SLOT_SIZE, hovered, ready);

        ItemStack stack = filterStack();
        if (!stack.isEmpty()) {
            graphics.fakeItem(stack, filterSlotX + 1, filterSlotY + 1);
            graphics.itemDecorations(font, stack, filterSlotX + 1, filterSlotY + 1);
        }

        if (!hovered) {
            return;
        }

        if (ready) {
            graphics.setTooltipForNextFrame(font, Component.literal("Click to apply this filter"), mouseX, mouseY);
            return;
        }

        Identifier tag = currentFilter().tag();
        if (!FaceConfig.AIR.equals(tag)) {
            graphics.setTooltipForNextFrame(font, Component.literal("Tag: " + tag), mouseX, mouseY);
            return;
        }

        if (currentFilter().entryCount() > 0) {
            graphics.setTooltipForNextFrame(font, Component.literal("Filter: "
                    + currentFilter().entryCount() + " entries\nClick the pin to manage"), mouseX, mouseY);
            return;
        }

        graphics.setTooltipForNextFrame(font, Component.literal(currentPage == Page.FLUID
                ? "Click a bucket or tank in your inventory, then click here"
                : "Click an item in your inventory, then click here"), mouseX, mouseY);
    }

    private void drawFilterPin(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!isFilterPinVisible()) {
            return;
        }

        boolean hovered = inside(mouseX, mouseY, filterPinX, filterPinY, FILTER_PIN_SIZE, FILTER_PIN_SIZE);
        int color = showFilter ? SLOT_READY_BORDER : hovered ? 0xFFFFFFFF : 0xFF8A8A8A;
        graphics.fill(filterPinX, filterPinY, filterPinX + FILTER_PIN_SIZE, filterPinY + FILTER_PIN_SIZE, color);

        if (hovered) {
            Component tooltip = Component.literal("Filter list: " + currentFilter().entryCount()
                    + (FaceConfig.AIR.equals(currentFilter().tag()) ? "" : "\nTag: " + currentFilter().tag()));
            graphics.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        }
    }

    private void drawSlot(GuiGraphicsExtractor graphics, int x, int y, int size, boolean hovered, boolean ready) {
        graphics.fill(x, y, x + size, y + size, ready ? SLOT_READY_BORDER : SLOT_BORDER);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, SLOT_FILL);
        if (hovered) {
            graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, SLOT_HOVER);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (tagBox != null && tagBox.isFocused() && event.isConfirmation()
                && (currentPage == Page.GAS || currentPage == Page.ENTITY)) {
            addTaggedIdFromField();
            return true;
        }
        if (getFocused() instanceof EditBox box && box.canConsumeInput()) {
            return super.keyPressed(event);
        }
        if (super.keyPressed(event)) {
            return true;
        }
        if (this.minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(event))) {
            this.onClose();
            return true;
        }
        return false;
    }

    private void addTaggedIdFromField() {
        if (tagBox == null) {
            return;
        }

        String value = tagBox.getValue();
        if (value.trim().isEmpty()) {
            applyTag(FaceConfig.AIR);
            tagBox.setTextColor(TEXT_COLOR);
            return;
        }

        if (value.trim().startsWith("#")) {
            Identifier tag = parseTag(value);
            if (tag == null) {
                tagBox.setTextColor(ERROR_TEXT_COLOR);
                return;
            }
            applyTag(tag);
            tagBox.setTextColor(TEXT_COLOR);
            return;
        }

        if (currentPage == Page.GAS) {
            Identifier gas = parseGas(value);
            if (gas == null || FaceConfig.AIR.equals(gas)) {
                tagBox.setTextColor(ERROR_TEXT_COLOR);
                return;
            }
            addGasEntry(gas);
        } else {
            Identifier entity = parseEntity(value);
            if (entity == null || FaceConfig.AIR.equals(entity)) {
                tagBox.setTextColor(ERROR_TEXT_COLOR);
                return;
            }
            addEntityEntry(entity);
        }

        tagBox.setTextColor(TEXT_COLOR);
        clearTagBox();
        save();
        updateFilterToggle();
        openFilterPanel(true);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (showHops && inside(mouseX, mouseY, hopsPanelLeft(), topPos - TAB_HEIGHT,
                HOPS_PANEL_WIDTH, TAB_HEIGHT + GUI_HEIGHT)) {
            int next = Math.max(0, Math.min(hopsMaxScroll(), hopsScroll - (int) Math.signum(scrollY)));
            if (next != hopsScroll) {
                hopsScroll = next;
                rebuildWidgets();
            }
            return true;
        }
        if (showFilter && inside(mouseX, mouseY, hopsPanelLeft(), topPos - TAB_HEIGHT,
                HOPS_PANEL_WIDTH, TAB_HEIGHT + GUI_HEIGHT)) {
            int next = Math.max(0, Math.min(filterMaxScroll(), filterScroll - (int) Math.signum(scrollY)));
            if (next != filterScroll) {
                filterScroll = next;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        shiftDown = event.hasShiftDown();
        double mouseX = event.x();
        double mouseY = event.y();

        if (event.button() == 0) {
            if (isFilterPinVisible() && inside(mouseX, mouseY, filterPinX, filterPinY,
                    FILTER_PIN_SIZE, FILTER_PIN_SIZE)) {
                toggleFilterPanel();
                return true;
            }

            if (isFilterSlotVisible() && inside(mouseX, mouseY, filterSlotX, filterSlotY, SLOT_SIZE, SLOT_SIZE)) {
                if (!pendingFilter.isEmpty()) {
                    applyPendingToSlot();
                }
                return true;
            }
        }

        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) {
            return false;
        }

        int slot = getInventorySlotAt(mouseX, mouseY);
        if (slot >= 0) {
            Inventory inventory = getPlayerInventory();
            if (inventory != null) {
                ItemStack stack = inventory.getItem(slot);
                pendingFilter = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
            }
            return true;
        }

        if (!pendingFilter.isEmpty()) {
            pendingFilter = ItemStack.EMPTY;
        }
        return false;
    }

    private void applyPendingToSlot() {
        if (currentPage == Page.ITEM) {
            config = config.withItem(config.item()
                    .withFilter(config.item().filter()
                            .withAddedItem(pendingFilter)
                            .withTag(FaceConfig.AIR)
                            .withEnabled(true)));
            pendingFilter = ItemStack.EMPTY;
            clearTagBox();
            save();
            updateFilterToggle();
            openFilterPanel(true);
        } else if (currentPage == Page.FLUID) {
            FluidStack contained = FluidUtil.getFirstStackContained(pendingFilter);
            if (contained.isEmpty()) {
                return;
            }

            config = config.withFluid(config.fluid()
                    .withFilter(config.fluid().filter()
                            .withAddedFluid(FluidStackTemplate.fromNonEmptyStack(contained))
                            .withTag(FaceConfig.AIR)
                            .withEnabled(true)));
            pendingFilter = ItemStack.EMPTY;
            clearTagBox();
            save();
            updateFilterToggle();
            openFilterPanel(true);
        }
    }

    private void clearTagBox() {
        if (tagBox != null) {
            loading = true;
            tagBox.setValue("");
            loading = false;
        }
    }

    private ItemStack filterStack() {
        return currentFilter().hasEntry() ? new ItemStack(Items.PAPER) : ItemStack.EMPTY;
    }

    private boolean isFilterSlotVisible() {
        return filterSlotX >= 0 && filterSlotY >= 0;
    }

    private boolean isFilterPinVisible() {
        return filterPinX >= 0 && filterPinY >= 0;
    }

    private int getInventorySlotAt(double mouseX, double mouseY) {
        if (!isFilterSlotVisible()) {
            return -1;
        }

        int localX = (int) mouseX - (leftPos + INVENTORY_LEFT);
        if (localX < 0 || localX >= INVENTORY_COLUMNS * SLOT_SIZE) {
            return -1;
        }

        int localY = (int) mouseY - (topPos + INVENTORY_TOP);
        if (localY < 0) {
            return -1;
        }

        int row;
        if (localY < 3 * SLOT_SIZE) {
            row = localY / SLOT_SIZE;
        } else {
            int hotbarY = localY - 3 * SLOT_SIZE - HOTBAR_OFFSET;
            if (hotbarY < 0 || hotbarY >= SLOT_SIZE) {
                return -1;
            }
            row = 3;
        }

        return inventorySlotIndex(row, localX / SLOT_SIZE);
    }

    private static int inventorySlotIndex(int row, int column) {
        return row < 3 ? 9 + row * INVENTORY_COLUMNS + column : column;
    }

    private static Inventory getPlayerInventory() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null ? minecraft.player.getInventory() : null;
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static String label(String name) {
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    private static Component modeTooltip(FaceConfig.Mode mode) {
        return Component.literal("Mode: " + mode + "\n" + switch (mode) {
            case INSERT -> "Pushes from the cable network into the adjacent block";
            case EXTRACT -> "Pulls from the adjacent block into the cable network";
            case DISABLED -> "Disconnects this face from the cable network";
        });
    }

    private static Item modeIcon(FaceConfig.Mode mode) {
        return switch (mode) {
            case INSERT -> Items.PISTON;
            case EXTRACT -> Items.STICKY_PISTON;
            case DISABLED -> Items.BARRIER;
        };
    }

    private static Component signalTooltip(FaceConfig.SignalMode mode) {
        return Component.literal("Signal: " + mode
                + "\nIGNORED: always active"
                + "\nHIGH: only while powered by redstone"
                + "\nLOW: only while not powered");
    }

    private static Component distributionTooltip(FaceConfig.Distribution distribution) {
        return Component.literal("Distribution: " + distribution
                + "\nNEAREST: closest target first"
                + "\nRANDOM: random target order"
                + "\nROUND_ROBIN: rotating target order");
    }

    private static Component comparatorTooltip(FaceConfig.Comparator comparator) {
        return Component.literal("Comparator: " + comparatorName(comparator)
                + "\nDIRECT: caps the signal by the size value (0 = unlimited)"
                + "\n=, !=, >, >=, <, <= compare the signal with size"
                + "\nINSERT: filters the network signal before sending"
                + "\nEXTRACT: filters the signal read from the adjacent block"
                + "\nClick to cycle");
    }

    private static Component transformTooltip(FaceConfig.Transform transform) {
        return Component.literal("Transform: " + transform
                + "\nDIRECT: pass the comparator result"
                + "\nNEGATE: logical NOT (0 <-> 15)"
                + "\nPULSE: filtered value for 1 tick when it changes"
                + "\nFLIP: toggles 0/15 on each edge"
                + "\nClick to cycle");
    }

    private static String comparatorName(FaceConfig.Comparator comparator) {
        return switch (comparator) {
            case DIRECT -> "DIRECT";
            case EQUAL -> "=";
            case NOT_EQUAL -> "!=";
            case GREATER -> ">";
            case GREATER_OR_EQUAL -> ">=";
            case LESS -> "<";
            case LESS_OR_EQUAL -> "<=";
        };
    }

    private static Component comparatorLabel(FaceConfig.Comparator comparator) {
        return comparator == FaceConfig.Comparator.DIRECT
                ? null
                : Component.literal(comparatorName(comparator));
    }

    private static Item transformIcon(FaceConfig.Transform transform) {
        return switch (transform) {
            case DIRECT -> Items.REDSTONE;
            case NEGATE -> Items.REDSTONE_TORCH;
            case PULSE -> Items.CLOCK;
            case FLIP -> Items.LEVER;
        };
    }

    private Component categoryTooltip(FaceConfig.EntityChannel.Category category) {
        boolean enabled = category.isEnabled(config.entity().categories());
        return Component.literal("Category: " + label(category.name()) + " (" + (enabled ? "ON" : "OFF") + ")"
                + "\n" + switch (category) {
                    case PLAYER -> "Players using the entity endpoint";
                    case MOB -> "Living mobs using the entity endpoint";
                    case ITEM -> "Dropped items using the entity endpoint";
                    case XP -> "Experience orbs using the entity endpoint";
                });
    }

    private Component mobGroupTooltip() {
        FaceConfig.MobGroup group = config.entity().filter().mobGroup();
        return Component.literal("Mob group: " + label(group.name())
                + "\nALL: any mob"
                + "\nPASSIVE: non-hostile mobs (passive and neutral)"
                + "\nHOSTILE: hostile mobs (Enemy)"
                + "\nApplies to mobs even with the ID/tag filter OFF; click to cycle");
    }

    private Component ageGroupTooltip() {
        FaceConfig.AgeGroup age = config.entity().filter().ageGroup();
        return Component.literal("Mob age: " + label(age.name())
                + "\nALL: babies and adults"
                + "\nBABY: only baby mobs"
                + "\nADULT: only adult mobs"
                + "\nApplies to mobs even with the ID/tag filter OFF; click to cycle");
    }

    private static String mobGroupLabel(FaceConfig.MobGroup group) {
        return switch (group) {
            case ALL -> "§b⬛";
            case PASSIVE -> "§a⬛";
            case HOSTILE -> "§4⬛";
        };
    }

    private static String ageGroupLabel(FaceConfig.AgeGroup age) {
        return switch (age) {
            case ALL -> "§b⬛";
            case BABY -> "§d⬛";
            case ADULT -> "§e⬛";
        };
    }

    private Component filterTooltip() {
        boolean enabled = currentFilter().enabled();
        if (currentPage == Page.ENTITY) {
            return Component.literal("Entity ID/tag filter: " + (enabled ? "ON" : "OFF")
                    + "\nON: only the entity ID or #tag in the field may pass"
                    + "\nOFF: the ID/tag field is ignored"
                    + "\nUse the comparator button to switch ALLOW/DENY"
                    + "\nThis does not control categories, mob group or age");
        }
        return Component.literal("Entry filter: " + (enabled ? "ON" : "OFF")
                + "\nON: only entries matching the field may pass"
                + "\nOFF: the field is ignored"
                + "\nUse the comparator button to switch ALLOW/DENY");
    }

    private Component matchTooltip(Page page) {
        String prefix = switch (page) {
            case FLUID -> "Fluid match: ";
            case GAS -> "Gas match: ";
            case ENTITY -> "Entity match: ";
            default -> "Match: ";
        };
        return Component.literal(prefix
                + (currentFilter().inverted() ? "DENY" : "ALLOW")
                + "\nALLOW: only matching entries move"
                + "\nDENY: only non-matching entries move");
    }

    private Component nbtTooltip() {
        return Component.literal("NBT match: " + (config.item().filter().nbtMatch() ? "ON" : "OFF")
                + "\nAlso compare item NBT data");
    }

    private Component durabilityTooltip() {
        return Component.literal("Durability: " + (config.item().filter().ignoreDurability() ? "IGNORE" : "EXACT")
                + "\nIgnore durability when comparing items");
    }

    private static Item signalIcon(FaceConfig.SignalMode mode) {
        return switch (mode) {
            case IGNORED -> Items.REDSTONE;
            case HIGH -> Items.REDSTONE_TORCH;
            case LOW -> Items.TORCH;
        };
    }

    private static Item distributionIcon(FaceConfig.Distribution distribution) {
        return switch (distribution) {
            case NEAREST -> Items.COMPASS;
            case RANDOM -> Items.ENDER_PEARL;
            case ROUND_ROBIN -> Items.CLOCK;
        };
    }

    private FaceConfig.Filter currentFilter() {
        return switch (currentPage) {
            case FLUID -> config.fluid().filter();
            case GAS -> config.gas().filter();
            case ENTITY -> config.entity().filter();
            default -> config.item().filter();
        };
    }

    private void applyTag(Identifier tag) {
        switch (currentPage) {
            case FLUID -> {
                FaceConfig.FluidFilter updated = config.fluid().filter().withTag(tag);
                if (!FaceConfig.AIR.equals(tag)) {
                    updated = updated.withFluids(List.of()).withEnabled(true);
                    pendingFilter = ItemStack.EMPTY;
                } else if (updated.entryCount() == 0) {
                    updated = updated.withEnabled(false);
                }
                config = config.withFluid(config.fluid().withFilter(updated));
            }
            case GAS -> {
                FaceConfig.GasFilter updated = config.gas().filter().withTag(tag);
                if (!FaceConfig.AIR.equals(tag)) {
                    updated = updated.withGases(List.of()).withEnabled(true);
                } else if (updated.entryCount() == 0) {
                    updated = updated.withEnabled(false);
                }
                config = config.withGas(config.gas().withFilter(updated));
            }
            case ENTITY -> {
                FaceConfig.EntityFilter updated = config.entity().filter().withTag(tag);
                if (!FaceConfig.AIR.equals(tag)) {
                    updated = updated.withEntities(List.of()).withEnabled(true);
                } else if (updated.entryCount() == 0) {
                    updated = updated.withEnabled(false);
                }
                config = config.withEntity(config.entity().withFilter(updated));
            }
            default -> {
                FaceConfig.ItemFilter updated = config.item().filter().withTag(tag);
                if (!FaceConfig.AIR.equals(tag)) {
                    updated = updated.withItems(List.of()).withEnabled(true);
                    pendingFilter = ItemStack.EMPTY;
                } else if (updated.entryCount() == 0) {
                    updated = updated.withEnabled(false);
                }
                config = config.withItem(config.item().withFilter(updated));
            }
        }
        updateFilterToggle();
        scheduleTagSave();
    }

    private void addGasEntry(Identifier gas) {
        FaceConfig.GasFilter updated = config.gas().filter()
                .withAddedGas(gas)
                .withTag(FaceConfig.AIR)
                .withEnabled(true);
        config = config.withGas(config.gas().withFilter(updated));
    }

    private void addEntityEntry(Identifier entity) {
        FaceConfig.EntityFilter updated = config.entity().filter()
                .withAddedEntity(entity)
                .withTag(FaceConfig.AIR)
                .withEnabled(true);
        config = config.withEntity(config.entity().withFilter(updated));
    }

    private void scheduleTagSave() {
        tagSavePending = true;
        tagSaveAt = System.currentTimeMillis() + TAG_SAVE_DELAY_MS;
    }

    private void setFilterEnabled(boolean value) {
        switch (currentPage) {
            case FLUID -> config = config.withFluid(config.fluid().withFilter(config.fluid().filter().withEnabled(value)));
            case GAS -> config = config.withGas(config.gas().withFilter(config.gas().filter().withEnabled(value)));
            case ENTITY -> config = config.withEntity(config.entity().withFilter(config.entity().filter().withEnabled(value)));
            default -> config = config.withItem(config.item().withFilter(config.item().filter().withEnabled(value)));
        }
        save();
    }

    private void setFilterInverted(boolean value) {
        switch (currentPage) {
            case FLUID -> config = config.withFluid(config.fluid().withFilter(config.fluid().filter().withInverted(value)));
            case GAS -> config = config.withGas(config.gas().withFilter(config.gas().filter().withInverted(value)));
            case ENTITY -> config = config.withEntity(config.entity().withFilter(config.entity().filter().withInverted(value)));
            default -> config = config.withItem(config.item().withFilter(config.item().filter().withInverted(value)));
        }
        save();
    }

    private void updateFilterToggle() {
        if (filterToggle == null) {
            return;
        }
        filterToggle.setTooltip(Tooltip.create(filterTooltip()));
    }

    private static Identifier parseTag(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) {
            return FaceConfig.AIR;
        }

        try {
            return trimmed.contains(":")
                    ? Identifier.parse(trimmed)
                    : Identifier.fromNamespaceAndPath("minecraft", trimmed);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static Identifier parseEntity(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) {
            return FaceConfig.AIR;
        }

        try {
            return trimmed.contains(":")
                    ? Identifier.parse(trimmed)
                    : Identifier.fromNamespaceAndPath("minecraft", trimmed);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static Identifier parseGas(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) {
            return FaceConfig.AIR;
        }

        try {
            return trimmed.contains(":")
                    ? Identifier.parse(trimmed)
                    : Identifier.fromNamespaceAndPath("mekanism", trimmed);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private void save() {
        tagSavePending = false;
        SetFaceConfigPacket.sendToServer(blockPos, face, config);

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.level.getBlockEntity(blockPos) instanceof CableBlockEntity be) {
            be.setFaceConfig(face, config);
        }
    }

    private static final class FaceSwitchButton extends Button {
        private FaceSwitchButton(int x, int y, int width, int height, Component message, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
            int color;
            if (!this.active) {
                color = 0xFF4A4A4A;
            } else if (this.isHoveredOrFocused()) {
                color = 0xFFFFFFFF;
            } else {
                color = 0xFF8A8A8A;
            }
            graphics.outline(this.getX(), this.getY(), this.getWidth(), this.getHeight(), color);
        }
    }

    private static final class HopsInfoButton extends Button {
        private final Supplier<Boolean> selected;

        private HopsInfoButton(int x, int y, int width, int height, Component message,
                               OnPress onPress, Supplier<Boolean> selected) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.selected = selected;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
            int color;
            if (!this.active) {
                color = 0xFF4A4A4A;
            } else if (this.isHoveredOrFocused()) {
                color = 0xFFFFFFFF;
            } else {
                color = 0xFF8A8A8A;
            }
            if (this.active && Boolean.TRUE.equals(this.selected.get())) {
                graphics.fill(this.getX() + 1, this.getY() + 1,
                        this.getX() + this.getWidth() - 1, this.getY() + this.getHeight() - 1, 0x3300FF00);
            }
            graphics.outline(this.getX(), this.getY(), this.getWidth(), this.getHeight(), color);
            graphics.centeredText(Minecraft.getInstance().font, Component.literal("i"),
                    this.getX() + this.getWidth() / 2,
                    this.getY() + (this.getHeight() - 8) / 2, color);
        }
    }
}
