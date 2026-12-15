package ru.bpm140.rattlecomputing.items;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import ru.bpm140.rattlecomputing.blockentities.McuBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.RedstoneModuleBlockEntity;

public class DebuggerItem extends Item {
    private static final int MCAUSE_CSR = 0x342;
    private static final int MTVAL_CSR = 0x343;
    private static final int MSTATUS_CSR = 0x300;
    private static final int MEPC_CSR = 0x341;
    private static final int MTVEC_CSR = 0x305;

    public DebuggerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var pos = context.getClickedPos();
        var level = context.getLevel();


        if (level instanceof ServerLevel serverLevel) {
            BlockEntity be = serverLevel.getBlockEntity(pos);
            var player = context.getPlayer();

            if (player == null) {
                return InteractionResult.FAIL;
            }

            if (be instanceof RedstoneModuleBlockEntity module) {
                int delta = player.isShiftKeyDown() ? -1 : 1;
                int address = module.getBusAddress() + delta;
                module.setBusAddress(address);
                player.sendSystemMessage(Component.literal("Bus address: " + address));
                return InteractionResult.SUCCESS;
            }

            if (be instanceof McuBlockEntity mcu) {
                var snapshot = mcu.soc.cpu.takeSnapshot();
                player.sendSystemMessage(Component.literal(String.format("UUID: %s", mcu.soc.uuid())));
                player.sendSystemMessage(Component.literal(String.format("MCAUSE=0x%08X MTVAL=0x%08X MSTATUS=0x%06X",
                                        snapshot.csrState.get(MCAUSE_CSR), snapshot.csrState.get(MTVAL_CSR),
                                        snapshot.csrState.get(MSTATUS_CSR))));
                var registersString = new StringBuilder();
                for (int x = 1; x < 32; x++) {
                    registersString.append(String.format("x%02d=0x%08X ", x  , snapshot.registers[x]));
                }
                player.sendSystemMessage(Component.literal(registersString.toString()));
                player.sendSystemMessage(Component.literal(String.format("State: %s PC: 0x%08X MEPC: 0x%08X MTVEC: 0x%08X",
                        snapshot.state, snapshot.pc, snapshot.csrState.get(MEPC_CSR), snapshot.csrState.get(MTVEC_CSR))));

            }
        }

        return InteractionResult.SUCCESS;
    }
}
