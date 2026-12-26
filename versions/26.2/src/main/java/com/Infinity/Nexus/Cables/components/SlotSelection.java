package com.Infinity.Nexus.Cables.components;

public final class SlotSelection {
    private SlotSelection() {}

    public static boolean isValid(String value) {
        if (value == null || value.isBlank()) {
            return true;
        }

        for (String token : value.split(",", -1)) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                return false;
            }

            try {
                if (Integer.parseInt(trimmed) < 1) {
                    return false;
                }
            } catch (NumberFormatException exception) {
                return false;
            }
        }
        return true;
    }

    public static boolean[] mask(String value, int size) {
        if (value == null || value.isBlank() || size <= 0) {
            return null;
        }

        boolean[] mask = new boolean[size];
        boolean any = false;
        for (String token : value.split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            try {
                int index = Integer.parseInt(trimmed) - 1;
                if (index >= 0 && index < mask.length) {
                    mask[index] = true;
                    any = true;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return any ? mask : null;
    }
}
