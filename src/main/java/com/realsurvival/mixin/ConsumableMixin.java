package com.realsurvival.mixin;

import com.realsurvival.Thirst;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;

@Mixin(Consumable.class)
public class ConsumableMixin {
	@Inject(method = "onConsume", at = @At("HEAD"))
	private void realsurvival$hydrate(Level level, LivingEntity user, ItemStack stack, CallbackInfoReturnable<ItemStack> info) {
		if (user instanceof ServerPlayer player) {
			Thirst.onConsumed(player, stack);
		}
	}
}
