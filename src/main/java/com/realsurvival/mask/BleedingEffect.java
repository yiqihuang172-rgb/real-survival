package com.realsurvival.mask;

import com.realsurvival.RealSurvival;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** Loses half a heart a second, straight through armour. */
class BleedingEffect extends MobEffect {
	static final int COLOR = 0x8E0614;
	private static final int INTERVAL = 20;
	private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, RealSurvival.id("bleeding"));

	BleedingEffect() {
		super(MobEffectCategory.HARMFUL, COLOR, new DustParticleOptions(COLOR, 0.8F));
	}

	@Override
	public boolean applyEffectTick(ServerLevel level, LivingEntity mob, int amplification) {
		// A drop of blood must neither be swallowed by the pause after a hit nor start a new one.
		int cooldown = mob.damageCooldownTime;
		mob.damageCooldownTime = 0;
		mob.hurtServer(level, mob.damageSources().source(DAMAGE), 1.0F);
		mob.damageCooldownTime = cooldown;
		level.sendParticles(new DustParticleOptions(COLOR, 1.1F), mob.getX(), mob.getY(0.5), mob.getZ(), 10, mob.getBbWidth() * 0.3, mob.getBbHeight() * 0.25, mob.getBbWidth() * 0.3, 0.0);
		return true;
	}

	@Override
	public boolean shouldApplyEffectTickThisTick(int tickCount, int amplification) {
		return tickCount % Math.max(1, INTERVAL >> amplification) == 0;
	}
}
