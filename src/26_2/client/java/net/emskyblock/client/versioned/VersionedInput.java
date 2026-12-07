package net.emskyblock.client.versioned;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Minecraft 26.2 keyboard and mouse access (GLFW). Every supported version provides this class
 * with the same method signatures; shared code calls it instead of the platform input API.
 */
public final class VersionedInput {
	public static final int KEY_LEFT_SUPER = InputConstants.KEY_LSUPER;
	public static final int KEY_RIGHT_SUPER = InputConstants.KEY_RSUPER;

	private VersionedInput() {
	}

	/** Input type for keyboard key mappings. */
	public static InputConstants.Type keyboardType() {
		return InputConstants.Type.KEYSYM;
	}

	/** Whether a keyboard key, by this version's key code, is currently held. */
	public static boolean isKeyCodeDown(long window, int keyCode) {
		return GLFW.glfwGetKey(window, keyCode) == GLFW.GLFW_PRESS;
	}

	/** Resolves a key saved as its input type name and key code, or null if it is not a valid key. */
	public static InputConstants.@Nullable Key storedKey(String keyType, int keyCode) {
		try {
			return InputConstants.Type.valueOf(keyType).getOrCreate(keyCode);
		} catch (IllegalArgumentException | NullPointerException exception) {
			return null;
		}
	}

	/** Whether a bound keyboard key or mouse button is currently held. */
	public static boolean isDown(Minecraft client, InputConstants.Key key) {
		if (key.getType() == InputConstants.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(client.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
		}
		return InputConstants.isKeyDown(client.getWindow(), key.getValue());
	}

	public static boolean isShiftDown(Minecraft client) {
		return InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)
			|| InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	/** Starts or stops text input for a custom text field. GLFW always delivers typed characters, so this is a no-op. */
	public static void setTextInputFocus(Object owner, boolean focused) {
	}

	/** Shows the normal cursor at the given window position. */
	public static void showCursorAt(Window window, double x, double y) {
		InputConstants.grabOrReleaseMouse(window, InputConstants.CURSOR_NORMAL, x, y);
	}

	/**
	 * The key as the keyboard layout names it, for shortcuts that follow the printed character, such as
	 * Ctrl+/. 26.3 reports it separately from the key; 26.2 only has the key.
	 */
	public static int shortcutKey(KeyEvent input) {
		return input.key();
	}

	/** A typed character with no modifier keys held. */
	public static CharacterEvent characterEvent(int codepoint) {
		return new CharacterEvent(codepoint);
	}
}
