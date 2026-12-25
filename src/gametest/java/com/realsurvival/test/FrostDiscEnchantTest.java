package com.realsurvival.test;

import com.realsurvival.disc.FrostDisc;
import com.realsurvival.disc.FrostDiscItem;
import com.realsurvival.disc.FrostDiscs;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;

/** Enchanting the frost discs: what they accept, and what it does to a thrown disc. */
public class FrostDiscEnchantTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		String only = System.getenv("REALSURVIVAL_TEST");
		if (only != null && !only.equals(this.getClass().getSimpleName())) {
			return;
		}
		this.context = context;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.server = world.getServer();
			this.server.runCommand("gamemode survival @a");
			this.server.runCommand("difficulty normal");
			this.server.runCommand("give @a realsurvival:frost_disc");
			context.waitTicks(20);
			this.table();
			float[] plain = this.throwAtHusk();
			this.anvil();
			float[] enchanted = this.throwAtHusk();
			System.out.println("plain " + plain[0] + " damage in " + plain[1] + " ticks, enchanted " + enchanted[0] + " in " + enchanted[1]);
			check(plain[0] > 0.0F && enchanted[0] > plain[0] + 2.0F, "sharpness should strengthen a throw: " + plain[0] + " to " + enchanted[0]);
			check(enchanted[1] < plain[1] * 0.8F, "loyalty should bring the disc back sooner: " + plain[1] + " to " + enchanted[1]);
			check(enchanted[2] == 3.0F, "looting should count while the disc is in the air: " + enchanted[2]);
		}
		if (!this.failures.isEmpty()) {
			throw new AssertionError(String.join("\n", this.failures));
		}
	}

	private void table() {
		String offers = this.server.computeOnServer(s -> {
			ItemStack disc = player(s).getMainHandItem();
			Set<String> names = new TreeSet<>();
			for (int power = 1; power <= 40; power++) {
				for (EnchantmentInstance offer : EnchantmentHelper.getAvailableEnchantmentResults(power, disc, registry(s).listElements().map(e -> (Holder<Enchantment>) e))) {
					names.add(offer.enchantment().unwrapKey().orElseThrow().identifier().getPath());
				}
			}
			return disc.isEnchantable() + " " + names;
		});
		check(offers.equals("true [bane_of_arthropods, looting, loyalty, sharpness, smite]"), "the enchanting table should offer only what suits a disc: " + offers);
	}

	/** Puts three books on the disc in a real anvil. */
	private void anvil() {
		String result = this.server.computeOnServer(s -> {
			ServerPlayer player = player(s);
			player.giveExperienceLevels(100);
			ItemStack fire = this.combine(player, player.getMainHandItem(), Enchantments.FIRE_ASPECT, 2);
			String costs = "fire aspect accepted: " + !fire.isEmpty();
			for (EnchantmentLevel book : List.of(new EnchantmentLevel(Enchantments.SHARPNESS, 5), new EnchantmentLevel(Enchantments.LOOTING, 3), new EnchantmentLevel(Enchantments.LOYALTY, 3))) {
				AnvilMenu menu = this.open(player, player.getMainHandItem(), book.key, book.level);
				costs += ", " + menu.getCost();
				player.getInventory().setItem(player.getInventory().getSelectedSlot(), menu.getSlot(2).getItem().copy());
			}
			return costs;
		});
		this.context.waitTicks(5);
		System.out.println("anvil: " + result);
		String disc = this.server.computeOnServer(s -> {
			ItemStack stack = player(s).getMainHandItem();
			return FrostDiscItem.isReady(stack) + " " + level(s, stack, Enchantments.SHARPNESS) + level(s, stack, Enchantments.LOOTING) + level(s, stack, Enchantments.LOYALTY)
				+ " " + FrostDiscItem.isReady(player(s).getOffhandItem());
		});
		check(result.startsWith("fire aspect accepted: false"), "a disc should refuse fire aspect");
		check(disc.equals("true 533 true"), "three books should all stick, and the pair should survive the anvil: " + disc);
	}

	private record EnchantmentLevel(ResourceKey<Enchantment> key, int level) {
	}

	private ItemStack combine(ServerPlayer player, ItemStack disc, ResourceKey<Enchantment> key, int level) {
		return this.open(player, disc, key, level).getSlot(2).getItem();
	}

	private AnvilMenu open(ServerPlayer player, ItemStack disc, ResourceKey<Enchantment> key, int level) {
		AnvilMenu menu = new AnvilMenu(1, player.getInventory());
		menu.getSlot(0).set(disc.copy());
		menu.getSlot(1).set(EnchantmentHelper.createBook(new EnchantmentInstance(registry(player.level().getServer()).getOrThrow(key), level)));
		menu.createResult();
		return menu;
	}

	/** Damage of one throw, ticks until the disc is back, and the looting level while it flies. */
	private float[] throwAtHusk() {
		this.server.runCommand("execute at @p run summon husk ~ ~ ~10 {NoAI:1b,attributes:[{id:\"minecraft:max_health\",base:100}],Health:100}");
		this.context.getInput().lookAt(0.0F, 0.0F);
		this.context.waitTicks(5);
		this.context.getInput().pressKey(options -> options.keyUse);
		float looting = 0.0F;
		int ticks = 0;
		boolean flown = false;
		for (; ticks < 150; ticks++) {
			boolean flying = this.server.computeOnServer(s -> !player(s).level().getEntitiesOfClass(FrostDisc.class, player(s).getBoundingBox().inflate(50)).isEmpty());
			if (flying && !flown) {
				flown = true;
				looting = this.server.computeOnServer(s -> EnchantmentHelper.getEnchantmentLevel(registry(s).getOrThrow(Enchantments.LOOTING), player(s)));
			}
			if (flown && !flying) {
				break;
			}
			if (flown && ticks == 5) {
				this.context.takeScreenshot("disc-enchanted");
			}
			this.context.waitTick();
		}
		float damage = this.server.computeOnServer(s -> 100.0F - player(s).level().getEntitiesOfClass(Husk.class, player(s).getBoundingBox().inflate(24)).getFirst().getHealth());
		this.server.runCommand("kill @e[type=husk]");
		this.context.waitTicks(22);
		return new float[] {damage, ticks, looting};
	}

	private static int level(MinecraftServer server, ItemStack stack, ResourceKey<Enchantment> key) {
		return EnchantmentHelper.getItemEnchantmentLevel(registry(server).getOrThrow(key), stack);
	}

	private static Registry<Enchantment> registry(MinecraftServer server) {
		return server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private void check(boolean ok, String message) {
		System.out.println((ok ? "[CHECK ok] " : "[CHECK FAILED] ") + message);
		if (!ok) {
			this.failures.add(message);
		}
	}
}
