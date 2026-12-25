package com.realsurvival.disc;

import com.mojang.serialization.Codec;
import com.realsurvival.RealSurvival;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

/** Registers everything that belongs to the frost discs: a pair of discs, one item for each hand. */
public final class FrostDiscs {
	/** Identifies the one pair the world allows. */
	public static final DataComponentType<UUID> PAIR_ID = component("pair_id", DataComponentType.<UUID>builder()
		.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build());
	/** Whether this is the left-hand disc of the pair. */
	public static final DataComponentType<Boolean> LEFT = component("left", DataComponentType.<Boolean>builder()
		.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
	/** Present while the disc flies: the game time at which it is back no matter what, so it can never be lost. */
	public static final DataComponentType<Long> BACK_AT = component("back_at", DataComponentType.<Long>builder()
		.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());

	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, RealSurvival.id("frost_disc"));
	public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, new FrostDiscItem(new Item.Properties()
		.setId(ITEM_KEY)
		.stacksTo(1)
		.rarity(Rarity.EPIC)
		.fireResistant()
		.enchantable(15)
		.attributes(FrostDiscItem.ATTRIBUTES)
		.component(DataComponents.LORE, new ItemLore(List.of(
			lore("unique", ChatFormatting.AQUA), lore("throw", ChatFormatting.GRAY), lore("bounce", ChatFormatting.GRAY), lore("shatter", ChatFormatting.GRAY)
		)))));

	private static final ResourceKey<EntityType<?>> ENTITY_KEY = ResourceKey.create(Registries.ENTITY_TYPE, RealSurvival.id("frost_disc"));
	public static final EntityType<FrostDisc> ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE, ENTITY_KEY,
		EntityType.Builder.<FrostDisc>of(FrostDisc::new, MobCategory.MISC)
			.sized(0.7F, 0.25F).noSave().noSummon().noLootTable().fireImmune().clientTrackingRange(8).updateInterval(1)
			.build(ENTITY_KEY));

	/** A slow, swaying snowflake. */
	public static final SimpleParticleType DRIFTING_SNOW = Registry.register(BuiltInRegistries.PARTICLE_TYPE, RealSurvival.id("drifting_snow"),
		FabricParticleTypes.simple());

	// Vanilla's glass sounds, which have no constants of their own.
	static final SoundEvent ICE_BREAK = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.glass.break"));
	static final SoundEvent ICE_HIT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.glass.hit"));

	private FrostDiscs() {
	}

	public static void init() {
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, RealSurvival.id("frost_disc"), FrostDiscRecipe.SERIALIZER);
		Frost.init();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> output.accept(ITEM));

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().is(ITEM)) {
				item.setUnlimitedLifetime();
			}
		});
		// Destroyed for good (void, explosion): that disc may be forged again.
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().is(ITEM)
				&& entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy()) {
				FrostDiscClaim.get(level.getServer()).release(item.getItem());
			}
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("realsurvival")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
			.then(Commands.literal("reset_frost_discs").executes(command -> {
				FrostDiscClaim.get(command.getSource().getServer()).reset();
				command.getSource().sendSuccess(() -> Component.translatable("commands.realsurvival.reset_frost_discs"), true);
				return 1;
			}))));
	}

	private static <T> DataComponentType<T> component(String name, DataComponentType<T> type) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, RealSurvival.id(name), type);
	}

	private static Component lore(String key, ChatFormatting color) {
		return Component.translatable("item.realsurvival.frost_disc." + key).withStyle(style -> style.withColor(color).withItalic(false));
	}
}
