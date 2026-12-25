package com.realsurvival.test;

import com.realsurvival.warden.WardenPickaxe;
import com.realsurvival.warden.WardenPickaxeItem;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class WardenPickaxeTest implements FabricClientGameTest {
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
			this.server.runCommand("difficulty peaceful");
			this.server.runCommand("time set noon");
			context.waitTicks(20);
			this.crafting();
			this.looks();
			this.digging();
			this.pulse();
			this.digDown();
		}
		if (!this.failures.isEmpty()) {
			throw new AssertionError(String.join("\n", this.failures));
		}
	}

	private void crafting() {
		ItemStack made = this.server.computeOnServer(s -> {
			ItemStack d = new ItemStack(Items.DIAMOND);
			ItemStack e = new ItemStack(Items.ECHO_SHARD);
			ItemStack stick = new ItemStack(Items.STICK);
			CraftingInput input = CraftingInput.of(3, 3, List.of(d, new ItemStack(Items.SCULK_CATALYST), d, e, stick, e, ItemStack.EMPTY, stick, ItemStack.EMPTY));
			return s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, player(s).level()).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
		});
		check(made.is(WardenPickaxe.ITEM), "the recipe should make the pickaxe: " + made);
		this.server.runCommand("item replace entity @a weapon.mainhand with realsurvival:warden_pickaxe");
		this.context.waitTicks(10);
		check(this.server.computeOnServer(s -> tool(s).is(ItemTags.PICKAXES) && tool(s).isEnchantable() && tool(s).isValidRepairItem(new ItemStack(Items.ECHO_SHARD))),
			"it should count as a pickaxe, be enchantable and be repaired with echo shards");
	}

	private void looks() {
		this.context.getInput().lookAt(0.0F, 0.0F);
		this.context.waitTicks(20);
		this.context.takeScreenshot("pick-day");
		this.server.runCommand("time set midnight");
		this.context.waitTicks(20);
		this.context.takeScreenshot("pick-night");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		this.context.waitTicks(10);
		this.context.takeScreenshot("pick-third-person");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		this.server.runCommand("time set noon");
	}

	private void digging() {
		this.wall();
		this.server.runCommand("execute at @p run setblock ~1 ~1 ~2 iron_ore");
		this.server.runCommand("execute at @p run setblock ~-1 ~2 ~2 obsidian");
		this.server.runCommand("execute at @p run setblock ~-1 ~ ~2 furnace");
		this.context.waitTicks(5);
		int worn = this.damage();
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 7);
		this.context.waitTicks(2);
		this.context.takeScreenshot("pick-3x3");
		int left = this.solid(2);
		check(left == 2, "one hit should clear the 3x3 face except obsidian and furnace: " + left + " left");
		check(this.block(-1, 2, 2) == Blocks.OBSIDIAN && this.block(-1, 0, 2) == Blocks.FURNACE, "much harder blocks and machines stay");
		check(this.solid(3) == 9 && this.block(2, 1, 2) == Blocks.STONE, "only one layer of 3x3 should be dug");
		check(this.damage() - worn == 7, "each block should wear the tool once: " + (this.damage() - worn));
		check(this.ownsRawIron(), "ore in the 3x3 should drop its raw metal");

		this.wall();
		this.context.waitTicks(5);
		// The game waits five ticks after each broken block before it starts on the next.
		this.context.getInput().holdKey(options -> options.keyShift);
		this.context.waitTicks(3);
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 12);
		this.context.getInput().releaseKey(options -> options.keyShift);
		this.context.waitTicks(3);
		check(this.solid(2) == 8, "sneaking should dig a single block: " + (9 - this.solid(2)));

		// Dirt is no job for a pickaxe, so it must not set off the 3x3 either.
		this.wall();
		this.server.runCommand("execute at @p run setblock ~ ~1 ~2 dirt");
		this.context.waitTicks(5);
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 18);
		this.context.waitTicks(2);
		check(this.solid(2) == 8, "digging dirt should not take the stone around it: " + this.solid(2));
	}

	private void pulse() {
		this.wall();
		this.server.runCommand("execute at @p run setblock ~2 ~2 ~6 diamond_ore");
		this.server.runCommand("execute at @p run setblock ~3 ~2 ~6 diamond_ore");
		this.server.runCommand("execute at @p run setblock ~-3 ~3 ~8 deepslate_gold_ore");
		this.server.runCommand("execute at @p run setblock ~-1 ~1 ~4 ancient_debris");
		this.server.runCommand("execute at @p run setblock ~ ~1 ~14 coal_ore");
		this.context.waitTicks(5);
		int found = this.server.computeOnServer(s -> WardenPickaxeItem.findOres(player(s).level(), BlockPos.containing(player(s).getEyePosition())).size());
		check(found == 4, "the pulse should find the ores within 10 blocks only: " + found);
		int worn = this.damage();
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(6);
		this.context.takeScreenshot("pick-pulse-wave");
		this.context.waitTicks(30);
		this.context.takeScreenshot("pick-pulse-ores");
		check(this.damage() - worn == 5 && this.server.computeOnServer(s -> player(s).getCooldowns().isOnCooldown(tool(s))), "a pulse should wear the tool by 5 and start a cooldown: " + (this.damage() - worn));
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(2);
		check(this.damage() - worn == 5, "no second pulse during the cooldown");
		this.context.waitTicks(110);
		this.context.takeScreenshot("pick-pulse-over");
	}

	private void digDown() {
		this.server.runCommand("execute at @p run fill ~-2 ~-1 ~-2 ~2 ~-1 ~2 stone");
		BlockPos feet = this.server.computeOnServer(s -> player(s).blockPosition());
		this.context.getInput().lookAt(0.0F, 90.0F);
		this.context.waitTicks(3);
		this.context.getInput().holdKeyFor(options -> options.keyAttack, 12);
		this.context.waitTicks(3);
		int left = this.server.computeOnServer(s -> {
			int count = 0;
			for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, -1, 1))) {
				count += player(s).level().getBlockState(pos).isAir() ? 0 : 1;
			}
			return count;
		});
		check(left == 0, "digging down should clear a flat 3x3: " + left + " left");
	}

	/** Solid stone from two blocks in front of the player. */
	private void wall() {
		this.server.runCommand("kill @e[type=item]");
		this.server.runCommand("execute at @p run fill ~-6 ~ ~2 ~6 ~6 ~15 stone");
	}

	/** How many of the nine blocks in front of the player still stand. */
	private int solid(int z) {
		int count = 0;
		for (int x = -1; x <= 1; x++) {
			for (int y = 0; y <= 2; y++) {
				count += this.block(x, y, z) == Blocks.AIR ? 0 : 1;
			}
		}
		return count;
	}

	private Block block(int x, int y, int z) {
		return this.server.computeOnServer(s -> player(s).level().getBlockState(player(s).blockPosition().offset(x, y, z)).getBlock());
	}

	private boolean ownsRawIron() {
		return this.server.computeOnServer(s -> player(s).getInventory().contains(stack -> stack.is(Items.RAW_IRON))
			|| !player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(8), e -> e.getItem().is(Items.RAW_IRON)).isEmpty());
	}

	private int damage() {
		return this.server.computeOnServer(s -> tool(s).getDamageValue());
	}

	private static ItemStack tool(MinecraftServer server) {
		return player(server).getMainHandItem();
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
