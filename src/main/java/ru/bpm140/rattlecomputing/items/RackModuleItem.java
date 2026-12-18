package ru.bpm140.rattlecomputing.items;

import net.minecraft.world.item.Item;

public abstract class RackModuleItem extends Item {
    public final byte maxInRack;

    public RackModuleItem(Properties properties, byte maxInRack) {
        super(properties);
        this.maxInRack = maxInRack;
    }
}
