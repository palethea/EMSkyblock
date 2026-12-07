package net.emskyblock.client.versioned;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.jspecify.annotations.Nullable;

/**
 * Minecraft 26.2 vanilla screens whose constructors differ between versions. Every supported version
 * provides this class with the same method signatures.
 */
public final class VersionedScreens {
	private VersionedScreens() {
	}

	/** Minecraft's Options screen; 26.2 also needs to know whether it's opened from a world. */
	public static Screen options(@Nullable Screen parent, Minecraft client) {
		return new OptionsScreen(parent, client.options, client.level != null);
	}

	/** The in-game HUD: on 26.x a part of the screen manager, {@code Minecraft.gui}. */
	public static Hud hud(Minecraft client) {
		return client.gui.hud;
	}

	/** The screen open, or null in game. */
	public static @Nullable Screen screen(Minecraft client) {
		return client.gui.screen();
	}

	public static ToastManager toastManager(Minecraft client) {
		return client.gui.toastManager();
	}

	public static void setOverlay(Minecraft client, @Nullable Overlay overlay) {
		client.gui.setOverlay(overlay);
	}

	/** Whether the HUD is hidden with F1. */
	public static boolean hudHidden(Minecraft client) {
		return client.gui.hud.isHidden();
	}
}
