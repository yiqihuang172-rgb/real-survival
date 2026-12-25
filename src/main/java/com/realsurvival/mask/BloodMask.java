package com.realsurvival.mask;

import com.realsurvival.RealSurvival;
import java.util.List;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;

/** The blood chain mask: its wearer marks two points in the air and sends a crimson wave out between them. */
public final class BloodMask {
	/** Both points lie this far from the eyes, inside the block in front of the player. */
	public static final double REACH = 1.3;
	/** Points closer together than this give no wave worth the name. */
	public static final double MIN_WIDTH = 0.35;
	/** Marks further apart than a right angle would no longer lie in front of the player. */
	private static final double MIN_DOT = -0.05;
	private static final int COOLDOWN = 50;
	private static final int WEAR = 2;

	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, RealSurvival.id("blood_mask"));
	public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, new Item(new Item.Properties()
		.setId(ITEM_KEY)
		.durability(420)
		.enchantable(12)
		.repairable(Items.IRON_CHAIN)
		.rarity(Rarity.RARE)
		.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setEquipSound(SoundEvents.ARMOR_EQUIP_CHAIN).build())
		.attributes(ItemAttributeModifiers.builder()
			.add(Attributes.ARMOR, new AttributeModifier(RealSurvival.id("blood_mask_armor"), 3.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.HEAD)
			.build())
		.component(DataComponents.LORE, new ItemLore(List.of(lore("mark"), lore("wave"))))));

	private static final ResourceKey<EntityType<?>> WAVE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, RealSurvival.id("blood_wave"));
	public static final EntityType<BloodWave> WAVE = Registry.register(BuiltInRegistries.ENTITY_TYPE, WAVE_KEY,
		EntityType.Builder.<BloodWave>of(BloodWave::new, MobCategory.MISC)
			.sized(0.5F, 0.5F).noSave().noSummon().noLootTable().fireImmune().clientTrackingRange(8).updateInterval(1)
			.build(WAVE_KEY));

	public static final Holder<MobEffect> BLEEDING = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, RealSurvival.id("bleeding"), new BleedingEffect());

	private BloodMask() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> output.accept(ITEM));
		PayloadTypeRegistry.serverboundPlay().register(BloodWavePayload.TYPE, BloodWavePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(BloodWavePayload.TYPE, (payload, context) -> launch(context.player(), payload));
	}

	/** Whether the player wears a mask that is ready. */
	public static boolean isReady(Player player) {
		ItemStack mask = player.getItemBySlot(EquipmentSlot.HEAD);
		return mask.is(ITEM) && !player.isSpectator() && player.isAlive() && !player.getCooldowns().isOnCooldown(mask);
	}

	private static void launch(ServerPlayer player, BloodWavePayload marks) {
		// The client only says where it aimed; everything else is decided here.
		if (!isReady(player) || !isDirection(marks.first()) || !isDirection(marks.second())) {
			return;
		}
		Vec3 first = marks.first().normalize();
		Vec3 second = marks.second().normalize();
		// The server's own idea of where the player looks lags behind a quick flick, so it is no use as a check.
		if (first.dot(second) < MIN_DOT || first.distanceTo(second) * REACH < MIN_WIDTH * 0.9) {
			return;
		}
		ServerLevel level = player.level();
		level.addFreshEntity(new BloodWave(level, player, first.scale(REACH), second.scale(REACH)));
		level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 0.6F);
		level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.35F, 1.7F);
		ItemStack mask = player.getItemBySlot(EquipmentSlot.HEAD);
		player.getCooldowns().addCooldown(mask, COOLDOWN);
		mask.hurtAndBreak(WEAR, player, EquipmentSlot.HEAD);
	}

	private static boolean isDirection(Vec3 vector) {
		double length = vector.lengthSqr();
		return Double.isFinite(length) && length > 0.5 && length < 2.0;
	}

	private static Component lore(String key) {
		return Component.translatable("item.realsurvival.blood_mask." + key).withStyle(style -> style.withColor(ChatFormatting.DARK_RED).withItalic(false));
	}
}
