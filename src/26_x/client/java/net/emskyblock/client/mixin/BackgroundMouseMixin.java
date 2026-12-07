package net.emskyblock.client.mixin;

import net.emskyblock.client.debug.BackgroundLaunch;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Background test launches never grab the mouse, which would lock the developer's cursor to the middle of the
 * screen when the test world loads or a screen closes. Normal games are untouched.
 */
@Mixin(MouseHandler.class)
public abstract class BackgroundMouseMixin {
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private void emskyblock$keepMouseFree(CallbackInfo ci) {
		if (BackgroundLaunch.active()) {
			ci.cancel();
		}
	}
}
