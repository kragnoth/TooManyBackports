package dev.kragnoth.toomanybackports.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.entity.Cushion;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

public class CushionRenderer extends EntityRenderer<Cushion, CushionRenderer.State> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("cushion"), "main");

    private final EntityModel<State> model;

    CushionRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new EntityModel<>(context.bakeLayer(LAYER)) {
        };
    }

    /** One 16x4x16 box. The deflation keeps its sides from flickering against blocks next to it. */
    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("cushion",
            CubeListBuilder.create().texOffs(0, 0).addBox(-8.0F, 0.0F, -8.0F, 16.0F, 4.0F, 16.0F, new CubeDeformation(-0.005F)), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Cushion cushion, State state, float partialTick) {
        super.extractRenderState(cushion, state, partialTick);
        state.yRot = Direction.fromYRot(cushion.getYRot()).toYRot();
        state.texture = id("textures/entity/cushion/" + cushion.getColor().getName() + "_cushion.png");
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - state.yRot));
        pose.mulPose(Axis.XP.rotationDegrees(180.0F));
        pose.translate(0.0F, -0.25F, 0.0F);
        collector.submitModel(model, state, pose, state.texture, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        pose.popPose();
        super.submit(state, pose, collector, camera);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }

    public static class State extends EntityRenderState {
        float yRot;
        Identifier texture = id("textures/entity/cushion/white_cushion.png");
    }
}
