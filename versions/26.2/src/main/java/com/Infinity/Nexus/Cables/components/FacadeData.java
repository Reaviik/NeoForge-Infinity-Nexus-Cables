package com.Infinity.Nexus.Cables.components;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public record FacadeData(
        @Nullable BlockState down,
        @Nullable BlockState up,
        @Nullable BlockState north,
        @Nullable BlockState south,
        @Nullable BlockState west,
        @Nullable BlockState east) {

    public static final FacadeData EMPTY = new FacadeData(null, null, null, null, null, null);

    public static FacadeData from(BlockState[] states) {
        return new FacadeData(
                states[Direction.DOWN.ordinal()],
                states[Direction.UP.ordinal()],
                states[Direction.NORTH.ordinal()],
                states[Direction.SOUTH.ordinal()],
                states[Direction.WEST.ordinal()],
                states[Direction.EAST.ordinal()]);
    }

    public @Nullable BlockState get(Direction direction) {
        return switch (direction) {
            case DOWN -> down;
            case UP -> up;
            case NORTH -> north;
            case SOUTH -> south;
            case WEST -> west;
            case EAST -> east;
        };
    }

    public boolean isEmpty() {
        return down == null && up == null && north == null && south == null && west == null && east == null;
    }

    public boolean isFull() {
        BlockState first = down;
        return first != null
                && first.equals(up)
                && first.equals(north)
                && first.equals(south)
                && first.equals(west)
                && first.equals(east);
    }
}
