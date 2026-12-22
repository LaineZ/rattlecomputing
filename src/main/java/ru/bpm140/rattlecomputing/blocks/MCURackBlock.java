package ru.bpm140.rattlecomputing.blocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blockentities.MCURackBlockEntity;
import ru.bpm140.rattlecomputing.items.RackModuleItem;
import ru.bpm140.rattlecomputing.items.ScrewdriverItem;
import ru.bpm140.rattlecomputing.menus.McuBlockMenu;

public class MCURackBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<MCURackBlock> CODEC = simpleCodec(MCURackBlock::new);

    public MCURackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    public static boolean canConnectCableOnSide(BlockState rackState, Direction side) {
        return rackState.getValue(FACING) != side;
    }

    @Override
    public ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        if (stack.getItem() instanceof ScrewdriverItem
                || (stack.isEmpty() && player.getOffhandItem().getItem() instanceof ScrewdriverItem)) {
            if (!(level.getBlockEntity(pos) instanceof MCURackBlockEntity rack)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }

            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }

            return removeModule(level, pos, player, rack, hitResult)
                    ? ItemInteractionResult.CONSUME
                    : ItemInteractionResult.FAIL;
        }

        if (!(stack.getItem() instanceof RackModuleItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (!(level.getBlockEntity(pos) instanceof MCURackBlockEntity rack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }

        MCURackBlockEntity.InsertResult result = rack.insertModule(stack);

        switch (result) {
            case INSERTED -> {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }

                level.playSound(
                        null,
                        pos,
                        Rattlecomputing.SOUND_MODULE_INSERT.get(),
                        SoundSource.BLOCKS,
                        1.0F,
                        0.8F + level.random.nextFloat() * 0.4F
                );
                return ItemInteractionResult.CONSUME;
            }
            case RACK_FULL -> player.displayClientMessage(
                    Component.translatable("message.rattlecomputing.rack_full"),
                    true
            );
            case LIMIT_REACHED -> player.displayClientMessage(
                    Component.translatable("message.rattlecomputing.board_limit", ((RackModuleItem) stack.getItem()).maxInRack),
                    true
            );
            case CPU_RUNNING -> player.displayClientMessage(
                    Component.translatable("message.rattlecomputing.cpu_running"),
                    true
            );
            case INVALID -> {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
        }

        return ItemInteractionResult.FAIL;
    }

    @Override
    public InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (!(level.getBlockEntity(pos) instanceof MCURackBlockEntity rack)) {
            return InteractionResult.PASS;
        }

        if (player.getOffhandItem().getItem() instanceof ScrewdriverItem) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }

            return removeModule(level, pos, player, rack, hitResult)
                    ? InteractionResult.CONSUME
                    : InteractionResult.FAIL;
        }

        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new McuMenuProvider(pos), buf -> buf.writeBlockPos(pos));
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private boolean removeModule(
            Level level,
            BlockPos pos,
            Player player,
            MCURackBlockEntity rack,
            BlockHitResult hitResult
    ) {
        int slot = rack.findRemovalSlot(hitResult.getLocation().y - pos.getY());

        if (rack.isModuleLockedByCpu(slot)) {
            player.displayClientMessage(
                    Component.translatable("message.rattlecomputing.cpu_running"),
                    true
            );
            return false;
        }

        ItemStack removed = rack.removeModule(slot);

        if (removed.isEmpty()) {
            return false;
        }

        player.getInventory().placeItemBackInInventory(removed);
        level.playSound(
                null,
                player.blockPosition(),
                Rattlecomputing.SOUND_SCREWDRIVER.get(),
                SoundSource.PLAYERS,
                1.0F,
                0.8F + level.random.nextFloat() * 0.5F
        );
        return true;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (state.getBlock() != newState.getBlock()
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof MCURackBlockEntity rack) {

            if (level instanceof ServerLevel serverLevel) {
                rack.cleanupMcuOnBlockRemoval(serverLevel);
            }

            if (!movedByPiston) {
                rack.dropContents(level);
            }
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MCURackBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        return level.isClientSide ? null : (lvl, pos, st, be) -> {
            if (be instanceof MCURackBlockEntity rack) {
                rack.tick();
            }
        };
    }

    public static class McuMenuProvider implements MenuProvider {
        private final BlockPos pos;

        public McuMenuProvider(BlockPos pos) {
            this.pos = pos;
        }

        @Override
        public Component getDisplayName() {
            return Component.literal("");
        }

        @Override
        public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
            BlockEntity be = player.level().getBlockEntity(pos);

            if (be instanceof MCURackBlockEntity rack) {
                return new McuBlockMenu(id, inv, rack);
            }

            throw new IllegalStateException("No active MCU rack at " + pos);
        }
    }
}
