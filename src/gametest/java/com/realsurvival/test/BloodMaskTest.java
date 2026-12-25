package com.realsurvival.test;

import com.realsurvival.mask.BloodMask;
import com.realsurvival.mask.BloodWave;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.CameraType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

public class BloodMaskTest implements FabricClientGameTest {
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
			this.server.runCommand("time set noon");
			this.server.runCommand("effect give @a resistance infinite 4 true");
			context.waitTicks(20);
			this.looks();
			this.marking();
			this.fighting();
			this.walls();
		}
		if (!this.failures.isEmpty()) {
			throw new AssertionError(String.join("\n", this.failures));
		}
	}

	private void looks() {
		ItemStack made = this.server.computeOnServer(s -> {
			ItemStack c = new ItemStack(Items.IRON_CHAIN);
			ItemStack i = new ItemStack(Items.IRON_INGOT);
			ItemStack f = new ItemStack(Items.FERMENTED_SPIDER_EYE);
			CraftingInput input = CraftingInput.of(3, 3, List.of(c, i, c, f, new ItemStack(Items.REDSTONE_BLOCK), f, c, i, c));
			return s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, player(s).level()).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
		});
		check(made.is(BloodMask.ITEM), "the recipe should make the mask: " + made);
		this.context.getInput().lookAt(0.0F, 0.0F);
		String[] turns = {"0f,0f,0f,1f", "0f,0.38f,0f,0.92f", "0f,0.68f,0f,0.73f"};
		for (int i = 0; i < turns.length; i++) {
			this.server.runCommand("execute at @p run summon item_display ~" + (2.3 - i * 2.3) + " ~1.6 ~3.6 {Rotation:[180f,0f],item:{id:\"realsurvival:blood_mask\"},transformation:{translation:[0f,0f,0f],scale:[1.9f,1.9f,1.9f],left_rotation:["
				+ turns[i] + "],right_rotation:[0f,0f,0f,1f]}}");
		}
		this.context.waitTicks(20);
		this.context.takeScreenshot("mask-close");
		this.server.runCommand("kill @e[type=item_display]");

		// Without the mask on, clicks mean nothing.
		this.click(-30.0F);
		this.click(30.0F);
		check(this.waves() == 0, "no wave without the mask");

		// Right-clicking with the mask in hand puts it on.
		this.server.runCommand("item replace entity @a weapon.mainhand with realsurvival:blood_mask");
		this.context.waitTicks(5);
		this.context.takeScreenshot("mask-in-hand");
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(5);
		check(this.server.computeOnServer(s -> player(s).getItemBySlot(EquipmentSlot.HEAD).is(BloodMask.ITEM) && player(s).getArmorValue() == 3), "right-click should put the mask on, worth 3 armour");
		this.context.getInput().lookAt(0.0F, 0.0F);
		this.context.runOnClient(mc -> {
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			mc.options.fov().set(30);
		});
		this.context.waitTicks(10);
		this.context.takeScreenshot("mask-worn");
		this.context.runOnClient(mc -> {
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.options.fov().set(70);
		});
	}

	private void marking() {
		// A crafting table uses the click itself, so that click must not set a point.
		this.server.runCommand("execute at @p run setblock ~ ~1 ~2 crafting_table");
		this.context.waitTicks(3);
		this.click(0.0F);
		check(this.context.computeOnClient(mc -> mc.player.containerMenu != mc.player.inventoryMenu), "a crafting table still opens");
		this.context.runOnClient(mc -> mc.player.closeContainer());
		this.server.runCommand("execute at @p run setblock ~ ~1 ~2 air");
		this.context.waitTicks(3);

		this.click(-35.0F);
		check(this.waves() == 0, "the first click only sets a point");
		this.click(-33.0F);
		check(this.waves() == 0, "a second point right next to it is refused");
		this.context.getInput().lookAt(25.0F, -8.0F);
		this.context.waitTicks(3);
		this.context.takeScreenshot("mask-marking");
		this.context.getInput().lookAt(35.0F, 0.0F);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(2);
		check(this.waves() == 1, "the second point sends the wave out");
		double width = this.server.computeOnServer(s -> waves(s).stream().findFirst().map(w -> w.half().length() * 2.0).orElse(0.0));
		check(Math.abs(width - 1.49) < 0.1, "the wave spans the two points: " + width);
		this.context.getInput().lookAt(0.0F, 0.0F);
		this.context.waitTicks(2);
		this.context.takeScreenshot("mask-wave");
		this.click(-35.0F);
		this.click(35.0F);
		check(this.waves() <= 1, "no second wave during the cooldown");
		this.context.waitTicks(60);
		check(this.waves() == 0, "the wave fades after its range");

		// Press, drag, let go; with a sword in hand, and slanted.
		this.server.runCommand("item replace entity @a weapon.mainhand with iron_sword");
		this.context.getInput().lookAt(-30.0F, 25.0F);
		this.context.waitTick();
		this.context.getInput().holdKey(options -> options.keyUse);
		this.context.waitTicks(10);
		check(this.waves() == 0, "holding the button does not fire by itself");
		this.context.getInput().lookAt(30.0F, -25.0F);
		this.context.waitTicks(3);
		this.context.getInput().releaseKey(options -> options.keyUse);
		this.context.waitTicks(3);
		check(this.waves() == 1, "letting go after a drag sends the wave out, also with a sword in hand");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		this.context.getInput().lookAt(0.0F, 10.0F);
		this.context.waitTick();
		this.context.takeScreenshot("mask-wave-slanted");
		this.context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		this.server.runCommand("item replace entity @a weapon.mainhand with air");
		this.context.waitTicks(55);
	}

	private void fighting() {
		this.server.runCommand("execute at @p run summon husk ~0.6 ~ ~5 {NoAI:1b,Tags:[\"a\"]}");
		this.server.runCommand("execute at @p run summon husk ~-0.5 ~ ~8 {Tags:[\"b\"]}");
		this.server.runCommand("execute at @p run summon husk ~4 ~ ~5 {NoAI:1b,Tags:[\"c\"]}");
		this.context.waitTicks(3);
		this.server.runOnServer(s -> husk(s, "b").setTarget(player(s)));
		check(this.of("b", h -> h.getTarget() != null), "the walking monster should start out hunting the player");
		this.click(-35.0F);
		this.context.getInput().lookAt(35.0F, 0.0F);
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTick();
		this.context.getInput().lookAt(0.0F, 0.0F);
		this.context.waitTick();
		this.context.takeScreenshot("mask-wave-near");
		this.context.waitTicks(2);
		this.context.takeScreenshot("mask-wave-hit");
		this.context.waitTicks(9);
		for (String tag : new String[] {"a", "b"}) {
			check(this.of(tag, h -> h.hasEffect(BloodMask.BLEEDING) && h.hasEffect(MobEffects.BLINDNESS) && h.getHealth() < 16.0F), "the wave should cut, bleed and blind monster " + tag + ": " + this.of(tag, Husk::getHealth));
		}
		check(this.of("c", h -> h.getHealth() == 20.0F && !h.hasEffect(BloodMask.BLEEDING)), "a monster outside the wave stays unharmed");
		float before = this.of("a", Husk::getHealth);
		this.context.waitTicks(60);
		float lost = before - this.of("a", Husk::getHealth);
		check(lost >= 2.9F && lost <= 3.1F, "bleeding should cost half a heart a second: " + lost + " in 3 seconds");
		check(this.of("b", h -> h.getTarget() == null), "a blinded monster should lose the player");
		this.context.takeScreenshot("mask-bleeding");
		this.context.waitTicks(80);
		check(this.of("a", h -> !h.hasEffect(BloodMask.BLEEDING) && h.isAlive()), "bleeding should stop by itself");
		this.server.runOnServer(s -> husk(s, "b").setTarget(player(s)));
		check(this.of("b", h -> h.getTarget() != null), "a monster that sees again may hunt again");
		this.server.runCommand("kill @e[type=husk]");
		this.context.waitTicks(25);
	}

	private void walls() {
		this.server.runCommand("execute at @p run fill ~-3 ~ ~4 ~3 ~3 ~4 stone");
		this.server.runCommand("execute at @p run summon husk ~ ~ ~6 {NoAI:1b,Tags:[\"w\"]}");
		this.context.waitTicks(3);
		this.click(-35.0F);
		this.click(35.0F);
		this.context.waitTicks(15);
		check(this.of("w", h -> h.getHealth() == 20.0F) && this.waves() == 0, "a wall should stop the wave");
	}

	private void click(float yaw) {
		this.context.getInput().lookAt(yaw, 0.0F);
		this.context.waitTick();
		this.context.getInput().pressKey(options -> options.keyUse);
		this.context.waitTicks(3);
	}

	private int waves() {
		return this.server.computeOnServer(s -> waves(s).size());
	}

	private static List<BloodWave> waves(MinecraftServer server) {
		return player(server).level().getEntitiesOfClass(BloodWave.class, player(server).getBoundingBox().inflate(40));
	}

	private <T> T of(String tag, Function<Husk, T> what) {
		return this.server.computeOnServer(s -> what.apply(husk(s, tag)));
	}

	private static Husk husk(MinecraftServer server, String tag) {
		return player(server).level().getEntitiesOfClass(Husk.class, player(server).getBoundingBox().inflate(40), h -> h.entityTags().contains(tag)).getFirst();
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
