package ru.bpm140.rattlecomputing.items;

import net.minecraft.world.item.Item;

public abstract class RackModuleItem extends Item {
    public final byte maxInRack;
    public final boolean hotSwap;

    public RackModuleItem(Properties properties, byte maxInRack, boolean hotSwap) {
        super(properties);
        this.maxInRack = maxInRack;
        this.hotSwap = hotSwap;
    }
}
