package net.emskyblock.client.versioned.mixin;

import com.mojang.blaze3d.platform.Window;
import net.emskyblock.client.debug.BackgroundLaunch;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Automated test launches open their window in the background, without taking focus from what the user is
 * doing. On GLFW the window stays hidden (26.3+ creates its SDL window hidden instead).
 */
@Mixin(Window.class)
public abstract class BackgroundWindowMixin {
	@Inject(
		method = "createGlfwWindow",
		at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false)
	)
	private static void emskyblock$openWithoutFocus(CallbackInfoReturnable<Long> cir) {
		if (BackgroundLaunch.active()) {
			// Hidden: a shown window can still be brought to the front on Windows. The game draws to its
			// own render target, so the smoke checks and snapshots work the same without a visible window.
			GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
			GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
			GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		}
	}
}
