package com.realsurvival.client;

import com.realsurvival.warden.OrePulsePayload;
import com.realsurvival.warden.WardenPickaxe;
import com.realsurvival.warden.WardenPickaxeItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/** Shows the sonic pulse: a ring that runs outwards and outlines of the ores it met, seen through the rock. */
final class WardenPickaxeClient {
	private static final int COLOR = 0x29DFEB;
	private static final double WAVE_SPEED = 0.6;
	private static final int GLOW_TICKS = 120;
	private static final int FADE_TICKS = 30;

	private static @Nullable OrePulsePayload pulse;
	private static @Nullable ClientLevel pulseLevel;
	private static int age;

	private WardenPickaxeClient() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(OrePulsePayload.TYPE, (payload, context) -> {
			pulse = payload;
			pulseLevel = context.client().level;
			age = 0;
		});
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			if (minecraft.level == null || minecraft.isPaused()) {
				return;
			}
			FrostDiscsClient.particlesFromHands(minecraft, stack -> stack.is(WardenPickaxe.ITEM), 0.06F, ParticleTypes.SCULK_CHARGE_POP, 0.01);
			tickPulse(minecraft.level);
		});
	}

	private static void tickPulse(ClientLevel level) {
		if (pulse == null) {
			return;
		}
		double reached = ++age * WAVE_SPEED;
		if (level != pulseLevel || reached > WardenPickaxeItem.RADIUS && age > WardenPickaxeItem.RADIUS / WAVE_SPEED + GLOW_TICKS) {
			pulse = null;
			return;
		}
		Vec3 centre = Vec3.atCenterOf(pulse.origin());
		if (reached <= WardenPickaxeItem.RADIUS) {
			float strength = 1.0F - (float) (reached / WardenPickaxeItem.RADIUS);
			Gizmos.circle(centre.add(0.0, -1.0, 0.0), (float) reached, GizmoStyle.stroke(color(0.25F + 0.75F * strength), 4.0F)).setAlwaysOnTop();
			for (int i = 0; i < 16; i++) {
				double angle = Math.PI * 2.0 * (i + age * 0.37) / 16.0;
				level.addParticle(ParticleTypes.SCULK_CHARGE_POP, centre.x + Math.cos(angle) * reached, centre.y - 0.9, centre.z + Math.sin(angle) * reached, 0.0, 0.02, 0.0);
			}
		}
		for (BlockPos ore : pulse.ores()) {
			double distance = Math.sqrt(ore.distSqr(pulse.origin()));
			double lit = age - distance / WAVE_SPEED;
			if (lit < 0.0 || lit > GLOW_TICKS || !level.getBlockState(ore).is(WardenPickaxeItem.ECHOES)) {
				continue;
			}
			if (lit < 1.0) {
				level.playLocalSound(ore, SoundEvents.SCULK_CLICKING, SoundSource.PLAYERS, 0.35F, 1.2F, false);
			}
			// Bright when the wave arrives, then beating like a heart until it fades.
			double beat = 0.7 + 0.3 * Math.sin(lit * 0.3);
			float alpha = (float) (Math.min(1.0, (GLOW_TICKS - lit) / FADE_TICKS) * (lit < 6.0 ? 1.0 : beat));
			Gizmos.cuboid(ore, -0.02F, GizmoStyle.strokeAndFill(color(alpha), 2.5F, color(alpha * (lit < 6.0 ? 0.5F : 0.18F)))).setAlwaysOnTop();
		}
	}

	private static int color(float alpha) {
		return ARGB.color(Math.clamp(alpha, 0.0F, 1.0F), COLOR);
	}
}
