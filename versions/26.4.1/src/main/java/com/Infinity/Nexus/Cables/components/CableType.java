package com.Infinity.Nexus.Cables.components;

import java.util.List;

public enum CableType {
    ITEM,
    FLUID,
    ENERGY,
    REDSTONE,
    GAS,
    ENTITY,
    UNIVERSAL;

    public static final List<CableType> COMMON = List.of(ITEM, FLUID, ENERGY, REDSTONE, GAS, ENTITY);
    public static final List<CableType> TRANSFER = List.of(ITEM, FLUID, ENERGY, GAS, ENTITY);
}
