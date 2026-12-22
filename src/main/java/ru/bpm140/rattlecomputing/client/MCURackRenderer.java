package ru.bpm140.rattlecomputing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import ru.bpm140.rattlecomputing.blockentities.MCURackBlockEntity;
import ru.bpm140.rattlecomputing.blocks.MCURackBlock;
import ru.bpm140.rattlecomputing.blocks.MCURackLayout;

public class MCURackRenderer implements BlockEntityRenderer<MCURackBlockEntity> {
    private final ItemRenderer itemRenderer;

    public MCURackRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            MCURackBlockEntity rack,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        BlockState state = rack.getBlockState();
        Direction facing = state.hasProperty(MCURackBlock.FACING)
                ? state.getValue(MCURackBlock.FACING)
                : Direction.NORTH;
        float rotation = 180.0F - facing.toYRot();

        for (int slot = 0; slot < MCURackLayout.SLOT_COUNT; slot++) {
            ItemStack stack = rack.getModule(slot);

            if (stack.isEmpty()) {
                continue;
            }

            poseStack.pushPose();
            poseStack.translate(0.5F, MCURackLayout.slotCenterY(slot) / 16.0F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(rotation));
            itemRenderer.renderStatic(
                    stack,
                    ItemDisplayContext.NONE,
                    packedLight,
                    packedOverlay,
                    poseStack,
                    bufferSource,
                    rack.getLevel(),
                    slot
            );
            poseStack.popPose();
        }
    }
}
