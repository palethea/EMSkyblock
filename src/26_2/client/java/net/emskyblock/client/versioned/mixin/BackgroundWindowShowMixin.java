package net.emskyblock.client.versioned.mixin;

import net.emskyblock.client.debug.BackgroundLaunch;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keeps the hidden window of an automated test launch hidden: 26.2 shows the window once the game is set up. */
@Mixin(Minecraft.class)
public abstract class BackgroundWindowShowMixin {
	@Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwShowWindow(J)V", remap = false))
	private void emskyblock$stayHidden(long window) {
		if (!BackgroundLaunch.active()) {
			GLFW.glfwShowWindow(window);
		}
	}
}
