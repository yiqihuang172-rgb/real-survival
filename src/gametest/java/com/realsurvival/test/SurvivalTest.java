package com.realsurvival.test;

import com.realsurvival.SurvivalData;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.server.level.ServerPlayer;

/** The consistent test world is a flat plains world at noon. */
public class SurvivalTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		String only = System.getenv("REALSURVIVAL_TEST");
		if (only != null && !only.equals(this.getClass().getSimpleName())) {
			return;
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.server = world.getServer();
			this.server.runCommand("gamemode survival @a");
			this.server.runCommand("difficulty hard");
			this.server.runCommand("gamerule spawn_mobs false");
			context.waitTicks(60);

			SurvivalData start = this.data();
			check(start.water() < 20.0F && start.water() > 19.0F, "water should drop slowly: " + start);
			check(start.temperature() == 37.0F, "plains at noon should be comfortable: " + start);
			SurvivalData synced = context.computeOnClient(mc -> SurvivalData.get(mc.player));
			check(Math.abs(synced.water() - this.data().water()) < 0.1F, "client should know the water level: " + synced);
			context.takeScreenshot("hud-normal");

			// Drinking a water bottle.
			this.set(4.0F, 37.0F);
			this.server.runCommand("give @a minecraft:potion[potion_contents={potion:\"minecraft:water\"}]");
			context.waitTicks(25);
			context.takeScreenshot("hud-thirsty");
			context.getInput().holdKeyFor(options -> options.keyUse, 45);
			context.waitTicks(5);
			check(this.data().water() > 9.0F, "a water bottle should restore 6: " + this.data());

			// Drinking from the world with an empty hand while sneaking.
			this.server.runCommand("clear @a");
			this.server.runCommand("execute at @p run fill ~-2 ~-1 ~-2 ~2 ~-1 ~2 minecraft:water");
			this.server.runCommand("execute at @p run setblock ~ ~-1 ~ minecraft:stone");
			this.set(4.0F, 37.0F);
			context.getInput().lookAt(0.0F, 45.0F);
			context.getInput().holdKey(options -> options.keyShift);
			context.waitTicks(5);
			context.getInput().holdKeyFor(options -> options.keyUse, 25);
			context.getInput().releaseKey(options -> options.keyShift);
			context.waitTicks(5);
			check(this.data().water() > 7.0F, "drinking from a pond should restore water: " + this.data());

			// Dehydration damage.
			this.set(0.0F, 37.0F);
			float before = this.health();
			context.waitTicks(70);
			check(this.health() < before, "dehydration should hurt");

			// Cold biome at night cools the body; a campfire warms it again.
			this.set(20.0F, 37.0F);
			this.server.runCommand("execute at @p run fillbiome ~-12 ~-4 ~-12 ~12 ~12 ~12 minecraft:snowy_plains");
			this.server.runCommand("time set midnight");
			context.waitTicks(100);
			check(this.data().temperature() < 36.8F, "a snowy night should cool the body: " + this.data());
			this.set(20.0F, 30.0F);
			before = this.health();
			context.waitTicks(70);
			check(this.health() < before, "hypothermia should hurt");
			context.takeScreenshot("hud-cold");
			float cold = this.data().temperature();
			this.server.runCommand("execute at @p run setblock ~1 ~ ~ minecraft:campfire");
			context.waitTicks(60);
			check(this.data().temperature() > cold, "a campfire should warm the body: " + cold + " -> " + this.data());
			this.server.runCommand("execute at @p run setblock ~1 ~ ~ minecraft:air");

			// Hot biome at noon.
			this.set(20.0F, 37.0F);
			this.server.runCommand("execute at @p run fillbiome ~-12 ~-4 ~-12 ~12 ~12 ~12 minecraft:desert");
			this.server.runCommand("time set noon");
			context.waitTicks(100);
			check(this.data().temperature() > 37.1F, "a desert at noon should heat the body: " + this.data());
			this.set(20.0F, 43.0F);
			before = this.health();
			context.waitTicks(70);
			check(this.health() < before, "heatstroke should hurt");
			context.takeScreenshot("hud-hot");

			// Nothing happens in creative.
			this.server.runCommand("gamemode creative @a");
			SurvivalData creative = this.data();
			context.waitTicks(60);
			check(this.data().equals(creative), "creative should not change anything");
		}

		if (!this.failures.isEmpty()) {
			throw new AssertionError(String.join("\n", this.failures));
		}
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private SurvivalData data() {
		return this.server.computeOnServer(s -> SurvivalData.get(player(s)));
	}

	private float health() {
		return this.server.computeOnServer(s -> player(s).getHealth());
	}

	/** Also refills health and hunger, so only the effect under test can change health. */
	private void set(float water, float temperature) {
		this.server.runOnServer(s -> {
			ServerPlayer player = player(s);
			SurvivalData.set(player, new SurvivalData(water, temperature));
			player.getFoodData().setFoodLevel(17);
			player.setHealth(20.0F);
		});
	}

	/** Collects failures so that one run reports every problem. */
	private void check(boolean ok, String message) {
		System.out.println((ok ? "[CHECK ok] " : "[CHECK FAILED] ") + message);
		if (!ok) {
			this.failures.add(message);
		}
	}
}
