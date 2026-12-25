package com.realsurvival.disc;

import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.item.v1.EnchantingContext;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** One disc of the pair. While it flies the item stays in its slot as a ghost, marked by {@link FrostDiscs#BACK_AT}. */
public class FrostDiscItem extends Item {
	/** Hits for 6, a little faster than a sword. */
	static final ItemAttributeModifiers ATTRIBUTES = ItemAttributeModifiers.builder()
		.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 5.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
		.add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.2, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
		.build();
	/** The enchantments that do something for a disc, in the hand or in the air. It never wears out and must not set anything on fire. */
	private static final Set<ResourceKey<Enchantment>> ENCHANTMENTS = Set.of(
		Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS, Enchantments.LOOTING, Enchantments.LOYALTY);
	/** Keeps one long click from throwing both discs. */
	private static final int THROW_COOLDOWN = 8;

	public FrostDiscItem(Item.Properties properties) {
		super(properties);
	}

	public static boolean isLeft(ItemStack stack) {
		return stack.getOrDefault(FrostDiscs.LEFT, false);
	}

	/** Whether this stack is a disc that is in its owner's hand and not in the air. */
	public static boolean isReady(ItemStack stack) {
		return stack.is(FrostDiscs.ITEM) && !stack.has(FrostDiscs.BACK_AT);
	}

	private static void setReady(ItemStack stack) {
		stack.remove(FrostDiscs.BACK_AT);
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ATTRIBUTES);
	}

	@Override
	public boolean canBeEnchantedWith(ItemStack stack, Holder<Enchantment> enchantment, EnchantingContext context) {
		return enchantment.unwrapKey().filter(ENCHANTMENTS::contains).isPresent();
	}

	/** The game asks the main hand first, so the off hand throws only while the main hand's disc is away. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!isReady(stack)) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel) {
			boolean rightArm = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
			serverLevel.addFreshEntity(new FrostDisc(serverLevel, player, stack, rightArm));
			level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8F, 1.5F);
			level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.6F);
			player.awardStat(Stats.ITEM_USED.get(this));
		}
		stack.set(FrostDiscs.BACK_AT, level.getGameTime() + FrostDisc.MAX_LIFE + 20);
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		player.getCooldowns().addCooldown(stack, THROW_COOLDOWN);
		return InteractionResult.SUCCESS;
	}

	/** Called by a disc that reached its owner. */
	static void returnDisc(Player player, @Nullable UUID pair, boolean left) {
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.is(FrostDiscs.ITEM) && isLeft(stack) == left && pair != null && pair.equals(stack.get(FrostDiscs.PAIR_ID))) {
				setReady(stack);
				return;
			}
		}
	}

	@Override
	public float getAttackDamageBonus(Entity victim, float damage, DamageSource source) {
		return victim instanceof LivingEntity target && source.getWeaponItem() != null && isReady(source.getWeaponItem()) && Frost.isFrozen(target)
			? Frost.SHATTER_DAMAGE : 0.0F;
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (!isReady(stack) || !(target.level() instanceof ServerLevel level)) {
			return;
		}
		if (Frost.isFrozen(target)) {
			Frost.shatter(target, level);
		}
		Frost.slow(target, 40);
	}

	@Override
	public void onCraftedPostProcess(ItemStack stack, Level level) {
		if (level instanceof ServerLevel serverLevel) {
			FrostDiscClaim.get(serverLevel.getServer()).claim(stack);
		}
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		if (!(owner instanceof ServerPlayer player)) {
			return;
		}
		FrostDiscClaim claim = FrostDiscClaim.get(level.getServer());
		if (!claim.isGenuine(stack, level.getGameTime())) {
			// Two crafting tables can offer a pair at the same moment; the slower player gets the materials back.
			boolean refund = !stack.has(FrostDiscs.PAIR_ID) && !player.isCreative();
			stack.setCount(0);
			player.sendOverlayMessage(Component.translatable("message.realsurvival.frost_discs_unique").withStyle(ChatFormatting.AQUA));
			if (refund) {
				player.spawnAtLocation(level, new ItemStack(Items.BLUE_ICE, 4));
				player.spawnAtLocation(level, new ItemStack(Items.IRON_INGOT, 4));
				player.spawnAtLocation(level, new ItemStack(Items.DIAMOND));
			}
			return;
		}

		ItemStack left = claim.takeOwedLeft();
		if (!left.isEmpty()) {
			if (player.getOffhandItem().isEmpty()) {
				player.setItemInHand(InteractionHand.OFF_HAND, left);
			} else if (!player.getInventory().add(left)) {
				player.spawnAtLocation(level, left);
			}
		}
		if (stack.has(FrostDiscs.BACK_AT) && level.getGameTime() >= stack.getOrDefault(FrostDiscs.BACK_AT, 0L)) {
			setReady(stack);
		}
	}

	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
		return false;
	}
}
