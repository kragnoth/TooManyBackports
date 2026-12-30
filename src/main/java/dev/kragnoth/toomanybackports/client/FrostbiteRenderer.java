package dev.kragnoth.toomanybackports.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.entity.Frostbite;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.BabyZombieModel;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

/** A zombie with separate left limbs and, on adults, a layer of ice. */
class FrostbiteRenderer extends AbstractZombieRenderer<Frostbite, ZombieRenderState, ZombieModel<ZombieRenderState>> {
    static final ModelLayerLocation BODY = new ModelLayerLocation(id("frostbite"), "main");
    static final ModelLayerLocation ICE = new ModelLayerLocation(id("frostbite"), "outer");
    private static final Identifier TEXTURE = id("textures/entity/zombie/frostbite.png");
    private static final Identifier BABY_TEXTURE = id("textures/entity/zombie/frostbite_baby.png");
    private static final Identifier ICE_TEXTURE = id("textures/entity/zombie/frostbite_outer_layer.png");

    FrostbiteRenderer(EntityRendererProvider.Context context) {
        super(context, new ZombieModel<>(context.bakeLayer(BODY)), new BabyZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE_BABY)),
            ArmorModelSet.bake(ModelLayers.ZOMBIE_ARMOR, context.getModelSet(), ZombieModel::new),
            ArmorModelSet.bake(ModelLayers.ZOMBIE_BABY_ARMOR, context.getModelSet(), BabyZombieModel::new));
        addLayer(new IceLayer(this, context.getModelSet()));
    }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    @Override
    public Identifier getTextureLocation(ZombieRenderState state) {
        return state.isBaby ? BABY_TEXTURE : TEXTURE;
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }

    private static class IceLayer extends RenderLayer<ZombieRenderState, ZombieModel<ZombieRenderState>> {
        private final ZombieModel<ZombieRenderState> model;

        IceLayer(RenderLayerParent<ZombieRenderState, ZombieModel<ZombieRenderState>> parent, EntityModelSet models) {
            super(parent);
            this.model = new ZombieModel<>(models.bakeLayer(ICE));
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, ZombieRenderState state, float yRot, float xRot) {
            if (!state.isBaby) {
                coloredCutoutModelCopyLayerRender(model, ICE_TEXTURE, pose, collector, light, state, -1, 1);
            }
        }
    }
}
