package com.realsurvival.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.realsurvival.RealSurvival;
import com.realsurvival.mask.BloodWave;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** A crescent of crimson energy between the two points, rippling, with weaker waves rolling after it. */
public class BloodWaveRenderer extends EntityRenderer<BloodWave, BloodWaveRenderer.State> {
	private static final RenderType WAVE = RenderTypes.entityTranslucentEmissive(RealSurvival.id("textures/entity/blood_wave.png"));
	private static final int SEGMENTS = 20;
	private static final int ECHOES = 3;

	public BloodWaveRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	public static class State extends EntityRenderState {
		Vec3 half = Vec3.ZERO;
		Vec3 forward = Vec3.ZERO;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(BloodWave wave, State state, float partialTicks) {
		super.extractRenderState(wave, state, partialTicks);
		state.half = wave.half();
		state.forward = wave.getDeltaMovement().normalize();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.half.lengthSqr() > 1.0E-4) {
			Vec3 up = state.half.normalize().cross(state.forward);
			collector.submitCustomGeometry(pose, WAVE, (last, buffer) -> {
				for (int echo = ECHOES; echo >= 1; echo--) {
					sheet(buffer, last, state, up, 0.0, echo * 0.55, 1.0 - 0.14 * echo, 0.55, 170 - 45 * echo);
				}
				// Two sheets that part behind the shared bright edge give the blade its thickness.
				sheet(buffer, last, state, up, 0.22, 0.0, 1.0, 1.0, 235);
				sheet(buffer, last, state, up, -0.22, 0.0, 1.0, 1.0, 235);
				sheet(buffer, last, state, up, 0.0, -0.04, 1.05, 0.45, 255);
				// Curtains that flare up and down from the edge: this is what the thrower sees from behind.
				for (int echo = ECHOES; echo >= 0; echo--) {
					for (int side = -1; side <= 1; side += 2) {
						curtain(buffer, last, state, up, side, echo * 0.55, 1.0 - 0.1 * echo, 0.5 + 0.16 * echo, echo == 0 ? 255 : 170 - 45 * echo);
					}
				}
			});
		}
		super.submit(state, pose, collector, camera);
	}

	private static void sheet(VertexConsumer buffer, PoseStack.Pose pose, State state, Vec3 up, double spread, double behind, double width, double depth, int alpha) {
		for (int i = 0; i < SEGMENTS; i++) {
			double left = 2.0 * i / SEGMENTS - 1.0;
			double right = 2.0 * (i + 1) / SEGMENTS - 1.0;
			vertex(buffer, pose, state, up, spread, behind, width, depth, alpha, left, 0.0F);
			vertex(buffer, pose, state, up, spread, behind, width, depth, alpha, right, 0.0F);
			vertex(buffer, pose, state, up, spread, behind, width, depth, alpha, right, 1.0F);
			vertex(buffer, pose, state, up, spread, behind, width, depth, alpha, left, 1.0F);
		}
	}

	private static void curtain(VertexConsumer buffer, PoseStack.Pose pose, State state, Vec3 up, int side, double behind, double width, double height, int alpha) {
		for (int i = 0; i < SEGMENTS; i++) {
			double left = 2.0 * i / SEGMENTS - 1.0;
			double right = 2.0 * (i + 1) / SEGMENTS - 1.0;
			curtainVertex(buffer, pose, state, up, side, behind, width, height, alpha, left, 0.0F);
			curtainVertex(buffer, pose, state, up, side, behind, width, height, alpha, right, 0.0F);
			curtainVertex(buffer, pose, state, up, side, behind, width, height, alpha, right, 1.0F);
			curtainVertex(buffer, pose, state, up, side, behind, width, height, alpha, left, 1.0F);
		}
	}

	private static void curtainVertex(VertexConsumer buffer, PoseStack.Pose pose, State state, Vec3 up, int side, double behind, double width, double height, int alpha, double along, float out) {
		double belly = 1.0 - along * along;
		double time = state.ageInTicks;
		double flare = height * (0.15 + 0.85 * Math.sqrt(belly)) * (1.0 + 0.22 * Math.sin(along * 9.0 + time * 1.3 + side + behind * 4.0));
		double core = 0.06 * Math.sin(along * 6.0 - time * 0.9 + behind * 3.0);
		double forward = 0.45 * state.half.length() * belly - behind - out * 0.35;
		Vec3 at = state.half.scale(along * width).add(state.forward.scale(forward)).add(up.scale(core + side * out * flare));
		put(buffer, pose, at, alpha, along, time, out);
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, State state, Vec3 up, double spread, double behind, double width, double depth, int alpha, double along, float tail) {
		double length = state.half.length();
		double belly = 1.0 - along * along;
		double time = state.ageInTicks;
		double forward = 0.45 * length * belly - behind - tail * (0.12 + depth * belly);
		double ripple = 0.05 * Math.sin(along * 7.0 + time * 1.1 + behind * 5.0) * (0.3 + tail) + spread * tail * belly;
		Vec3 at = state.half.scale(along * width).add(state.forward.scale(forward)).add(up.scale(ripple));
		put(buffer, pose, at, alpha, along, time, tail);
	}

	private static void put(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, int alpha, double along, double time, float v) {
		// The streaks run along the blade and turn back at its ends, which keeps them inside the picture.
		double run = (along + 1.0) * 0.35 + time * 0.05;
		float u = (float) Math.abs((run % 2.0) - 1.0);
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(alpha << 24 | 0xFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
	}
}
