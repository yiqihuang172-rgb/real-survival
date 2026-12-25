package com.realsurvival.client;

import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.realsurvival.RealSurvival;
import java.util.Optional;
import java.util.function.Supplier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** An item model that turns smoothly around the axis pointing out of its face. */
final class SpinningItemModel implements ItemModel {
	private final ItemQuads quads;
	private final Supplier<Vector3fc[]> extents;
	private final ModelRenderProperties properties;
	private final Matrix4fc transformation;
	private final float degreesPerSecond;

	private SpinningItemModel(QuadCollection quads, ModelRenderProperties properties, Matrix4fc transformation, float degreesPerSecond) {
		this.quads = ItemQuads.split(quads.getAll());
		Vector3fc[] corners = CuboidItemModelWrapper.computeExtents(quads.getAll());
		this.extents = () -> corners;
		this.properties = properties;
		this.transformation = transformation;
		this.degreesPerSecond = degreesPerSecond;
	}

	static void init() {
		Registry.register(BuiltInClientRegistries.ITEM_MODEL_TYPE, RealSurvival.id("spinning"), Unbaked.MAP_CODEC);
	}

	@Override
	public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext displayContext,
		@Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
		output.appendModelIdentityElement(this);
		output.setAnimated();
		ItemStackRenderState.LayerRenderState layer = output.newLayer();
		if (item.hasFoil()) {
			layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
			output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
		}
		double turns = Util.getMillis() / 1000.0 * this.degreesPerSecond / 360.0;
		float angle = (float) ((turns - Math.floor(turns)) * Math.PI * 2.0);
		layer.setExtents(this.extents);
		layer.setLocalTransform(new Matrix4f(this.transformation).translate(0.5F, 0.5F, 0.5F).rotateZ(angle).translate(-0.5F, -0.5F, -0.5F));
		this.properties.applyToLayer(layer, displayContext);
		layer.setQuads(this.quads);
	}

	record Unbaked(Identifier model, float degreesPerSecond) implements ItemModel.Unbaked {
		static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Identifier.CODEC.fieldOf("model").forGetter(Unbaked::model),
			Codec.FLOAT.fieldOf("degrees_per_second").forGetter(Unbaked::degreesPerSecond)
		).apply(i, Unbaked::new));

		@Override
		public void resolveDependencies(Resolver resolver) {
			resolver.markDependency(this.model);
		}

		@Override
		public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
			ResolvedModel resolved = context.blockModelBaker().getModel(this.model);
			TextureSlots textures = resolved.getTopTextureSlots();
			QuadCollection quads = resolved.bakeTopGeometry(textures, context.blockModelBaker(), BlockModelRotation.IDENTITY);
			ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(context.blockModelBaker(), resolved, textures);
			return new SpinningItemModel(quads, properties, Transformation.compose(transformation, Optional.empty()), this.degreesPerSecond);
		}

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}
	}
}
