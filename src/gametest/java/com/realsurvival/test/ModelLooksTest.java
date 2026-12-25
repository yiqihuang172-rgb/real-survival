package com.realsurvival.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.CameraType;

/** Takes pictures of the 3D weapon models, for a person to look at. */
public class ModelLooksTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String only = System.getenv("REALSURVIVAL_TEST");
		if (only != null && !only.equals(this.getClass().getSimpleName())) {
			return;
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamemode creative @a");
			server.runCommand("difficulty peaceful");
			server.runCommand("time set noon");
			context.getInput().lookAt(0.0F, 0.0F);
			// Front, slanted and nearly edge-on views of each model.
			String[] turns = {"0f,0f,0f,1f", "0f,0.42f,0f,0.91f", "0f,0.62f,0f,0.78f"};
			for (int i = 0; i < turns.length; i++) {
				String common = ",transformation:{translation:[0f,0f,0f],scale:[2.1f,2.1f,2.1f],left_rotation:[" + turns[i] + "],right_rotation:[0f,0f,0f,1f]}}";
				server.runCommand("execute at @p run summon item_display ~" + (2.4 - i * 2.4) + " ~2.7 ~4 {Rotation:[180f,0f],item:{id:\"realsurvival:warden_pickaxe\"}" + common);
				server.runCommand("execute at @p run summon item_display ~" + (2.4 - i * 2.4) + " ~0.8 ~4 {Rotation:[180f,0f],item:{id:\"realsurvival:frost_disc\"}" + common);
			}
			context.waitTicks(40);
			context.takeScreenshot("model-close");
			server.runCommand("kill @e[type=item_display]");
			this.hold(context, server, "pick", "realsurvival:warden_pickaxe");
			server.runCommand("clear @a");
			server.runCommand("give @a realsurvival:frost_disc");
			this.hold(context, server, "disc", null);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().lookAt(0.0F, 25.0F);
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(3);
			context.takeScreenshot("model-disc-flying");
			context.waitTick();
			context.takeScreenshot("model-disc-flying-2");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		}
	}

	private void hold(ClientGameTestContext context, TestServerContext server, String name, String item) {
		if (item != null) {
			server.runCommand("item replace entity @a weapon.mainhand with " + item);
		}
		context.waitTicks(20);
		context.takeScreenshot("model-" + name + "-first");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(5);
		context.takeScreenshot("model-" + name + "-third");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
	}
}
