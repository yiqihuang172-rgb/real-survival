package com.realsurvival.warden;

import com.realsurvival.RealSurvival;
import java.util.List;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;

/** Registers the Warden pickaxe. */
public final class WardenPickaxe {
	/** As strong as netherite, repaired with echo shards. */
	private static final ToolMaterial MATERIAL = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2031, 9.0F, 4.0F, 15,
		TagKey.create(Registries.ITEM, RealSurvival.id("warden_tool_materials")));
	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, RealSurvival.id("warden_pickaxe"));
	public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, new WardenPickaxeItem(new Item.Properties()
		.setId(ITEM_KEY)
		.pickaxe(MATERIAL, 1.0F, -2.8F)
		.rarity(Rarity.RARE)
		.fireResistant()
		.component(DataComponents.LORE, new ItemLore(List.of(lore("dig"), lore("pulse"))))));

	private WardenPickaxe() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(OrePulsePayload.TYPE, OrePulsePayload.CODEC);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> output.accept(ITEM));
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer serverPlayer) {
				WardenPickaxeItem.digAround(serverPlayer, pos, state);
			}
		});
	}

	private static Component lore(String key) {
		return Component.translatable("item.realsurvival.warden_pickaxe." + key).withStyle(style -> style.withColor(ChatFormatting.DARK_AQUA).withItalic(false));
	}
}
