package com.realsurvival.client;

import com.realsurvival.Thirst;
import com.realsurvival.mask.BloodMask;
import com.realsurvival.mask.BloodWavePayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** Marks the two points of the crimson wave: click, aim, click; or press, drag and let go. */
public final class BloodMaskClient {
	private static final int MARK_TICKS = 100;

	/** Direction of the first point, seen from the eyes, so that the point walks along with the player. */
	private static @Nullable Vec3 first;
	private static int age;
	/** Holding the button repeats the click; only the first one of each press counts. */
	private static boolean pressed;

	private BloodMaskClient() {
	}

	static void init() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, BloodMask.WAVE, BloodWaveRenderer::new);
		ClientTickEvents.END_CLIENT_TICK.register(BloodMaskClient::tick);
	}

	public static void onUnusedClick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (pressed || player == null || !BloodMask.isReady(player) || player.isShiftKeyDown() && Thirst.canDrinkFromWorld(player)) {
			return;
		}
		pressed = true;
		if (first == null) {
			first = player.getLookAngle();
			age = 0;
			player.playSound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.8F, 0.7F);
			player.sendOverlayMessage(Component.translatable("message.realsurvival.first_point").withStyle(ChatFormatting.RED));
		} else if (!launch(player)) {
			player.sendOverlayMessage(Component.translatable("message.realsurvival.points_too_close").withStyle(ChatFormatting.RED));
		}
	}

	private static boolean launch(LocalPlayer player) {
		Vec3 second = player.getLookAngle();
		if (first == null || first.distanceTo(second) * BloodMask.REACH < BloodMask.MIN_WIDTH) {
			return false;
		}
		ClientPlayNetworking.send(new BloodWavePayload(first, second));
		first = null;
		return true;
	}

	private static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (player == null) {
			first = null;
			pressed = false;
			return;
		}
		if (minecraft.isPaused()) {
			return;
		}
		if (pressed && !minecraft.options.keyUse.isDown()) {
			pressed = false;
			// Let go somewhere else than pressed: that was a drag, and it ends here.
			launch(player);
		}
		if (first == null) {
			return;
		}
		if (++age > MARK_TICKS || !BloodMask.isReady(player) || first.dot(player.getLookAngle()) < 0.0) {
			first = null;
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 from = eye.add(first.scale(BloodMask.REACH));
		Vec3 to = eye.add(player.getLookAngle().scale(BloodMask.REACH));
		boolean wide = from.distanceTo(to) >= BloodMask.MIN_WIDTH;
		float beat = 1.0F + 0.25F * (float) Math.sin(age * 0.6);
		Gizmos.point(from, 0xFFE0182C, 14.0F * beat);
		Gizmos.point(to, wide ? 0xFFE0182C : 0x80701018, 9.0F * beat);
		Gizmos.line(from, to, wide ? 0xD0B00A1E : 0x60701018, 5.0F * beat);
		Vec3 dust = from.lerp(to, player.getRandom().nextDouble());
		player.level().addParticle(new DustParticleOptions(0xB00A1E, 0.35F), dust.x, dust.y, dust.z, 0.0, 0.0, 0.0);
	}
}
