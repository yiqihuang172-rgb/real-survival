package com.realsurvival.warden;

import com.realsurvival.RealSurvival;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the player who sent out a sonic pulse where it met ore. */
public record OrePulsePayload(BlockPos origin, List<BlockPos> ores) implements CustomPacketPayload {
	public static final Type<OrePulsePayload> TYPE = new Type<>(RealSurvival.id("ore_pulse"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OrePulsePayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, OrePulsePayload::origin,
		BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(WardenPickaxeItem.MAX_ORES)), OrePulsePayload::ores,
		OrePulsePayload::new);

	@Override
	public Type<OrePulsePayload> type() {
		return TYPE;
	}
}
