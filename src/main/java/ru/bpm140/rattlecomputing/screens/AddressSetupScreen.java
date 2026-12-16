package ru.bpm140.rattlecomputing.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import ru.bpm140.rattlecomputing.blockentities.LSBusBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.RedstoneModuleBlockEntity;
import ru.bpm140.rattlecomputing.network.packets.SetAddressPacket;

@OnlyIn(Dist.CLIENT)
public class AddressSetupScreen extends Screen {
    private static final int PANEL_WIDTH = 128;
    private static final int PANEL_HEIGHT = 80;

    private final BlockPos pos;
    private int address;
    private final int previousAddress;
    private EditBox addressBox;
    private boolean invalid;

    public AddressSetupScreen(BlockPos pos, int address) {
        super(getBlockName(pos));
        this.pos = pos;
        this.address = Math.clamp(address, LSBusBlockEntity.MIN_ADDRESS, LSBusBlockEntity.MAX_ADDRESS);
        previousAddress = this.address;
    }

    @Override
    protected void init() {
        int panelX = (width - PANEL_WIDTH) / 2;
        int panelY = (height - PANEL_HEIGHT) / 2;

        addressBox = new EditBox(font, panelX + 60, panelY + 35, 40, 20,
                Component.translatable("gui.rattlecomputing.bus_address"));
        addressBox.setMaxLength(3);
        addressBox.setFilter(value -> value.matches("\\d{0,3}"));
        addressBox.setValue(Integer.toString(address));
        addressBox.setResponder(this::onAddressChanged);
        addressBox.setTextColor(0xFFFFFF);
        addRenderableWidget(addressBox);
        setInitialFocus(addressBox);
    }

    private void onAddressChanged(String value) {
        invalid = value.isEmpty();

        if (!invalid) {
            int parsed;
            try {
                parsed = Integer.parseInt(value);
            } catch (NumberFormatException e) {
                invalid = true;
                addressBox.setTextColor(0xFFFF5555);
                return;
            }

            if (parsed < LSBusBlockEntity.MIN_ADDRESS || parsed > LSBusBlockEntity.MAX_ADDRESS) {
                invalid = true;
            } else {
                address = parsed;
            }
        }

        addressBox.setTextColor(invalid ? 0xFFFF5555 : 0xFFFFFF);
    }

    private void sendAddress(int address) {
        if (address != previousAddress) {
            PacketDistributor.sendToServer(new SetAddressPacket(pos, address));
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (addressBox != null && !addressBox.getValue().isEmpty()) {
            try {
                int parsed = Integer.parseInt(addressBox.getValue());
                if (parsed >= LSBusBlockEntity.MIN_ADDRESS && parsed <= LSBusBlockEntity.MAX_ADDRESS) {
                    sendAddress(parsed);
                }
            } catch (NumberFormatException ignored) {}
        }

        super.onClose();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);

        int panelX = (width - PANEL_WIDTH) / 2;
        int panelY = (height - PANEL_HEIGHT) / 2;

        guiGraphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xF0181818);
        guiGraphics.renderOutline(panelX, panelY, PANEL_WIDTH, PANEL_HEIGHT, 0xFF6B6B6B);
        guiGraphics.drawString(font, title, panelX + 10, panelY + 10, 0xFFFFFF);
        guiGraphics.drawString(font, Component.translatable("gui.rattlecomputing.address_label"),
                panelX + 10, panelY + 40, 0xD0D0D0);

        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (invalid) {
            guiGraphics.renderOutline(addressBox.getX() - 1, addressBox.getY() - 1,
                    addressBox.getWidth() + 2, addressBox.getHeight() + 2, 0xFFFF3333);
        }
    }


    private static Component getBlockName(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null) {
            return Component.empty();
        }

        return minecraft.level
                .getBlockState(pos)
                .getBlock()
                .getName();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
