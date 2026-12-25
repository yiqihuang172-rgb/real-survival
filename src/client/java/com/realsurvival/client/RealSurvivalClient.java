package com.realsurvival.client;

import com.realsurvival.BodyTemperature;
import com.realsurvival.DrinkWaterPayload;
import com.realsurvival.RealSurvival;
import com.realsurvival.SurvivalData;
import com.realsurvival.Thirst;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;

public class RealSurvivalClient implements ClientModInitializer {
	private static final Identifier THIRST_BAR = RealSurvival.id("thirst_bar");
	private static final Identifier THERMOMETER = RealSurvival.id("thermometer");
	private static final Identifier WATER_EMPTY = RealSurvival.id("hud/water_empty");
	private static final Identifier WATER_HALF = RealSurvival.id("hud/water_half");
	private static final Identifier WATER_FULL = RealSurvival.id("hud/water_full");
	private static final int DRINK_INTERVAL = 10;

	private int drinkCooldown;

	@Override
	public void onInitializeClient() {
		SpinningItemModel.init();
		FrostDiscsClient.init();
		WardenPickaxeClient.init();
		BloodMaskClient.init();
		HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, THIRST_BAR, RealSurvivalClient::drawThirst);
		HudStatusBarHeightRegistry.addRight(THIRST_BAR, player -> isShown(player) ? 10 : 0);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, THERMOMETER, RealSurvivalClient::drawTemperature);
		ClientTickEvents.END_CLIENT_TICK.register(this::tickDrinking);
	}

	private void tickDrinking(Minecraft minecraft) {
		if (this.drinkCooldown > 0) {
			this.drinkCooldown--;
			return;
		}
		if (minecraft.player == null || !minecraft.options.keyUse.isDown() || !ClientPlayNetworking.canSend(DrinkWaterPayload.TYPE)) {
			return;
		}
		if (SurvivalData.get(minecraft.player).water() < SurvivalData.MAX_WATER && Thirst.canDrinkFromWorld(minecraft.player)) {
			ClientPlayNetworking.send(DrinkWaterPayload.INSTANCE);
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			this.drinkCooldown = DRINK_INTERVAL;
		}
	}

	private static boolean isShown(Player player) {
		return !player.isCreative() && !player.isSpectator();
	}

	private static void drawThirst(GuiGraphicsExtractor graphics) {
		Player player = Minecraft.getInstance().player;
		if (player == null || !isShown(player)) {
			return;
		}
		int water = (int) Math.ceil(SurvivalData.get(player).water());
		int right = graphics.guiWidth() / 2 + 91;
		int y = graphics.guiHeight() - HudStatusBarHeightRegistry.getHeight(THIRST_BAR);
		for (int i = 0; i < 10; i++) {
			int x = right - i * 8 - 9;
			Identifier sprite = i * 2 + 1 < water ? WATER_FULL : i * 2 + 1 == water ? WATER_HALF : WATER_EMPTY;
			graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, 9, 9);
		}
	}

	private static void drawTemperature(GuiGraphicsExtractor graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		Player player = minecraft.player;
		if (player == null || !isShown(player)) {
			return;
		}
		float temperature = SurvivalData.get(player).temperature();
		int color = 0xFFFFFFFF;
		if (temperature <= BodyTemperature.FREEZING) {
			color = 0xFF5599FF;
		} else if (temperature <= BodyTemperature.COLD) {
			color = 0xFF99DDFF;
		} else if (temperature >= BodyTemperature.OVERHEATING) {
			color = 0xFFFF4433;
		} else if (temperature >= BodyTemperature.HOT) {
			color = 0xFFFFAA33;
		}
		String text = String.format(Locale.ROOT, "%.1f°C", temperature);
		graphics.text(minecraft.font, text, graphics.guiWidth() / 2 + 97, graphics.guiHeight() - 34, color);
	}
}
