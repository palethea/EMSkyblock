package net.emskyblock.client.skyblock;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Events features subscribe to instead of hooking the game themselves. All of them run on the client thread.
 */
public final class SkyblockEvents {
	private SkyblockEvents() {
	}

	/** The player arrived in SkyBlock, from another Hypixel game, the lobby or a new connection. */
	public static final Event<Runnable> JOIN = EventFactory.createArrayBacked(Runnable.class, listeners -> () -> {
		for (Runnable listener : listeners) {
			listener.run();
		}
	});

	/** The player left SkyBlock: another Hypixel game, a lobby, or disconnected. */
	public static final Event<Runnable> LEAVE = EventFactory.createArrayBacked(Runnable.class, listeners -> () -> {
		for (Runnable listener : listeners) {
			listener.run();
		}
	});

	/** A new SkyBlock server; the island may be the same as before, such as another Hub. */
	public static final Event<IslandChange> ISLAND_CHANGE = EventFactory.createArrayBacked(IslandChange.class, listeners -> (previous, island) -> {
		for (IslandChange listener : listeners) {
			listener.onIslandChange(previous, island);
		}
	});

	/** The sidebar's area changed, such as walking from the Village to the Bazaar Alley. */
	public static final Event<AreaChange> AREA_CHANGE = EventFactory.createArrayBacked(AreaChange.class, listeners -> (previous, area) -> {
		for (AreaChange listener : listeners) {
			listener.onAreaChange(previous, area);
		}
	});

	/**
	 * A chat message from the server (not an action bar message). Any listener returning false hides it; the rest
	 * still see it.
	 */
	public static final Event<ChatMessage> CHAT = EventFactory.createArrayBacked(ChatMessage.class, listeners -> (message, text) -> {
		boolean show = true;
		for (ChatMessage listener : listeners) {
			show &= listener.onChat(message, text);
		}
		return show;
	});

	/** A container screen opened, such as a chest, the bazaar or a SkyBlock menu, with its title as plain text. */
	public static final Event<ContainerOpen> CONTAINER_OPEN = EventFactory.createArrayBacked(ContainerOpen.class, listeners -> (screen, title) -> {
		for (ContainerOpen listener : listeners) {
			listener.onContainerOpen(screen, title);
		}
	});

	@FunctionalInterface
	public interface IslandChange {
		void onIslandChange(@Nullable SkyblockIsland previous, SkyblockIsland island);
	}

	@FunctionalInterface
	public interface AreaChange {
		void onAreaChange(@Nullable String previous, @Nullable String area);
	}

	@FunctionalInterface
	public interface ChatMessage {
		/** {@code text} is the message without formatting. Return false to hide it. */
		boolean onChat(Component message, String text);
	}

	@FunctionalInterface
	public interface ContainerOpen {
		void onContainerOpen(AbstractContainerScreen<?> screen, String title);
	}
}
