package com.realsurvival.client.mixin;

import com.realsurvival.client.BloodMaskClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public class MinecraftMixin {
	/** The end of the method is only reached when neither a block, an entity nor a held item made use of the click. */
	@Inject(method = "startUseItem", at = @At("TAIL"))
	private void realsurvival$unusedClick(CallbackInfo info) {
		BloodMaskClient.onUnusedClick((Minecraft) (Object) this);
	}
}
