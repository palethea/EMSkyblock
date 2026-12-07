package net.emskyblock.client.versioned.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Background test launches never lock or move the real cursor: every grab and release, which warp the OS cursor
 * even with the window hidden, ends here. Only applied in those launches (see {@code DevMixinPlugin}).
 */
@Mixin(InputConstants.class)
public abstract class BackgroundCursorMixin {
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private static void emskyblock$leaveCursorLocked(Window window, double x, double y, CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "releaseMouse", at = @At("HEAD"), cancellable = true)
	private static void emskyblock$leaveCursorWhereItIs(Window window, double x, double y, CallbackInfo ci) {
		ci.cancel();
	}
}
