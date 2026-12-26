package com.Infinity.Nexus.Cables.commands;

import java.util.Optional;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class StressCommand {
    private static final String ROOT = "incstress";
    private static ResourceKey<Level> targetDimension;
    private static BlockPos targetPos;
    private static boolean active;
    private static long filledTicks;

    private StressCommand() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(StressCommand::registerCommands);
        NeoForge.EVENT_BUS.addListener(StressCommand::onServerTick);
        NeoForge.EVENT_BUS.addListener(StressCommand::onServerStopped);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal(ROOT)
                        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("fill")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(context -> start(
                                                context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos")))))
                        .then(Commands.literal("stop")
                                .executes(context -> stop(context.getSource())))
                        .then(Commands.literal("status")
                                .executes(context -> status(context.getSource()))));
    }

    private static int start(CommandSourceStack source, BlockPos pos) {
        ServerLevel level = source.getLevel();
        if (!(level.getBlockEntity(pos) instanceof Container)) {
            source.sendFailure(Component.literal("No container at " + pos.toShortString() + "."));
            return 0;
        }
        targetDimension = level.dimension();
        targetPos = pos.immutable();
        active = true;
        filledTicks = 0;
        source.sendSuccess(
                () -> Component.literal("Stress filler started at " + targetPos.toShortString()
                        + " in " + targetDimension.identifier() + "."),
                true);
        source.sendSuccess(() -> Component.literal("Use /" + ROOT + " stop to stop it."), false);
        return 1;
    }

    private static int stop(CommandSourceStack source) {
        if (!active) {
            source.sendFailure(Component.literal("Stress filler is not running."));
            return 0;
        }
        long ticks = filledTicks;
        clearTarget();
        source.sendSuccess(() -> Component.literal("Stress filler stopped after " + ticks + " ticks."), true);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        if (!active) {
            source.sendSuccess(() -> Component.literal("Stress filler is not running."), false);
            return 1;
        }
        source.sendSuccess(
                () -> Component.literal("Stress filler active at " + targetPos.toShortString()
                        + " in " + targetDimension.identifier() + " (" + filledTicks + " ticks)."),
                false);
        return 1;
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (!active) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.getLevel(targetDimension);
        if (level == null) {
            clearTarget();
            return;
        }
        if (!level.isLoaded(targetPos)) return;
        if (!fill(level, targetPos)) {
            clearTarget();
            return;
        }
        filledTicks++;
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        clearTarget();
    }

    private static boolean fill(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof Container first)) return false;
        RandomSource random = level.getRandom();
        fillContainer(first, level, random);
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos connectedPos = ChestBlock.getConnectedBlockPos(pos, state);
            if (level.getBlockEntity(connectedPos) instanceof Container second) {
                fillContainer(second, level, random);
            }
        }
        return true;
    }

    private static void fillContainer(Container container, ServerLevel level, RandomSource random) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = createRandomStack(level, random);
            int maxStackSize = Math.max(1, Math.min(container.getMaxStackSize(stack), stack.getMaxStackSize()));
            stack.setCount(1 + random.nextInt(maxStackSize));
            container.setItem(slot, stack);
        }
        container.setChanged();
    }

    private static ItemStack createRandomStack(ServerLevel level, RandomSource random) {
        Item item = BuiltInRegistries.ITEM.getRandom(random)
                .map(holder -> holder.value())
                .filter(candidate -> candidate != Items.AIR)
                .orElse(Items.STONE);
        ItemStack stack = new ItemStack(item);
        stack = EnchantmentHelper.enchantItem(
                random, stack, 1 + random.nextInt(50), level.registryAccess(), Optional.empty());
        if (stack.isDamageableItem()) {
            int maxDamage = stack.getMaxDamage();
            if (maxDamage > 1) {
                stack.setDamageValue(random.nextInt(maxDamage));
            }
        }
        return stack;
    }

    private static void clearTarget() {
        active = false;
        targetDimension = null;
        targetPos = null;
        filledTicks = 0;
    }
}
