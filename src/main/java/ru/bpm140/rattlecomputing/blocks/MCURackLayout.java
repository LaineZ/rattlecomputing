package ru.bpm140.rattlecomputing.blocks;

public final class MCURackLayout {
    public static final int SLOT_COUNT = 5;
    private static final float FIRST_SLOT_CENTER_Y = 2.5F;
    private static final float SLOT_SPACING = 2F;

    private MCURackLayout() {}

    public static float slotCenterY(int slot) {
        return FIRST_SLOT_CENTER_Y + slot * SLOT_SPACING;
    }
    public static int nearestSlot(double localY) {
        float pixelY = (float) (localY * 16.0);
        int nearest = 0;
        float bestDistance = Float.MAX_VALUE;

        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            float distance = Math.abs(pixelY - slotCenterY(slot));

            if (distance < bestDistance) {
                bestDistance = distance;
                nearest = slot;
            }
        }

        return nearest;
    }
}
