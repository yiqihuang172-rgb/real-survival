package com.realsurvival.mask;

import com.realsurvival.RealSurvival;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Sent once the wearer of the mask has marked both points: the directions in which they lie, seen from the eyes. */
public record BloodWavePayload(Vec3 first, Vec3 second) implements CustomPacketPayload {
	public static final Type<BloodWavePayload> TYPE = new Type<>(RealSurvival.id("blood_wave"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BloodWavePayload> CODEC = StreamCodec.composite(
		Vec3.STREAM_CODEC, BloodWavePayload::first, Vec3.STREAM_CODEC, BloodWavePayload::second, BloodWavePayload::new);

	@Override
	public Type<BloodWavePayload> type() {
		return TYPE;
	}
}
