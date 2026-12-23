package ru.bpm140.rattlecomputing;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import ru.bpm140.rattlecomputing.blockentities.ColorLampBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.MCURackBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.RedstoneModuleBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.TerminalBlockEntity;
import ru.bpm140.rattlecomputing.blocks.BusCableBlock;
import ru.bpm140.rattlecomputing.blocks.ColorLampBlock;
import ru.bpm140.rattlecomputing.blocks.MCURackBlock;
import ru.bpm140.rattlecomputing.blocks.RedstoneModuleBlock;
import ru.bpm140.rattlecomputing.blocks.TerminalBlock;
import ru.bpm140.rattlecomputing.client.MCURackRenderer;
import ru.bpm140.rattlecomputing.items.*;
import ru.bpm140.rattlecomputing.menus.McuBlockMenu;
import ru.bpm140.rattlecomputing.network.Networking;
import ru.bpm140.rattlecomputing.soc.CpuScheduler;

import java.util.function.Supplier;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(Rattlecomputing.MODID)
public class Rattlecomputing {
    public static final String MODID = "rattlecomputing";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, Rattlecomputing.MODID);


    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCREWDRIVER =
            SOUND_EVENTS.register("screwdriver",
                    () -> SoundEvent.createVariableRangeEvent(
                            ResourceLocation.fromNamespaceAndPath(Rattlecomputing.MODID, "screwdriver")
                    ));


    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_MODULE_INSERT =
            SOUND_EVENTS.register("module_insert",
                    () -> SoundEvent.createVariableRangeEvent(
                            ResourceLocation.fromNamespaceAndPath(Rattlecomputing.MODID, "module_insert")
                    ));


    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MODID);

    public static final Supplier<MenuType<McuBlockMenu>> MCU_BLOCK_MENU =
            MENUS.register("mcu_menu",
                    () -> IMenuTypeExtension.create((id, inv, buf) -> {
                        BlockPos pos = buf.readBlockPos();
                        BlockEntity be = inv.player.level().getBlockEntity(pos);

                        if (be instanceof MCURackBlockEntity rack) {
                            return new McuBlockMenu(id, inv, rack);
                        }

                        throw new IllegalStateException("Invalid MCU rack at " + pos);
                    })
            );

    public static final DeferredItem<Item> DEBUGGER_ITEM = ITEMS.register("debugger", () -> new DebuggerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> SCREWDRIVER_ITEM = ITEMS.register("screwdriver", () -> new ScrewdriverItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> CARTRIDGE_ITEM = ITEMS.register("cartridge", () -> new CartridgeItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> MEMORY_BOARD_ITEM = ITEMS.register("memory_board", () -> new MemoryModuleItem(new Item.Properties()));
    public static final DeferredBlock<Block> BUS_CABLE =
            BLOCKS.register("bus_cable",
                    () -> new BusCableBlock(BlockBehaviour.Properties.of()
                            .strength(1.5f)
                            .sound(SoundType.COPPER)
                            .noOcclusion()
                            .dynamicShape()
                    )
            );
    public static final DeferredBlock<Block> REDSTONE_MODULE =
            BLOCKS.register("redstone_module",
                    () -> new RedstoneModuleBlock(BlockBehaviour.Properties.of()
                            .strength(2.0f)
                            .sound(SoundType.METAL)
                    )
            );
    public static final DeferredBlock<Block> COLOR_LAMP =
            BLOCKS.register("color_lamp",
                    () -> new ColorLampBlock(BlockBehaviour.Properties.of()
                            .strength(1.5f)
                            .sound(SoundType.GLASS)
                    )
            );
    public static final DeferredBlock<Block> MCU_RACK =
            BLOCKS.register("mcu_rack",
                    () -> new MCURackBlock(BlockBehaviour.Properties.of()
                            .strength(2.0f)
                            .sound(SoundType.METAL)
                            .noOcclusion()
                    )
            );
    public static final DeferredBlock<Block> TERMINAL =
            BLOCKS.register("terminal",
                    () -> new TerminalBlock(BlockBehaviour.Properties.of()
                            .strength(2.0f)
                            .sound(SoundType.COPPER_BULB)
                            .noOcclusion()
                    )
            );

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final Supplier<BlockEntityType<RedstoneModuleBlockEntity>> REDSTONE_MODULE_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("redstone_module",
                    () -> BlockEntityType.Builder.of(
                            RedstoneModuleBlockEntity::new,
                            REDSTONE_MODULE.get()
                    ).build(null));
    public static final Supplier<BlockEntityType<ColorLampBlockEntity>> COLOR_LAMP_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("color_lamp",
                    () -> BlockEntityType.Builder.of(
                            ColorLampBlockEntity::new,
                            COLOR_LAMP.get()
                    ).build(null));
    public static final Supplier<BlockEntityType<MCURackBlockEntity>> MCU_RACK_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("mcu_rack",
                    () -> BlockEntityType.Builder.of(
                            MCURackBlockEntity::new,
                            MCU_RACK.get()
                    ).build(null));
    public static final Supplier<BlockEntityType<TerminalBlockEntity>> TERMINAL_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("terminal",
                    () -> BlockEntityType.Builder.of(
                            TerminalBlockEntity::new,
                            TERMINAL.get()
                    ).build(null));
    public static final DeferredItem<Item> BUS_CABLE_ITEM =
            ITEMS.register("bus_cable",
                    () -> new BlockItem(BUS_CABLE.get(),
                            new Item.Properties()
                    )
            );
    public static final DeferredItem<Item> REDSTONE_MODULE_ITEM =
            ITEMS.register("redstone_module",
                    () -> new BlockItem(REDSTONE_MODULE.get(),
                            new Item.Properties()
                    )
            );
    public static final DeferredItem<Item> COLOR_LAMP_ITEM =
            ITEMS.register("color_lamp",
                    () -> new BlockItem(COLOR_LAMP.get(),
                            new Item.Properties()
                    )
            );
    public static final DeferredItem<Item> MCU_RACK_ITEM =
            ITEMS.register("mcu_rack",
                    () -> new BlockItem(MCU_RACK.get(),
                            new Item.Properties()
                    )
            );
    public static final DeferredItem<Item> TERMINAL_ITEM =
            ITEMS.register("terminal",
                    () -> new BlockItem(TERMINAL.get(),
                            new Item.Properties()
                    )
            );
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> RATTLE_COMPUTING_TAB = CREATIVE_MODE_TABS.register("rattle_computing_tab", () ->
            CreativeModeTab.builder().title(Component.translatable("itemGroup.rattlecomputing")).icon(() -> CARTRIDGE_ITEM.get().getDefaultInstance()).displayItems((parameters, output) -> {
        output.accept(DEBUGGER_ITEM.get());
        output.accept(CARTRIDGE_ITEM.get().getDefaultInstance());
        output.accept(BUS_CABLE_ITEM.get().getDefaultInstance());
        output.accept(REDSTONE_MODULE_ITEM.get().getDefaultInstance());
        output.accept(COLOR_LAMP_ITEM.get().getDefaultInstance());
        output.accept(MCU_RACK_ITEM.get().getDefaultInstance());
        output.accept(TERMINAL_ITEM.get().getDefaultInstance());
        output.accept(MEMORY_BOARD_ITEM.get().getDefaultInstance());
        output.accept(SCREWDRIVER_ITEM.get().getDefaultInstance());
    }).build());

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public Rattlecomputing(IEventBus modEventBus, ModContainer modContainer) {
        System.setProperty("java.awt.headless", "false");
        // Register the commonSetup method for modloadingн
        modEventBus.addListener(this::commonSetup);

        // Register the Deferred Register to the mod event bus so blocks get registered
        BLOCKS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        // Register the Deferred Register to the mod event bus so items get registered
        ITEMS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modEventBus);
        MENUS.register(modEventBus);
        SOUND_EVENTS.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (rattlecomputing) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);
        modEventBus.addListener(this::registerPayloads);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        Networking.register(event);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // Some common setup code
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (Config.logDirtBlock) LOGGER.info("DIRT BLOCK >> {}", BuiltInRegistries.BLOCK.getKey(Blocks.DIRT));

        LOGGER.info(Config.magicNumberIntroduction + Config.magicNumber);

        Config.items.forEach((item) -> LOGGER.info("ITEM >> {}", item.toString()));
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        boolean paused = Minecraft.getInstance().isPaused();
        CpuScheduler.get().running = !paused;
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        CpuScheduler.shutdown();
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            // Some client setup code
            LOGGER.info("HELLO FROM CLIENT SETUP");
            LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(
                    Rattlecomputing.MCU_RACK_BLOCK_ENTITY.get(),
                    MCURackRenderer::new
            );
        }
    }
}
