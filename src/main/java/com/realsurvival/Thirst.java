package com.realsurvival;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class Thirst {
	private static final Map<Item, Integer> HYDRATION = Map.of(
		Items.POTION, 6,
		Items.MILK_BUCKET, 6,
		Items.MUSHROOM_STEW, 4,
		Items.SUSPICIOUS_STEW, 4,
		Items.RABBIT_STEW, 4,
		Items.BEETROOT_SOUP, 4,
		Items.HONEY_BOTTLE, 2,
		Items.MELON_SLICE, 2,
		Items.APPLE, 1,
		Items.SWEET_BERRIES, 1
	);
	private static final float WORLD_WATER = 2.0F;
	private static final int WORLD_DRINK_COOLDOWN = 10;
	private static final Map<ServerPlayer, Integer> LAST_DRINK = new WeakHashMap<>();

	private Thirst() {
	}

	public static void onConsumed(ServerPlayer player, ItemStack stack) {
		int amount = HYDRATION.getOrDefault(stack.getItem(), 0);
		if (amount > 0) {
			hydrate(player, amount);
		}
	}

	public static boolean canDrinkFromWorld(Player player) {
		if (!player.isAlive() || player.isSpectator() || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
			return false;
		}
		HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, true);
		return hit.getType() == HitResult.Type.BLOCK
			&& player.level().getFluidState(((BlockHitResult) hit).getBlockPos()).is(FluidTags.WATER);
	}

	public static void drinkFromWorld(ServerPlayer player) {
		int now = player.tickCount;
		int last = LAST_DRINK.getOrDefault(player, now - WORLD_DRINK_COOLDOWN);
		if (now - last < WORLD_DRINK_COOLDOWN || SurvivalData.get(player).water() >= SurvivalData.MAX_WATER || !canDrinkFromWorld(player)) {
			return;
		}
		LAST_DRINK.put(player, now);
		hydrate(player, WORLD_WATER);
		player.level().playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
	}

	private static void hydrate(ServerPlayer player, float amount) {
		SurvivalData data = SurvivalData.get(player);
		SurvivalData.set(player, new SurvivalData(data.water() + amount, data.temperature()));
	}

	/** Water lost in one second. A resting player lasts about 20 minutes. */
	static float lossPerSecond(Player player, float bodyTemperature) {
		float loss = SurvivalData.MAX_WATER / (20 * 60);
		if (player.isSprinting()) {
			loss *= 2.0F;
		}
		if (bodyTemperature >= BodyTemperature.HOT) {
			loss *= 1.6F;
		}
		return loss;
	}
}
