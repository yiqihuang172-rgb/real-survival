package com.realsurvival.test;

import com.realsurvival.disc.Frost;
import com.realsurvival.disc.FrostDisc;
import com.realsurvival.disc.FrostDiscItem;
import com.realsurvival.disc.FrostDiscs;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class FrostDiscsTest implements FabricClientGameTest {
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
			context.waitTicks(20);
			this.crafting();
			this.uniqueness();
			this.looks();
			this.throwing();
			this.fighting();
			this.bouncing();
			this.blocks();
			this.destroying();
		}
		if (!this.failures.isEmpty()) {
			throw new AssertionError(String.join("\n", this.failures));
		}
	}

	private void crafting() {
		check(this.craftResult().is(FrostDiscs.ITEM), "the recipe should offer the discs while none exist");
		this.craftInto(0);
		this.context.waitTicks(3);
		check(this.discs() == 2 && this.inHand(InteractionHand.MAIN_HAND) && this.inHand(InteractionHand.OFF_HAND), "crafting once puts one disc in each hand");
		check(this.craftResult().isEmpty(), "the recipe should offer nothing once the pair exists");
	}

	private void uniqueness() {
		this.server.runCommand("give @a realsurvival:frost_disc");
		this.context.waitTicks(3);
		check(this.discs() == 2, "a third disc should vanish");
		this.server.runOnServer(s -> player(s).getInventory().setItem(8, player(s).getMainHandItem().copy()));
		this.context.waitTicks(3);
		check(this.discs() == 2, "a copied disc should vanish");
		// The rejected disc was refunded as materials, which must not take the disc's slot.
		this.server.runCommand("kill @e[type=item]");
		this.server.runCommand("clear @a blue_ice");
		this.server.runCommand("clear @a iron_ingot");
		this.server.runCommand("clear @a diamond");
		this.server.runOnServer(s -> player(s).drop(true));
		this.context.waitTicks(5);
		check(this.discs() == 1 && this.craftResult().isEmpty(), "a dropped disc still counts");
		this.server.runCommand("tp @e[type=item] @p");
		this.context.waitTicks(45);
		check(this.discs() == 2 && this.inHand(InteractionHand.MAIN_HAND) && this.craftResult().isEmpty(), "picking it up completes the pair again: " + this.discs()
			+ " " + this.server.computeOnServer(s -> player(s).getInventory().getNonEquipmentItems().toString()));
	}

	private void looks() {
		this.server.runCommand("time set noon");
		this.context.getInput().lookAt(0.0F, 0.0F);
		this.context.waitTicks(40);
		this.context.takeScreenshot("disc-first-person");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		this.context.waitTicks(20);
		this.context.takeScreenshot("disc-third-person");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private void throwing() {
		// Holding the button for a moment is still one throw.
		this.context.getInput().holdKeyFor(options -> options.keyUse, 6);
		this.context.waitTick();
		check(!this.inHand(InteractionHand.MAIN_HAND) && this.inHand(InteractionHand.OFF_HAND) && this.flying().size() == 1, "the first throw uses the right hand only");
		double widest = 0.0;
		double farthest = 0.0;
		boolean pictured = false;
		for (int i = 0; i < 80 && !this.flying().isEmpty(); i++) {
			Vec3 offset = this.server.computeOnServer(s -> discsInAir(s).stream().findFirst().map(d -> d.position().subtract(player(s).position())).orElse(Vec3.ZERO));
			widest = Math.max(widest, Math.abs(offset.x));
			farthest = Math.max(farthest, offset.z);
			if (!pictured && offset.z > 5.0) {
				pictured = true;
				this.context.takeScreenshot("disc-ellipse");
			}
			this.context.waitTick();
		}
		check(widest > 1.0 && widest < 2.0 && farthest > 12.0 && farthest < 15.0, "the disc should fly an ellipse: width " + widest + ", distance " + farthest);
		check(this.inHand(InteractionHand.MAIN_HAND), "the right disc should come back to its slot");

		this.context.waitTicks(3);
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(10);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(3);
		check(this.flying().size() == 2 && !this.inHand(InteractionHand.OFF_HAND), "the left disc can be thrown while the right one is away: " + this.flying().size());
		check(this.discs() == 2, "both items keep their slots while the discs fly");
		this.context.takeScreenshot("disc-both");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		check(this.waitForReturn(), "both discs should come back");
	}

	private void fighting() {
		// One monster in the crosshair, one beside it on the right-hand curve.
		this.server.runCommand("execute at @p run summon husk ~ ~ ~10 {NoAI:1b,Tags:[\"a\"]}");
		this.server.runCommand("execute at @p run summon husk ~-1.3 ~ ~5 {NoAI:1b,Tags:[\"b\"]}");
		this.context.waitTicks(5);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTick();
		this.waitForReturn();
		check(this.husk("a") < 20.0F, "the disc should hit the monster in the crosshair: " + this.husk("a"));
		check(this.husk("b") < 20.0F, "the disc should hit a monster beside its path: " + this.husk("b"));
		this.server.runCommand("kill @e[type=husk]");
		this.context.waitTicks(22);

		this.server.runCommand("execute at @p run summon husk ~ ~ ~10 {NoAI:1b,Tags:[\"e\"]}");
		this.context.waitTicks(3);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.waitFor(s -> !discsInAir(s).isEmpty(), 5);
		this.server.runCommand("execute as @e[type=husk] at @s run tp @s ~2.5 ~ ~");
		this.waitForReturn();
		check(this.husk("e") < 20.0F, "the disc should follow a target that moves aside: " + this.husk("e"));
		this.server.runCommand("kill @e[type=husk]");
		this.context.waitTicks(22);

		this.server.runCommand("execute at @p run summon husk ~ ~ ~3 {NoAI:1b,Tags:[\"c\"],attributes:[{id:\"minecraft:max_health\",base:100}],Health:100}");
		this.context.waitTicks(3);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(9);
		this.context.getInput().pressKey(options -> options.keyUse);
		check(this.waitFor(s -> husks(s).stream().anyMatch(Frost::isFrozen), 40), "three hits should freeze the target");
		this.context.takeScreenshot("disc-frozen");
		this.waitFor(s -> FrostDiscItem.isReady(player(s).getMainHandItem()), 40);
		float before = this.husk("c");
		boolean stillFrozen = this.server.computeOnServer(s -> {
			Husk husk = husks(s).getFirst();
			husk.damageCooldownTime = 0;
			boolean frozen = Frost.isFrozen(husk);
			player(s).attack(husk);
			return frozen;
		});
		this.context.waitTick();
		this.context.takeScreenshot("disc-shatter");
		float loss = before - this.husk("c");
		check(stillFrozen && loss > 4.0F, "a melee hit on a frozen target should shatter it: frozen=" + stillFrozen + " loss=" + loss);
		this.server.runCommand("kill @e[type=husk]");
		this.waitForReturn();
	}

	private void bouncing() {
		// A closed room, 9 wide and 12 long.
		this.server.runCommand("execute at @p run fill ~-5 ~-1 ~-3 ~5 ~5 ~10 sea_lantern hollow");
		this.context.waitTicks(10);
		this.context.getInput().lookAt(20.0F, 0.0F);
		this.context.getInput().pressKey(options -> options.keyUse);
		int bounces = 0;
		double fastest = 0.0;
		boolean inside = true;
		for (int i = 0; i < 100; i++) {
			this.context.waitTick();
			List<double[]> seen = this.flying();
			if (seen.isEmpty()) {
				break;
			}
			if (seen.getFirst()[0] > bounces) {
				bounces = (int) seen.getFirst()[0];
				if (bounces == 2) {
					this.context.takeScreenshot("disc-bounce");
				}
			}
			fastest = Math.max(fastest, seen.getFirst()[1]);
			inside &= Math.abs(seen.getFirst()[2]) <= 5.0 && seen.getFirst()[3] <= 10.0 && seen.getFirst()[3] >= -3.0;
		}
		check(bounces >= 2, "walls should bounce the disc: " + bounces);
		check(fastest > 1.6, "each bounce should make it faster: " + fastest);
		check(inside, "a bouncing disc should stay inside the room");
		check(this.waitForReturn(), "a bounced disc should come back");
		this.server.runCommand("execute at @p run fill ~-5 ~ ~-3 ~5 ~5 ~10 air");
		this.server.runCommand("execute at @p run fill ~-5 ~-1 ~-3 ~5 ~-1 ~10 grass_block");
	}

	private void blocks() {
		this.server.runCommand("execute at @p run fill ~-4 ~-1 ~3 ~4 ~-1 ~20 water");
		this.server.runCommand("execute at @p run fill ~-4 ~-2 ~3 ~4 ~-2 ~20 stone");
		this.server.runCommand("execute at @p run summon husk ~ ~ ~12 {NoAI:1b,NoGravity:1b,Tags:[\"d\"]}");
		this.server.runCommand("execute at @p run fill ~-4 ~-1 ~9 ~4 ~-1 ~9 netherrack");
		this.server.runCommand("execute at @p run fill ~-4 ~ ~9 ~4 ~ ~9 fire");
		this.context.getInput().lookAt(0.0F, 5.0F);
		this.context.waitTicks(5);
		int burning = this.server.computeOnServer(s -> {
			int fire = 0;
			for (int x = -4; x <= 4; x++) {
				fire += player(s).level().getBlockState(player(s).blockPosition().offset(x, 0, 9)).is(Blocks.FIRE) ? 1 : 0;
			}
			return fire;
		});
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(20);
		int[] result = this.server.computeOnServer(s -> {
			int ice = 0;
			for (BlockPos pos : BlockPos.betweenClosed(player(s).blockPosition().offset(-4, -1, 3), player(s).blockPosition().offset(4, -1, 20))) {
				ice += player(s).level().getBlockState(pos).is(Blocks.FROSTED_ICE) ? 1 : 0;
			}
			int fire = 0;
			for (int x = -4; x <= 4; x++) {
				fire += player(s).level().getBlockState(player(s).blockPosition().offset(x, 0, 9)).is(Blocks.FIRE) ? 1 : 0;
			}
			return new int[] {ice, fire};
		});
		this.context.takeScreenshot("disc-ice");
		check(result[0] > 0, "a disc skimming water should leave thin ice: " + result[0]);
		check(result[1] > 0 && result[1] < burning, "a disc should put out only the fire on its way: " + burning + " to " + result[1]);
		this.waitForReturn();
		this.server.runCommand("kill @e[type=husk]");
	}

	private void destroying() {
		this.server.runOnServer(s -> player(s).drop(true));
		this.context.waitTicks(3);
		this.server.runCommand("kill @e[type=item]");
		this.context.waitTicks(3);
		check(this.discs() == 1 && this.craftResult().is(FrostDiscs.ITEM), "a destroyed disc may be crafted again");
		this.craftInto(0);
		this.context.waitTicks(3);
		check(this.discs() == 2 && this.craftResult().isEmpty(), "crafting then only replaces the missing disc");
	}

	private void craftInto(int slot) {
		this.server.runOnServer(s -> {
			ItemStack stack = new ItemStack(FrostDiscs.ITEM);
			FrostDiscs.ITEM.onCraftedBy(stack, player(s));
			player(s).getInventory().setItem(slot, stack);
		});
	}

	private boolean waitForReturn() {
		boolean back = this.waitFor(s -> discsInAir(s).isEmpty() && FrostDiscItem.isReady(player(s).getMainHandItem()) && FrostDiscItem.isReady(player(s).getOffhandItem()), 150);
		this.context.waitTicks(3);
		return back;
	}

	private boolean waitFor(Predicate<MinecraftServer> condition, int ticks) {
		for (int i = 0; i < ticks; i++) {
			if (this.server.computeOnServer(condition::test)) {
				return true;
			}
			this.context.waitTick();
		}
		return false;
	}

	private ItemStack craftResult() {
		return this.server.computeOnServer(s -> {
			ItemStack b = new ItemStack(Items.BLUE_ICE);
			ItemStack i = new ItemStack(Items.IRON_INGOT);
			CraftingInput input = CraftingInput.of(3, 3, List.of(b, i, b, i, new ItemStack(Items.DIAMOND), i, b, i, b));
			return s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, player(s).level()).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
		});
	}

	/** Disc items the player owns, thrown or not. */
	private int discs() {
		return this.server.computeOnServer(s -> {
			int count = 0;
			for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) {
				count += player(s).getInventory().getItem(i).is(FrostDiscs.ITEM) ? 1 : 0;
			}
			return count;
		});
	}

	private boolean inHand(InteractionHand hand) {
		return this.server.computeOnServer(s -> FrostDiscItem.isReady(player(s).getItemInHand(hand)));
	}

	/** Bounces, speed, and x and z relative to the player for each disc in the air. */
	private List<double[]> flying() {
		return this.server.computeOnServer(s -> discsInAir(s).stream()
			.map(d -> new double[] {d.bounces(), d.speed(), d.getX() - player(s).getX(), d.getZ() - player(s).getZ()}).toList());
	}

	private static List<FrostDisc> discsInAir(MinecraftServer server) {
		return player(server).level().getEntitiesOfClass(FrostDisc.class, player(server).getBoundingBox().inflate(50));
	}

	private static List<Husk> husks(MinecraftServer server) {
		return player(server).level().getEntitiesOfClass(Husk.class, player(server).getBoundingBox().inflate(24));
	}

	private float husk(String tag) {
		return this.server.computeOnServer(s -> husks(s).stream().filter(h -> h.entityTags().contains(tag)).findFirst().map(Husk::getHealth).orElse(0.0F));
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
