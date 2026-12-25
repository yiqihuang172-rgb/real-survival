package com.realsurvival;

import com.realsurvival.disc.FrostDiscs;
import com.realsurvival.mask.BloodMask;
import com.realsurvival.warden.WardenPickaxe;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public class RealSurvival implements ModInitializer {
	public static final String MOD_ID = "realsurvival";

	@Override
	public void onInitialize() {
		SurvivalData.init();
		FrostDiscs.init();
		WardenPickaxe.init();
		BloodMask.init();

		PayloadTypeRegistry.serverboundPlay().register(DrinkWaterPayload.TYPE, DrinkWaterPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(DrinkWaterPayload.TYPE, (payload, context) -> Thirst.drinkFromWorld(context.player()));

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				SurvivalTicker.tick(player);
			}
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
