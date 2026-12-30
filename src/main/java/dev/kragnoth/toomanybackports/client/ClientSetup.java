package dev.kragnoth.toomanybackports.client;

import com.google.common.reflect.TypeToken;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.IceContent;
import dev.kragnoth.toomanybackports.PoplarWood;
import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.SulfurCubes;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import dev.kragnoth.toomanybackports.command.ModCommands;
import dev.kragnoth.toomanybackports.command.PostEffects;
import java.util.List;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.monster.zombie.DrownedModel;
import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;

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
        addIceContent(modBus);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> ParticleWork.beforeTick());
    }

    private static void addIceContent(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            // The Drowned has the same body: a zombie whose left limbs have their own texture.
            event.registerLayerDefinition(FrostbiteRenderer.BODY, () -> DrownedModel.createBodyLayer(CubeDeformation.NONE));
            event.registerLayerDefinition(FrostbiteRenderer.ICE, () -> DrownedModel.createBodyLayer(new CubeDeformation(0.25F)));
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(IceContent.FROSTBITE.get(), FrostbiteRenderer::new);
            event.registerEntityRenderer(IceContent.ICE_BALL.get(), ThrownItemRenderer::new);
        });
        modBus.addListener((RegisterParticleProvidersEvent event) -> event.registerSpriteSet(IceContent.FREEZING_PARTICLE.get(),
            sprites -> (options, level, x, y, z, xd, yd, zd, random) -> new FreezingParticle(level, x, y, z, sprites.get(random))));
        modBus.addListener((RegisterRenderStateModifiersEvent event) -> event.registerEntityModifier(
            new TypeToken<LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>>() {}, (entity, state) -> {
                if (state instanceof ZombieRenderState zombie && entity.getExistingDataOrNull(IceContent.IS_CONVERTING) == Boolean.TRUE) {
                    zombie.isConverting = true;
                }
            }));
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, name), "main");
    }
}
