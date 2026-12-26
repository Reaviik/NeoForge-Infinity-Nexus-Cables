package com.Infinity.Nexus.Cables.components;

public final class CableColors {
    private CableColors() {
    }

    public static int base(CableType type) {
        return switch (type) {
            case ITEM -> 0xFFD98F45;
            case FLUID -> 0xFF4A86E8;
            case ENERGY -> 0xFFE04A4A;
            case REDSTONE -> 0xFF8F1414;
            case GAS -> 0xFF2ECC71;
            case ENTITY -> 0xFFE05AD8;
            case UNIVERSAL -> 0xFFA24DE0;
        };
    }

    public static int accent(CableType type) {
        return switch (type) {
            case ITEM -> 0xFFFFC98A;
            case FLUID -> 0xFF9CC2FF;
            case ENERGY -> 0xFFFF9C9C;
            case REDSTONE -> 0xFFE06060;
            case GAS -> 0xFF8EF0B5;
            case ENTITY -> 0xFFFFA6F2;
            case UNIVERSAL -> 0xFFD4A6FF;
        };
    }
}
