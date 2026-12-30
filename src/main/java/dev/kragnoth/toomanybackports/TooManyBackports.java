package dev.kragnoth.toomanybackports;

import dev.kragnoth.toomanybackports.command.ModCommands;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod(TooManyBackports.MOD_ID)
public class TooManyBackports {
    public static final String MOD_ID = "toomanybackports";

    public TooManyBackports(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        EnabledCondition.CONDITIONS.register(modBus);
        DappledForest.register(modBus);
        SmallItems.register(modBus);
        ModCommands.register(modBus);
        JukeboxPlaylist.register(modBus);
        Camps.register(modBus);
        PoplarWood.register(modBus);
        SulfurContent.register(modBus);
        SulfurCubes.register(modBus);
        IceContent.register(modBus);
        VanillaTweaks.register();
        ModSounds.SOUNDS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.ITEMS.register(modBus);
        modBus.addListener(ModCreativeTabs::addItems);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event) -> MapPainter.finishAll());
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(ModBlocks::setFlammability));
        if (!net.neoforged.fml.loading.FMLEnvironment.isProduction() && Boolean.getBoolean("toomanybackports.selfcheck")) {
            dev.kragnoth.toomanybackports.devtest.SelfCheck.start();
        }
        String shots = System.getProperty("toomanybackports.shots");
        if (!net.neoforged.fml.loading.FMLEnvironment.isProduction() && shots != null) {
            dev.kragnoth.toomanybackports.devtest.Shots.start(shots);
        }
    }
}
