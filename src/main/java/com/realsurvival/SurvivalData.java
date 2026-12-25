package com.realsurvival;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;

import io.netty.buffer.ByteBuf;

/** Per-player state: saved with the player, sent to that player's client, reset on death. */
public record SurvivalData(float water, float temperature) {
	public static final float MAX_WATER = 20.0F;
	public static final float NORMAL_TEMPERATURE = 37.0F;
	public static final SurvivalData DEFAULT = new SurvivalData(MAX_WATER, NORMAL_TEMPERATURE);

	private static final Codec<SurvivalData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.FLOAT.fieldOf("water").forGetter(SurvivalData::water),
		Codec.FLOAT.fieldOf("temperature").forGetter(SurvivalData::temperature)
	).apply(i, SurvivalData::new));

	private static final StreamCodec<ByteBuf, SurvivalData> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.FLOAT, SurvivalData::water,
		ByteBufCodecs.FLOAT, SurvivalData::temperature,
		SurvivalData::new
	);

	private static final AttachmentType<SurvivalData> TYPE = AttachmentRegistry.create(RealSurvival.id("survival"), builder -> builder
		.persistent(CODEC)
		.syncWith(STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	public SurvivalData {
		water = Math.clamp(water, 0.0F, MAX_WATER);
	}

	static void init() {
		// Loads this class, which registers the attachment.
	}

	public static SurvivalData get(Player player) {
		return player.getAttachedOrElse(TYPE, DEFAULT);
	}

	public static void set(Player player, SurvivalData data) {
		if (!data.equals(get(player))) {
			player.setAttached(TYPE, data);
		}
	}
}
