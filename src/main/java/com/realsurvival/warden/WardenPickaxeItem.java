package com.realsurvival.warden;

import com.realsurvival.RealSurvival;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

public class WardenPickaxeItem extends Item {
	public static final int RADIUS = 10;
	/** The nearest ones are enough; a whole vein field would only clutter the view. */
	static final int MAX_ORES = 96;
	public static final TagKey<Block> ECHOES = TagKey.create(Registries.BLOCK, RealSurvival.id("echoes"));
	private static final int COOLDOWN = 100;
	private static final int PULSE_WEAR = 5;
	/** Digging through soft stone must not tear out something far harder, such as obsidian. */
	private static final float MAX_HARDNESS_RATIO = 3.0F;
	/** Breaking the neighbours fires the same event again. Only the server thread uses this. */
	private static boolean digging;

	public WardenPickaxeItem(Item.Properties properties) {
		super(properties);
	}

	/** Breaks the other eight blocks of the 3×3 face whose middle the player just broke. */
	static void digAround(ServerPlayer player, BlockPos middle, BlockState broken) {
		ItemStack tool = player.getMainHandItem();
		if (digging || !tool.is(WardenPickaxe.ITEM) || player.isShiftKeyDown() || !broken.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			return;
		}
		ServerLevel level = player.level();
		float hardest = broken.getDestroySpeed(level, middle) * MAX_HARDNESS_RATIO;
		Direction.Axis through = minedFace(player, middle).getAxis();
		digging = true;
		try {
			for (BlockPos near : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1))) {
				BlockPos pos = near.immutable();
				if (pos.equals(middle) || pos.get(through) != middle.get(through)) {
					continue;
				}
				BlockState state = level.getBlockState(pos);
				float hardness = state.getDestroySpeed(level, pos);
				if (!state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.hasBlockEntity() || hardness < 0.0F || hardness > hardest
					|| !tool.isCorrectToolForDrops(state)) {
					continue;
				}
				if (player.gameMode.destroyBlock(pos)) {
					Vec3 at = Vec3.atCenterOf(pos);
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.05);
					level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, at.x, at.y, at.z, 2, 0.3, 0.3, 0.3, 0.02);
				}
				if (!player.getMainHandItem().is(WardenPickaxe.ITEM)) {
					break;
				}
			}
		} finally {
			digging = false;
		}
		level.playSound(null, middle, SoundEvents.SCULK_BLOCK_CHARGE, SoundSource.PLAYERS, 0.6F, 0.8F);
	}

	private static Direction minedFace(ServerPlayer player, BlockPos pos) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange() + 2.0));
		BlockHitResult hit = Shapes.block().clip(eye, end, pos);
		return hit != null ? hit.getDirection() : Direction.getApproximateNearest(player.getLookAngle());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
			BlockPos origin = BlockPos.containing(player.getEyePosition());
			List<BlockPos> ores = findOres(serverLevel, origin);
			ServerPlayNetworking.send(serverPlayer, new OrePulsePayload(origin, ores));
			serverPlayer.sendOverlayMessage((ores.isEmpty() ? Component.translatable("message.realsurvival.no_ores")
				: Component.translatable("message.realsurvival.ores_found", ores.size())).withStyle(ChatFormatting.DARK_AQUA));
			level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.5F, 1.4F);
			level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0F, 1.0F);
			player.awardStat(Stats.ITEM_USED.get(this));
			stack.hurtAndBreak(PULSE_WEAR, player, hand.asEquipmentSlot());
		}
		player.getCooldowns().addCooldown(stack, COOLDOWN);
		return InteractionResult.SUCCESS;
	}

	public static List<BlockPos> findOres(ServerLevel level, BlockPos origin) {
		List<BlockPos> ores = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-RADIUS, -RADIUS, -RADIUS), origin.offset(RADIUS, RADIUS, RADIUS))) {
			if (pos.distSqr(origin) <= RADIUS * RADIUS && level.isLoaded(pos) && level.getBlockState(pos).is(ECHOES)) {
				ores.add(pos.immutable());
			}
		}
		ores.sort(Comparator.comparingDouble(origin::distSqr));
		return ores.size() > MAX_ORES ? new ArrayList<>(ores.subList(0, MAX_ORES)) : ores;
	}
}
