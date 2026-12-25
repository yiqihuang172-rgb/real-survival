package com.realsurvival.disc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.realsurvival.RealSurvival;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** World-wide record of the only pair of frost discs that may exist: one right disc and one left disc. */
public final class FrostDiscClaim extends SavedData {
	private static final Codec<FrostDiscClaim> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.CODEC.optionalFieldOf("pair").forGetter(claim -> Optional.ofNullable(claim.pair)),
		Codec.BOOL.fieldOf("right").forGetter(claim -> claim.exists[0]),
		Codec.BOOL.fieldOf("left").forGetter(claim -> claim.exists[1]),
		Codec.BOOL.fieldOf("left_owed").forGetter(claim -> claim.leftOwed)
	).apply(i, (pair, right, left, owed) -> new FrostDiscClaim(pair.orElse(null), right, left, owed)));
	private static final SavedDataType<FrostDiscClaim> TYPE = new SavedDataType<>(
		RealSurvival.id("frost_discs"), () -> new FrostDiscClaim(null, false, false, false), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private @Nullable UUID pair;
	/** Index 0 is the right disc, 1 the left. */
	private final boolean[] exists;
	/** A new pair is crafted as its right disc; whoever carries that first receives the left one. */
	private boolean leftOwed;
	// The same disc seen twice in one tick means one of them is a copy.
	private final long[] lastSeenTime = {-1, -1};
	private final @Nullable ItemStack[] lastSeen = new ItemStack[2];

	private FrostDiscClaim(@Nullable UUID pair, boolean right, boolean left, boolean leftOwed) {
		this.pair = pair;
		this.exists = new boolean[] {right, left};
		this.leftOwed = leftOwed;
	}

	public static FrostDiscClaim get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public boolean isComplete() {
		return this.exists[0] && (this.exists[1] || this.leftOwed);
	}

	/** Turns a blank disc into the world's pair, or into the disc that the pair is missing. */
	public void claim(ItemStack stack) {
		if (stack.has(FrostDiscs.PAIR_ID) || this.isComplete()) {
			return;
		}
		if (this.pair == null) {
			this.pair = UUID.randomUUID();
			this.leftOwed = true;
		}
		int side = this.exists[0] ? 1 : 0;
		this.exists[side] = true;
		this.mark(stack, side);
		this.setDirty();
	}

	/** The left disc of a freshly crafted pair, once. */
	ItemStack takeOwedLeft() {
		if (!this.leftOwed) {
			return ItemStack.EMPTY;
		}
		ItemStack left = new ItemStack(FrostDiscs.ITEM);
		this.leftOwed = false;
		this.exists[1] = true;
		this.mark(left, 1);
		this.setDirty();
		return left;
	}

	/** Whether a disc that somebody carries belongs to the world's pair. */
	public boolean isGenuine(ItemStack stack, long gameTime) {
		this.claim(stack);
		UUID id = stack.get(FrostDiscs.PAIR_ID);
		if (id == null) {
			return false;
		}
		int side = side(stack);
		if (this.pair == null) {
			// The record was reset although this disc still exists.
			this.pair = id;
		}
		if (!id.equals(this.pair) || this.lastSeenTime[side] == gameTime && this.lastSeen[side] != stack) {
			return false;
		}
		if (!this.exists[side]) {
			this.exists[side] = true;
			this.setDirty();
		}
		this.lastSeenTime[side] = gameTime;
		this.lastSeen[side] = stack;
		return true;
	}

	/** One disc was destroyed. */
	public void release(ItemStack stack) {
		UUID id = stack.get(FrostDiscs.PAIR_ID);
		if (id != null && id.equals(this.pair)) {
			this.exists[side(stack)] = false;
			if (!this.exists[0] && !this.exists[1]) {
				this.reset();
			}
			this.setDirty();
		}
	}

	public void reset() {
		this.pair = null;
		this.exists[0] = false;
		this.exists[1] = false;
		this.leftOwed = false;
		this.setDirty();
	}

	private void mark(ItemStack stack, int side) {
		stack.set(FrostDiscs.PAIR_ID, this.pair);
		stack.set(FrostDiscs.LEFT, side == 1);
	}

	private static int side(ItemStack stack) {
		return FrostDiscItem.isLeft(stack) ? 1 : 0;
	}
}
