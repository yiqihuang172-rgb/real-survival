package com.realsurvival.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.realsurvival.RealSurvival;
import com.realsurvival.disc.FrostDisc;
import com.realsurvival.disc.FrostDiscs;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The disc's 3D item model lying flat and spinning fast, with fading after-images. */
public class FrostDiscRenderer extends EntityRenderer<FrostDisc, FrostDiscRenderer.State> {
	private static final RenderType DISC = RenderTypes.entityTranslucent(RealSurvival.id("textures/entity/frost_disc.png"));
	private static final float DEGREES_PER_TICK = 48.0F;
	private static final int AFTER_IMAGES = 3;
	private static final float SCALE = 1.05F;

	private final ItemModelResolver itemModels;

	public FrostDiscRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.itemModels = context.getItemModelResolver();
	}

	public static class State extends EntityRenderState {
		final ItemStackRenderState disc = new ItemStackRenderState();
		Vec3 velocity = Vec3.ZERO;
		float spin;
		float tilt;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected int getBlockLightLevel(FrostDisc disc, BlockPos pos) {
		return 15;
	}

	@Override
	public void extractRenderState(FrostDisc disc, State state, float partialTicks) {
		super.extractRenderState(disc, state, partialTicks);
		ItemStack stack = new ItemStack(FrostDiscs.ITEM);
		stack.set(FrostDiscs.LEFT, disc.isLeft());
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, disc.isEnchanted());
		this.itemModels.updateForNonLiving(state.disc, stack, ItemDisplayContext.NONE, disc);
		float direction = disc.isLeft() ? -1.0F : 1.0F;
		state.velocity = disc.getDeltaMovement();
		state.spin = direction * DEGREES_PER_TICK * state.ageInTicks;
		state.tilt = direction * 14.0F + 6.0F * Mth.sin(state.ageInTicks * 0.5F);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		for (int i = AFTER_IMAGES; i >= 1; i--) {
			Vec3 behind = state.velocity.scale(-0.35 * i);
			int alpha = 110 - 30 * i;
			submitAfterImage(state, pose, collector, behind, state.spin - 16.0F * i, alpha << 24 | 0xA8E8FF);
		}
		pose.pushPose();
		pose.translate(0.0, 0.12, 0.0);
		pose.rotateDegrees(Axis.ZP, state.tilt);
		pose.rotateDegrees(Axis.YP, state.spin);
		pose.rotateDegrees(Axis.XP, 90.0F);
		pose.scale(SCALE, SCALE, SCALE);
		state.disc.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static void submitAfterImage(State state, PoseStack pose, SubmitNodeCollector collector, Vec3 offset, float spin, int color) {
		pose.pushPose();
		pose.translate(offset.x, offset.y + 0.12, offset.z);
		pose.rotateDegrees(Axis.ZP, state.tilt);
		pose.rotateDegrees(Axis.YP, spin);
		int light = state.lightCoords;
		collector.submitCustomGeometry(pose, DISC, (last, buffer) -> {
			vertex(buffer, last, -0.6F, -0.6F, 0, 0, color, light);
			vertex(buffer, last, -0.6F, 0.6F, 0, 1, color, light);
			vertex(buffer, last, 0.6F, 0.6F, 1, 1, color, light);
			vertex(buffer, last, 0.6F, -0.6F, 1, 0, color, light);
		});
		pose.popPose();
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float z, float u, float v, int color, int light) {
		buffer.addVertex(pose, x, 0.0F, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
	}
}
