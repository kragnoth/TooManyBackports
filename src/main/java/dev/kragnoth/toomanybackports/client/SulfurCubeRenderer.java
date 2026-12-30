package dev.kragnoth.toomanybackports.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.entity.SulfurCube;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.SlimeRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** A see-through box around either a smaller box or the block inside. Small ones have their own textures. */
class SulfurCubeRenderer extends MobRenderer<SulfurCube, SulfurCubeRenderer.State, SulfurCubeRenderer.Box> {
    private static final Shape OUTER = new Shape("outer", 18, 0, 128);
    private static final Shape INNER = new Shape("inner", 16, 36, 128);
    private static final Shape SMALL_OUTER = new Shape("outer_small", 10, 0, 64);
    private static final Shape SMALL_INNER = new Shape("inner_small", 8, 20, 64);
    private static final BlockDisplayContext BLOCK_CONTEXT = BlockDisplayContext.create();
    private static final float SKULL_SCALE = 16.0F / 19.0F;

    private final Box big;
    private final Box small;
    private final BlockModelResolver blockModels;

    SulfurCubeRenderer(EntityRendererProvider.Context context) {
        super(context, new Box(context, OUTER), 0.25F);
        big = model;
        small = new Box(context, SMALL_OUTER);
        blockModels = context.getBlockModelResolver();
        addLayer(new Inside(this, context));
        addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getPlayerSkinRenderCache(),
            new CustomHeadLayer.Transforms(0.0F, 0.625F, SKULL_SCALE)) {
            @Override
            public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
                pose.pushPose();
                pose.scale(1.0F, SKULL_SCALE, 1.0F);
                super.submit(pose, collector, light, state, yRot, xRot);
                pose.popPose();
            }
        });
    }

    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (Shape shape : new Shape[] {OUTER, INNER, SMALL_OUTER, SMALL_INNER}) {
            event.registerLayerDefinition(shape.layer(), shape::create);
        }
    }

    private record Shape(String name, int size, int textureY, int textureSize) {
        ModelLayerLocation layer() {
            return new ModelLayerLocation(SulfurContent.id("sulfur_cube"), name);
        }

        Identifier texture() {
            return SulfurContent.id("textures/entity/sulfur_cube/sulfur_cube_" + name + ".png");
        }

        LayerDefinition create() {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("cube",
                CubeListBuilder.create().texOffs(0, textureY).addBox(-size / 2.0F, -size / 2.0F, -size / 2.0F, size, size, size), PartPose.ZERO);
            return LayerDefinition.create(mesh, textureSize, textureSize);
        }
    }

    static class Box extends EntityModel<State> implements HeadedModel {
        Box(EntityRendererProvider.Context context, Shape shape) {
            super(context.bakeLayer(shape.layer()), RenderTypes::entityTranslucent);
        }

        @Override
        public ModelPart getHead() {
            return root().getChild("cube");
        }
    }

    static class State extends SlimeRenderState {
        final BlockModelRenderState block = new BlockModelRenderState();
        float fuse;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SulfurCube cube, State state, float partialTick) {
        super.extractRenderState(cube, state, partialTick);
        state.squish = Mth.lerp(partialTick, cube.oldSquish, cube.squish);
        state.size = cube.getSize();
        state.fuse = cube.isPrimed() ? cube.getFuse() - partialTick + 1.0F : 0.0F;
        state.block.clear();
        ItemStack stack = cube.getBlock();
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof AbstractSkullBlock skull) {
            state.wornHeadType = skull.getType();
            state.wornHeadProfile = stack.get(DataComponents.PROFILE);
        } else if (!stack.isEmpty()) {
            blockModels.update(state.block, stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY)
                .apply(Block.byItem(stack.getItem()).defaultBlockState()), BLOCK_CONTEXT);
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        model = state.isBaby ? small : big;
        super.submit(state, pose, collector, camera);
    }

    @Override
    protected float getShadowRadius(State state) {
        return state.size * 0.25F;
    }

    @Override
    protected void scale(State state, PoseStack pose) {
        pose.scale(0.999F, 0.999F, 0.999F);
        pose.translate(0.0F, 0.001F, 0.0F);
        float squish = state.block.isEmpty() ? state.squish / (state.size * 0.5F + 1.0F) : 0.0F;
        float wide = 1.0F / (squish + 1.0F);
        pose.scale(wide * state.size, state.size / wide, wide * state.size);
        if (state.fuse > 0.0F && state.fuse < 10.0F) {
            float swell = 1.0F + 0.3F * (float) Math.pow(Mth.clamp(1.0F - state.fuse / 10.0F, 0.0F, 1.0F), 4.0);
            pose.scale(swell, swell, swell);
        }
        float half = state.isBaby ? 1.0F : 0.5F;
        pose.scale(half, half, half);
        pose.translate(0.0F, (state.isBaby ? 1.24F : 0.98F) - (state.isInvisible ? 0.0F : 1.0F / 16.0F), 0.0F);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return (state.isBaby ? SMALL_OUTER : OUTER).texture();
    }

    private static class Inside extends RenderLayer<State, Box> {
        private final Box big;
        private final Box small;

        Inside(RenderLayerParent<State, Box> parent, EntityRendererProvider.Context context) {
            super(parent);
            big = new Box(context, INNER);
            small = new Box(context, SMALL_INNER);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
            if (state.wornHeadType != null) {
                return;
            }
            boolean flash = state.fuse > 0.0F && (int) (state.fuse / 5.0F) % 2 == 0;
            int overlay = flash ? OverlayTexture.pack(OverlayTexture.u(1.0F), 10) : LivingEntityRenderer.getOverlayCoords(state, 0.0F);
            if (!state.block.isEmpty()) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(180.0F));
                if (state.isBaby) {
                    pose.scale(0.5F, 0.5F, 0.5F);
                }
                pose.translate(-0.5F, -0.518F, -0.5F);
                state.block.submit(pose, collector, state.lightCoords, overlay, state.outlineColor);
                pose.popPose();
            } else if (!state.isInvisible) {
                collector.order(-1).submitModel(state.isBaby ? small : big, state, pose, RenderTypes.entityTranslucent((state.isBaby ? SMALL_INNER : INNER).texture()),
                    light, overlay, -1, null, state.outlineColor, null);
            }
        }
    }
}
