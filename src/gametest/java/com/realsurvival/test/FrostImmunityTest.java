package com.realsurvival.test;

import com.realsurvival.disc.Frost;
import com.realsurvival.disc.FrostDiscItem;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Husk;

/** Throws both discs at one target without a pause: after each freeze it must stay unfrozen for five seconds. */
public class FrostImmunityTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();

	private record Look(long time, boolean frozen, float health) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		String only = System.getenv("REALSURVIVAL_TEST");
		if (only != null && !only.equals(this.getClass().getSimpleName())) {
			return;
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("difficulty normal");
			server.runCommand("give @a realsurvival:frost_disc");
			server.runCommand("execute at @p run summon husk ~ ~ ~3 {NoAI:1b,attributes:[{id:\"minecraft:max_health\",base:1000}],Health:1000}");
			context.getInput().lookAt(0.0F, 0.0F);
			context.waitTicks(20);

			List<Long> starts = new ArrayList<>();
			List<Long> ends = new ArrayList<>();
			boolean wasFrozen = false;
			float healthAtEnd = 0.0F;
			float lostWhileImmune = 0.0F;
			context.getInput().holdKey(options -> options.keyUse);
			for (int i = 0; i < 700 && starts.size() < 3; i++) {
				// The first ice thaws by itself, the second is shattered.
				boolean shatter = starts.size() == 2;
				Look look = server.computeOnServer(s -> {
					Husk husk = husk(s);
					if (shatter && Frost.isFrozen(husk) && FrostDiscItem.isReady(player(s).getMainHandItem())) {
						husk.damageCooldownTime = 0;
						player(s).attack(husk);
					}
					return new Look(husk.level().getGameTime(), Frost.isFrozen(husk), husk.getHealth());
				});
				if (look.frozen && !wasFrozen) {
					starts.add(look.time);
					if (starts.size() == 2) {
						lostWhileImmune = healthAtEnd - look.health;
					}
				} else if (!look.frozen && wasFrozen) {
					ends.add(look.time);
					healthAtEnd = look.health;
				}
				wasFrozen = look.frozen;
				context.waitTick();
			}
			context.getInput().releaseKey(options -> options.keyUse);

			System.out.println("frozen at " + starts + ", free at " + ends);
			check(starts.size() == 3 && ends.size() == 2, "the target should freeze again later: " + starts.size());
			if (starts.size() == 3 && ends.size() == 2) {
				long thawed = starts.get(1) - ends.get(0);
				long shattered = starts.get(2) - ends.get(1);
				check(thawed >= 99 && thawed < 200, "no new ice for 5 seconds after it thaws: " + thawed);
				check(ends.get(1) - starts.get(1) < 29, "the second ice should be shattered early: " + (ends.get(1) - starts.get(1)));
				check(shattered >= 99 && shattered < 200, "no new ice for 5 seconds after it shatters: " + shattered);
				check(lostWhileImmune > 10.0F, "discs should still hurt in the meantime: " + lostWhileImmune);
			}
		}
		if (!this.failures.isEmpty()) {
			throw new AssertionError(String.join("\n", this.failures));
		}
	}

	private static Husk husk(MinecraftServer server) {
		return player(server).level().getEntitiesOfClass(Husk.class, player(server).getBoundingBox().inflate(24)).getFirst();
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
