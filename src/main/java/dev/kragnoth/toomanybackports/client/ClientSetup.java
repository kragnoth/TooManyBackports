package dev.kragnoth.toomanybackports.client;

import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.PoplarWood;
import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.SulfurCubes;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import dev.kragnoth.toomanybackports.command.ModCommands;
import dev.kragnoth.toomanybackports.command.PostEffects;
import java.util.List;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

@Mod(value = TooManyBackports.MOD_ID, dist = Dist.CLIENT)
public class ClientSetup {
    private static final ModelLayerLocation POPLAR_BOAT = layer("boat/poplar");
    private static final ModelLayerLocation POPLAR_CHEST_BOAT = layer("chest_boat/poplar");

    public ClientSetup(IEventBus modBus) {
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) ->
            event.register(JukeboxPlaylist.MENU.get(), PlaylistScreen::new));
        ModCommands.unpublisher = Unpublisher::unpublish;
        PostEffects.available = PostEffectRenderer::available;
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            event.registerLayerDefinition(CushionRenderer.LAYER, CushionRenderer::createLayer);
            SulfurCubeRenderer.registerLayers(event);
            event.registerLayerDefinition(POPLAR_BOAT, BoatModel::createBoatModel);
            event.registerLayerDefinition(POPLAR_CHEST_BOAT, BoatModel::createChestBoatModel);
        });
        modBus.addListener((RegisterParticleProvidersEvent event) -> List.of(DappledForest.RED_LEAF_PARTICLE, DappledForest.ORANGE_LEAF_PARTICLE,
            DappledForest.YELLOW_LEAF_PARTICLE).forEach(type -> event.registerSpriteSet(type.get(), FallingLeavesParticle.PaleOakProvider::new)));
        modBus.addListener(SulfurParticles::register);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(SmallItems.CUSHION.get(), CushionRenderer::new);
            event.registerEntityRenderer(SulfurCubes.SULFUR_CUBE.get(), SulfurCubeRenderer::new);
            event.registerEntityRenderer(PoplarWood.BOAT.get(), context -> new BoatRenderer(context, POPLAR_BOAT));
            event.registerEntityRenderer(PoplarWood.CHEST_BOAT.get(), context -> new BoatRenderer(context, POPLAR_CHEST_BOAT));
        });
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, name), "main");
    }
}
