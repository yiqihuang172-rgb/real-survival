package com.realsurvival.disc;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

/** A shaped recipe that only works while the world's pair is incomplete. */
public class FrostDiscRecipe extends ShapedRecipe {
	private static final MapCodec<ShapedRecipe> MAP_CODEC = RecordCodecBuilder.<FrostDiscRecipe>mapCodec(i -> i.group(
		Recipe.CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
		CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(r -> r.bookInfo),
		ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.shape),
		ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> r.output)
	).apply(i, FrostDiscRecipe::new)).xmap(r -> r, r -> (FrostDiscRecipe) r);
	private static final StreamCodec<RegistryFriendlyByteBuf, ShapedRecipe> STREAM_CODEC = StreamCodec.<RegistryFriendlyByteBuf, FrostDiscRecipe, Recipe.CommonInfo, CraftingRecipe.CraftingBookInfo, ShapedRecipePattern, ItemStackTemplate>composite(
		Recipe.CommonInfo.STREAM_CODEC, r -> r.commonInfo,
		CraftingRecipe.CraftingBookInfo.STREAM_CODEC, r -> r.bookInfo,
		ShapedRecipePattern.STREAM_CODEC, r -> r.shape,
		ItemStackTemplate.STREAM_CODEC, r -> r.output,
		FrostDiscRecipe::new
	).map(r -> r, r -> (FrostDiscRecipe) r);
	public static final RecipeSerializer<ShapedRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

	private final ShapedRecipePattern shape;
	private final ItemStackTemplate output;

	public FrostDiscRecipe(Recipe.CommonInfo commonInfo, CraftingRecipe.CraftingBookInfo bookInfo, ShapedRecipePattern pattern, ItemStackTemplate result) {
		super(commonInfo, bookInfo, pattern, result);
		this.shape = pattern;
		this.output = result;
	}

	@Override
	public RecipeSerializer<ShapedRecipe> getSerializer() {
		return SERIALIZER;
	}

	@Override
	public boolean matches(CraftingInput input, Level level) {
		return super.matches(input, level) && !(level instanceof ServerLevel server && FrostDiscClaim.get(server.getServer()).isComplete());
	}
}
