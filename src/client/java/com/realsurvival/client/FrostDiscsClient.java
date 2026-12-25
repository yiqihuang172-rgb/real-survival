package com.realsurvival.client;

import com.realsurvival.disc.FrostDiscs;
import com.realsurvival.disc.FrostDiscItem;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class FrostDiscsClient {
	private FrostDiscsClient() {
	}

	static void init() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, FrostDiscs.ENTITY, FrostDiscRenderer::new);
		ParticleProviderRegistry.getInstance().register(FrostDiscs.DRIFTING_SNOW, sprites ->
			(options, level, x, y, z, xd, yd, zd, random) -> new DriftingSnowParticle(level, x, y, z, xd, yd, zd, sprites));
		ClientTickEvents.END_CLIENT_TICK.register(minecraft ->
			particlesFromHands(minecraft, FrostDiscItem::isReady, 0.5F, FrostDiscs.DRIFTING_SNOW, -0.004));
	}

	/** Lets particles come off a held item, for every player in sight. */
	static void particlesFromHands(Minecraft minecraft, Predicate<ItemStack> held, float chance, ParticleOptions particle, double rise) {
		if (minecraft.level == null || minecraft.isPaused()) {
			return;
		}
		for (Player player : minecraft.level.players()) {
			if (player.isSpectator() || player.isInvisible()) {
				continue;
			}
			for (InteractionHand hand : InteractionHand.values()) {
				ItemStack stack = player.getItemInHand(hand);
				if (held.test(stack) && player.getRandom().nextFloat() < chance) {
					boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
					boolean firstPerson = player == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson();
					spawn(player, right ? 1.0 : -1.0, firstPerson, particle, rise);
				}
			}
		}
	}

	private static void spawn(Player player, double side, boolean firstPerson, ParticleOptions particle, double rise) {
		RandomSource random = player.getRandom();
		Vec3 at;
		double spread;
		if (firstPerson) {
			// In front of the camera, around the drawn item.
			Vec3 look = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
			Vec3 up = Vec3.directionFromRotation(player.getXRot() - 90.0F, player.getYRot());
			Vec3 toRight = look.cross(up);
			at = player.getEyePosition().add(look.scale(0.9)).add(toRight.scale(side * 0.55)).add(up.scale(0.05));
			spread = 0.3;
		} else {
			Vec3 forward = Vec3.directionFromRotation(0.0F, player.yBodyRot);
			Vec3 toRight = Vec3.directionFromRotation(0.0F, player.yBodyRot + 90.0F);
			at = player.position().add(forward.scale(0.45)).add(toRight.scale(side * 0.4)).add(0.0, player.getBbHeight() * 0.62, 0.0);
			spread = 0.45;
		}
		Vec3 carried = player.getDeltaMovement().scale(0.3);
		player.level().addParticle(particle,
			at.x + (random.nextDouble() - 0.5) * spread * 2.0, at.y + random.nextDouble() * spread, at.z + (random.nextDouble() - 0.5) * spread * 2.0,
			carried.x, rise, carried.z);
	}
}
