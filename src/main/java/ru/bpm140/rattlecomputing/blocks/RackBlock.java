package ru.bpm140.rattlecomputing.blocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blockentities.RackBlockEntity;
import ru.bpm140.rattlecomputing.items.RackModuleItem;
import ru.bpm140.rattlecomputing.items.ScrewdriverItem;

public class RackBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<RackBlock> CODEC = simpleCodec(RackBlock::new);

    public RackBlock(Properties properties) {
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
            if (!(level.getBlockEntity(pos) instanceof RackBlockEntity rack)) {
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

        if (!(level.getBlockEntity(pos) instanceof RackBlockEntity rack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }

        RackBlockEntity.InsertResult result = rack.insertModule(stack);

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
                        1.0F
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
        if (!(player.getOffhandItem().getItem() instanceof ScrewdriverItem)) {
            return InteractionResult.PASS;
        }

        if (!(level.getBlockEntity(pos) instanceof RackBlockEntity rack)) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        return removeModule(level, pos, player, rack, hitResult)
                ? InteractionResult.CONSUME
                : InteractionResult.FAIL;
    }

    private boolean removeModule(
            Level level,
            BlockPos pos,
            Player player,
            RackBlockEntity rack,
            BlockHitResult hitResult
    ) {
        int slot = rack.findRemovalSlot(hitResult.getLocation().y - pos.getY());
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
                0.8F + level.random.nextFloat() * 0.4F
        );
        return true;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (state.getBlock() != newState.getBlock()
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof RackBlockEntity rack) {

            if (!movedByPiston) {
                rack.dropContents(level);
            }
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RackBlockEntity(pos, state);
    }
}
