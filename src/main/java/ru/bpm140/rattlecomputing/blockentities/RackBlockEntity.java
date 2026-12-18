package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blocks.RackLayout;
import ru.bpm140.rattlecomputing.items.RackModuleItem;

import java.util.Collections;
import java.util.List;

public class RackBlockEntity extends BlockEntity {
    private final NonNullList<ItemStack> modules =
            NonNullList.withSize(RackLayout.SLOT_COUNT, ItemStack.EMPTY);

    public RackBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.RACK_BLOCK_ENTITY.get(), pos, blockState);
    }

    public enum InsertResult {
        INSERTED,
        RACK_FULL,
        LIMIT_REACHED,
        INVALID
    }

    public InsertResult checkInsert(RackModuleItem module) {
        if (countModules(module) >= module.maxInRack) {
            return InsertResult.LIMIT_REACHED;
        }

        if (findFreeSlot() == -1) {
            return InsertResult.RACK_FULL;
        }

        return InsertResult.INSERTED;
    }

    public InsertResult insertModule(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof RackModuleItem moduleItem)) {
            return InsertResult.INVALID;
        }

        InsertResult check = checkInsert(moduleItem);

        if (check != InsertResult.INSERTED) {
            return check;
        }

        int slot = findFreeSlot();
        modules.set(slot, stack.copyWithCount(1));
        contentsChanged();
        return InsertResult.INSERTED;
    }

    public ItemStack removeModule(int slot) {
        if (slot < 0 || slot >= modules.size()) {
            return ItemStack.EMPTY;
        }

        ItemStack removed = modules.get(slot);

        if (removed.isEmpty()) {
            return ItemStack.EMPTY;
        }

        modules.set(slot, ItemStack.EMPTY);
        contentsChanged();
        return removed;
    }

    public int findRemovalSlot(double localY) {
        int nearest = RackLayout.nearestSlot(localY);

        if (!modules.get(nearest).isEmpty()) {
            return nearest;
        }

        float pixelY = (float) (localY * 16.0);
        int bestSlot = -1;
        float bestDistance = Float.MAX_VALUE;

        for (int slot = 0; slot < modules.size(); slot++) {
            if (modules.get(slot).isEmpty()) {
                continue;
            }

            float distance = Math.abs(pixelY - RackLayout.slotCenterY(slot));

            if (distance < bestDistance) {
                bestDistance = distance;
                bestSlot = slot;
            }
        }

        return bestSlot;
    }

    public ItemStack getModule(int slot) {
        if (slot < 0 || slot >= modules.size()) {
            return ItemStack.EMPTY;
        }

        return modules.get(slot);
    }

    public List<ItemStack> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public void dropContents(Level level) {
        for (int slot = 0; slot < modules.size(); slot++) {
            ItemStack stack = modules.get(slot);

            if (!stack.isEmpty()) {
                Containers.dropItemStack(
                        level,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5,
                        stack
                );
                modules.set(slot, ItemStack.EMPTY);
            }
        }

        setChanged();
    }

    private int countModules(RackModuleItem module) {
        int count = 0;

        for (ItemStack stack : modules) {
            if (!stack.isEmpty() && stack.getItem().getClass() == module.getClass()) {
                count += stack.getCount();
            }
        }

        return count;
    }

    private int findFreeSlot() {
        for (int slot = 0; slot < modules.size(); slot++) {
            if (modules.get(slot).isEmpty()) {
                return slot;
            }
        }

        return -1;
    }

    private void contentsChanged() {
        setChanged();

        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    private void save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();

        for (ItemStack stack : modules) {
            list.add(stack.saveOptional(registries));
        }

        tag.put("modules", list);
    }


    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ListTag list = tag.getList("modules", Tag.TAG_COMPOUND);

        for (int slot = 0; slot < modules.size(); slot++) {
            modules.set(slot, slot < list.size()
                    ? ItemStack.parseOptional(registries, list.getCompound(slot))
                    : ItemStack.EMPTY);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        save(tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        save(tag, registries);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
