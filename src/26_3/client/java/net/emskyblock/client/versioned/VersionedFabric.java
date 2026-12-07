package net.emskyblock.client.versioned;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/**
 * Fabric API calls whose names differ between versions. Every supported version provides this class with the same
 * method signatures.
 */
public final class VersionedFabric {
	private VersionedFabric() {
	}

	public static KeyMapping registerKeyMapping(KeyMapping keyMapping) {
		return KeyMappingHelper.registerKeyMapping(keyMapping);
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) {
		return ClientCommands.literal(name);
	}

	public static <T> RequiredArgumentBuilder<FabricClientCommandSource, T> argument(String name, ArgumentType<T> type) {
		return ClientCommands.argument(name, type);
	}

	/** Draws over {@code screen} after it has drawn itself, until the screen is initialized again. */
	public static void afterScreenDrawn(Screen screen, BiConsumer<Screen, GuiGraphicsExtractor> drawer) {
		ScreenEvents.afterExtract(screen).register((shown, context, mouseX, mouseY, delta) -> drawer.accept(shown, context));
	}

	/** The screen's widgets, which a widget can be added to after the screen is initialized. */
	public static List<AbstractWidget> screenWidgets(Screen screen) {
		return Screens.getWidgets(screen);
	}
}
