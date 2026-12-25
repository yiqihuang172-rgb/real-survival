package com.realsurvival;

import com.realsurvival.disc.FrostDiscs;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** All values are degrees Celsius. */
public final class BodyTemperature {
	public static final float FREEZING = 32.0F;
	public static final float COLD = 34.5F;
	public static final float HOT = 39.0F;
	public static final float OVERHEATING = 41.0F;

	private static final float COMFORT_LOW = 5.0F;
	private static final float COMFORT_HIGH = 32.0F;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int HEAT_RADIUS = 4;

	private BodyTemperature() {
	}

	/** Moves the body one second closer to what the surroundings push it towards. */
	static float next(ServerPlayer player, float current) {
		float low = COMFORT_LOW;
		float high = COMFORT_HIGH;
		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = player.getItemBySlot(slot);
			if (stack.isEmpty()) {
				continue;
			}
			boolean leather = stack.is(Items.LEATHER_HELMET) || stack.is(Items.LEATHER_CHESTPLATE)
				|| stack.is(Items.LEATHER_LEGGINGS) || stack.is(Items.LEATHER_BOOTS);
			low -= leather ? 5.0F : 2.0F;
			high -= 1.5F;
		}

		float ambient = ambient(player);
		float target = SurvivalData.NORMAL_TEMPERATURE;
		if (ambient < low) {
			target -= (low - ambient) * 0.35F;
		} else if (ambient > high && !player.hasEffect(MobEffects.FIRE_RESISTANCE)) {
			target += (ambient - high) * 0.35F;
		}
		target = Math.clamp(target, 28.0F, 44.0F);

		boolean recovering = Math.abs(target - SurvivalData.NORMAL_TEMPERATURE) < Math.abs(current - SurvivalData.NORMAL_TEMPERATURE);
		float next = current + (target - current) * (recovering ? 0.05F : 0.02F);
		return Math.abs(next - target) < 0.02F ? target : next;
	}

	public static float ambient(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos pos = player.blockPosition();
		if (level.dimension() == Level.NETHER) {
			return withHeatSources(level, pos, 36.0F);
		}

		float base = level.getBiome(pos).value().getBaseTemperature();
		float ambient = Math.clamp(base * 32.0F - 5.0F, -25.0F, 42.0F);
		if (level.dimension() == Level.OVERWORLD) {
			boolean sky = level.canSeeSky(pos);
			ambient -= Math.max(0, pos.getY() - 90) * 0.06F;
			if (sky) {
				if (level.isDarkOutside()) {
					ambient -= base >= 1.5F ? 22.0F : 8.0F;
				}
				if (level.isRainingAt(pos)) {
					ambient -= 5.0F;
				}
			} else {
				// Shelter softens the weather; deep caves are always about 14 degrees.
				float depth = Math.clamp((level.getSeaLevel() - pos.getY()) / 20.0F, 0.3F, 0.9F);
				ambient = Mth.lerp(depth, ambient, 14.0F);
			}
		}

		if (player.isHolding(FrostDiscs.ITEM)) {
			ambient -= 6.0F;
		}
		if (player.isInWater()) {
			ambient -= 12.0F;
		}
		return withHeatSources(level, pos, ambient);
	}

	private static float withHeatSources(ServerLevel level, BlockPos center, float ambient) {
		float heat = 0.0F;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-HEAT_RADIUS, -2, -HEAT_RADIUS), center.offset(HEAT_RADIUS, 2, HEAT_RADIUS))) {
			if (!level.isLoaded(pos)) {
				continue;
			}
			float power = heatOf(level.getBlockState(pos));
			if (power > 0.0F) {
				float distance = (float) Math.sqrt(pos.distSqr(center));
				heat = Math.max(heat, power * Math.clamp(1.0F - (distance - 1.5F) / HEAT_RADIUS, 0.0F, 1.0F));
			}
		}
		return ambient + heat;
	}

	private static float heatOf(BlockState state) {
		if (state.isAir()) {
			return 0.0F;
		}
		if (state.getFluidState().is(FluidTags.LAVA)) {
			return 24.0F;
		}
		if (state.is(BlockTags.FIRE)) {
			return 20.0F;
		}
		boolean lit = state.getOptionalValue(BlockStateProperties.LIT).orElse(false);
		if (!lit) {
			return 0.0F;
		}
		if (state.is(BlockTags.CAMPFIRES)) {
			return 20.0F;
		}
		// Lit furnaces, smokers and blast furnaces.
		return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && state.getLightEmission() >= 13 ? 15.0F : 0.0F;
	}
}
