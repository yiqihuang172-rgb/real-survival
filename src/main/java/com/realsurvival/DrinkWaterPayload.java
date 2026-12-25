package com.realsurvival;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent when the player sneaks and right-clicks water with an empty hand; vanilla sends nothing for that. */
public record DrinkWaterPayload() implements CustomPacketPayload {
	public static final DrinkWaterPayload INSTANCE = new DrinkWaterPayload();
	public static final Type<DrinkWaterPayload> TYPE = new Type<>(RealSurvival.id("drink_water"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DrinkWaterPayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public Type<DrinkWaterPayload> type() {
		return TYPE;
	}
}
