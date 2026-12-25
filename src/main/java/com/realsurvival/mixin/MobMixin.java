package com.realsurvival.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Vanilla blindness means nothing to mobs. With this, a blind mob only finds what is right next to it. */
@Mixin(Mob.class)
public class MobMixin {
	private static final double REALSURVIVAL$FEELS = 2.0;

	@Inject(method = "asValidTarget", at = @At("HEAD"), cancellable = true)
	private void realsurvival$blind(@Nullable LivingEntity target, CallbackInfoReturnable<LivingEntity> info) {
		Mob self = (Mob) (Object) this;
		if (target != null && self.hasEffect(MobEffects.BLINDNESS) && self.distanceToSqr(target) > REALSURVIVAL$FEELS * REALSURVIVAL$FEELS) {
			info.setReturnValue(null);
		}
	}
}
