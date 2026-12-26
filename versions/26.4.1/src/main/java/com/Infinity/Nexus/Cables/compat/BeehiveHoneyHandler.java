package com.Infinity.Nexus.Cables.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

public final class BeehiveHoneyHandler extends SnapshotJournal<BlockState> implements ResourceHandler<ItemResource> {
    private final Level level;
    private final BlockPos pos;

    public BeehiveHoneyHandler(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public ItemResource getResource(int index) {
        Objects.checkIndex(index, size());
        return honeyLevel() > 0 ? ItemResource.of(Items.HONEYCOMB) : ItemResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        Objects.checkIndex(index, size());
        return honeyLevel();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        Objects.checkIndex(index, size());
        return resource.isEmpty() || resource.is(Items.HONEYCOMB) ? BeehiveBlock.MAX_HONEY_LEVELS : 0;
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        Objects.checkIndex(index, size());
        return resource.is(Items.HONEYCOMB);
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        Objects.checkIndex(index, size());
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return 0;
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        Objects.checkIndex(index, size());
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (!resource.is(Items.HONEYCOMB)) return 0;

        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BeehiveBlock)) return 0;

        int honeyLevel = state.getValue(BeehiveBlock.HONEY_LEVEL);
        int extracted = Math.min(honeyLevel, amount);
        if (extracted <= 0) return 0;

        updateSnapshots(transaction);
        level.setBlock(pos, state.setValue(BeehiveBlock.HONEY_LEVEL, honeyLevel - extracted), 0);
        return extracted;
    }

    private int honeyLevel() {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof BeehiveBlock ? state.getValue(BeehiveBlock.HONEY_LEVEL) : 0;
    }

    @Override
    protected BlockState createSnapshot() {
        return level.getBlockState(pos);
    }

    @Override
    protected void revertToSnapshot(BlockState snapshot) {
        level.setBlock(pos, snapshot, 0);
    }

    @Override
    protected void onRootCommit(BlockState originalState) {
        BlockState state = level.getBlockState(pos);
        if (originalState == state || !(state.getBlock() instanceof BeehiveBlock)) return;

        level.setBlock(pos, originalState, 0);
        level.setBlockAndUpdate(pos, state);
    }
}
