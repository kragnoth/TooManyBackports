package dev.kragnoth.toomanybackports;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod(TooManyBackports.MOD_ID)
public class TooManyBackports {
    public static final String MOD_ID = "toomanybackports";

    public TooManyBackports(IEventBus modBus) {
        ModSounds.SOUNDS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.ITEMS.register(modBus);
        modBus.addListener(ModCreativeTabs::addItems);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(ModBlocks::setFlammability));
        if (!net.neoforged.fml.loading.FMLEnvironment.isProduction() && Boolean.getBoolean("toomanybackports.selfcheck")) {
            dev.kragnoth.toomanybackports.devtest.SelfCheck.start();
        }
    }
}
