package com.realsurvival;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

final class SurvivalTicker {
	private static final ResourceKey<DamageType> DEHYDRATION = damage("dehydration");
	private static final ResourceKey<DamageType> HYPOTHERMIA = damage("hypothermia");
	private static final ResourceKey<DamageType> HEATSTROKE = damage("heatstroke");
	private static final float THIRSTY = 6.0F;
	private static final float VERY_THIRSTY = 2.0F;

	private SurvivalTicker() {
	}

	static void tick(ServerPlayer player) {
		if (player.tickCount % 20 != 0 || !player.isAlive() || player.isCreative() || player.isSpectator()) {
			return;
		}

		SurvivalData old = SurvivalData.get(player);
		boolean peaceful = player.level().getDifficulty() == Difficulty.PEACEFUL;
		float temperature = peaceful ? SurvivalData.NORMAL_TEMPERATURE : BodyTemperature.next(player, old.temperature());
		float water = peaceful ? old.water() + 1.0F : old.water() - Thirst.lossPerSecond(player, temperature);
		SurvivalData now = new SurvivalData(water, temperature);
		SurvivalData.set(player, now);

		warn(player, old, now);
		if (now.water() <= THIRSTY) {
			effect(player, MobEffects.SLOWNESS);
		}
		if (temperature <= BodyTemperature.COLD || temperature >= BodyTemperature.HOT) {
			effect(player, MobEffects.WEAKNESS);
		}

		if (player.tickCount % 60 == 0) {
			if (now.water() <= 0.0F) {
				hurt(player, DEHYDRATION);
			}
			if (temperature <= BodyTemperature.FREEZING) {
				hurt(player, HYPOTHERMIA);
			} else if (temperature >= BodyTemperature.OVERHEATING) {
				hurt(player, HEATSTROKE);
			}
		}
	}

	private static void warn(ServerPlayer player, SurvivalData old, SurvivalData now) {
		if (old.water() > VERY_THIRSTY && now.water() <= VERY_THIRSTY) {
			message(player, "dehydrated", ChatFormatting.RED);
		} else if (old.water() > THIRSTY && now.water() <= THIRSTY) {
			message(player, "thirsty", ChatFormatting.YELLOW);
		} else if (old.temperature() > BodyTemperature.COLD && now.temperature() <= BodyTemperature.COLD) {
			message(player, "cold", ChatFormatting.AQUA);
		} else if (old.temperature() < BodyTemperature.HOT && now.temperature() >= BodyTemperature.HOT) {
			message(player, "hot", ChatFormatting.GOLD);
		}
	}

	private static void message(ServerPlayer player, String key, ChatFormatting color) {
		player.sendOverlayMessage(Component.translatable("message.realsurvival." + key).withStyle(color));
	}

	private static void effect(ServerPlayer player, Holder<MobEffect> effect) {
		player.addEffect(new MobEffectInstance(effect, 50, 0, true, false, true));
	}

	/** Same mercy as starvation: easy stops at half health, normal at half a heart, hard kills. */
	private static void hurt(ServerPlayer player, ResourceKey<DamageType> type) {
		float floor = switch (player.level().getDifficulty()) {
			case HARD -> 0.0F;
			case NORMAL -> 1.0F;
			default -> 10.0F;
		};
		if (player.getHealth() > floor) {
			player.hurtServer(player.level(), player.damageSources().source(type), 1.0F);
		}
	}

	private static ResourceKey<DamageType> damage(String name) {
		return ResourceKey.create(Registries.DAMAGE_TYPE, RealSurvival.id(name));
	}
}
