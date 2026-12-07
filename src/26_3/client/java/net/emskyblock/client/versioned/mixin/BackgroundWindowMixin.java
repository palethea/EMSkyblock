package net.emskyblock.client.versioned.mixin;

import com.mojang.blaze3d.platform.Window;
import net.emskyblock.client.debug.BackgroundLaunch;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Automated test launches open their window in the background, without taking focus from what the user is
 * doing. The SDL window is created hidden and not focusable: SDL's activate-when-shown hint alone still lets
 * Windows bring a newly shown window to the front. The game draws to its own render target, so the smoke
 * checks and snapshots work the same without a visible window.
 */
@Mixin(Window.class)
public abstract class BackgroundWindowMixin {
	@ModifyArg(
		method = "createWindow",
		at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"),
		index = 3
	)
	private long emskyblock$openWithoutFocus(long flags) {
		if (BackgroundLaunch.active()) {
			return flags | SDLVideo.SDL_WINDOW_HIDDEN | SDLVideo.SDL_WINDOW_NOT_FOCUSABLE;
		}
		return flags;
	}
}
