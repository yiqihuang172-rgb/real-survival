package com.realsurvival.disc;

import com.realsurvival.RealSurvival;
import com.realsurvival.SurvivalData;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Frost on a living target: three stacks freeze it solid, and a melee hit shatters the ice. Once the ice is gone, the
 * target cannot gather frost again until immuneUntil.
 */
public record Frost(int stacks, long expiresAt, long frozenUntil, long immuneUntil) {
	public static final float SHATTER_DAMAGE = 4.0F;
	private static final int STACKS_TO_FREEZE = 3;
	private static final int STACK_TICKS = 120;
	private static final int FREEZE_TICKS = 30;
	private static final int IMMUNE_TICKS = 100;
	private static final Frost NONE = new Frost(0, 0, 0, 0);
	private static final AttachmentType<Frost> TYPE = AttachmentRegistry.create(RealSurvival.id("frost"));

	static void init() {
		// Loads this class, which registers the attachment.
	}

	public static boolean isFrozen(LivingEntity target) {
		return target.getAttachedOrElse(TYPE, NONE).frozenUntil > target.level().getGameTime();
	}

	static void slow(LivingEntity target, int ticks) {
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 1));
	}

	/** One thrown hit. */
	static void addStack(LivingEntity target, ServerLevel level) {
		long now = level.getGameTime();
		if (target instanceof ServerPlayer player) {
			SurvivalData data = SurvivalData.get(player);
			SurvivalData.set(player, new SurvivalData(data.water(), data.temperature() - 1.0F));
		}
		if (isFrozen(target)) {
			return;
		}
		slow(target, 80);
		Frost old = target.getAttachedOrElse(TYPE, NONE);
		if (old.immuneUntil > now) {
			return;
		}
		int stacks = (old.expiresAt > now ? old.stacks : 0) + 1;
		if (stacks < STACKS_TO_FREEZE) {
			target.setAttached(TYPE, new Frost(stacks, now + STACK_TICKS, 0, 0));
			return;
		}

		target.setAttached(TYPE, new Frost(0, 0, now + FREEZE_TICKS, now + FREEZE_TICKS + IMMUNE_TICKS));
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, FREEZE_TICKS, 9));
		target.setTicksFrozen(target.getTicksRequiredToFreeze() + FREEZE_TICKS * 2);
		target.setDeltaMovement(Vec3.ZERO);
		Vec3 middle = target.getBoundingBox().getCenter();
		level.sendParticles(ParticleTypes.SNOWFLAKE, middle.x, middle.y, middle.z, 40, target.getBbWidth() * 0.5, target.getBbHeight() * 0.4, target.getBbWidth() * 0.5, 0.05);
		level.sendParticles(ParticleTypes.END_ROD, middle.x, middle.y, middle.z, 10, target.getBbWidth() * 0.5, target.getBbHeight() * 0.4, target.getBbWidth() * 0.5, 0.03);
		level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 1.0F, 0.7F);
	}

	static void shatter(LivingEntity target, ServerLevel level) {
		target.setAttached(TYPE, new Frost(0, 0, 0, level.getGameTime() + IMMUNE_TICKS));
		target.setTicksFrozen(0);
		Vec3 middle = target.getBoundingBox().getCenter();
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()), middle.x, middle.y, middle.z, 60,
			target.getBbWidth() * 0.5, target.getBbHeight() * 0.4, target.getBbWidth() * 0.5, 0.2);
		level.sendParticles(ParticleTypes.SNOWFLAKE, middle.x, middle.y, middle.z, 30, 0.2, 0.3, 0.2, 0.25);
		level.playSound(null, target.blockPosition(), FrostDiscs.ICE_BREAK, SoundSource.PLAYERS, 1.2F, 1.3F);
	}
}
