package net.emskyblock.client.skyblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.emskyblock.client.EMSkyblockClient;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.hypixel.data.type.GameType;
import net.hypixel.modapi.HypixelModAPI;
import net.hypixel.modapi.packet.impl.clientbound.event.ClientboundLocationPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;

/**
 * Where the player is: on Hypixel or not, in SkyBlock or not, which island, and what the sidebar and tab list say.
 *
 * <p>Hypixel's Mod API tells the client its server, game and mode on every server switch, which is what decides
 * SkyBlock and the island. The sidebar adds what the Mod API doesn't send (the area, purse and bits) and is read
 * every second. Features read the values here, or subscribe to {@link SkyblockEvents}.
 */
public final class SkyblockLocation {
	/** Ticks between sidebar and tab list reads. */
	private static final int READ_INTERVAL = 20;
	/** {@code -Demskyblock.fakeIsland=<mode>}: dev launches pretend to be on that island, to try features offline. */
	private static final @Nullable String FAKE_ISLAND = System.getProperty("emskyblock.fakeIsland");

	private static boolean onHypixel;
	private static boolean onSkyblock;
	private static SkyblockIsland island = SkyblockIsland.UNKNOWN;
	private static @Nullable String serverName;
	private static @Nullable String mode;
	private static @Nullable String map;
	private static @Nullable String area;
	private static OptionalDouble purse = OptionalDouble.empty();
	private static OptionalInt bits = OptionalInt.empty();
	private static List<String> sidebar = List.of();
	private static List<String> tabList = List.of();
	private static int ticks;
	private static @Nullable Screen lastContainer;
	/** The SkyBlock profile's ID, from the "Profile ID: ..." message Hypixel sends on joining; null until then. */
	private static @Nullable String profileId;
	/** The profile's name, such as {@code Apple}, from the tab list or the "You are playing on profile" message. */
	private static @Nullable String profileName;
	private static final Pattern PROFILE_ID = Pattern.compile("^Profile ID: ([0-9a-fA-F-]{32,36})");
	private static final Pattern PROFILE_PLAYING = Pattern.compile("^You are playing on profile: (\\w+)");
	private static final Pattern PROFILE_TAB = Pattern.compile("^Profile: (\\w+)");

	private SkyblockLocation() {
	}

	public static void register() {
		HypixelModAPI api = HypixelModAPI.getInstance();
		api.subscribeToEventPacket(ClientboundLocationPacket.class);
		api.createHandler(ClientboundLocationPacket.class, packet -> Minecraft.getInstance().execute(() -> applyLocation(
			packet.getServerName(),
			packet.getServerType().map(type -> type.name()).orElse(null),
			packet.getMode().orElse(null),
			packet.getMap().orElse(null)
		)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(SkyblockLocation::reset));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || SkyblockEvents.CHAT.invoker().onChat(message, ChatFormatting.stripFormatting(message.getString())));
		SkyblockEvents.CHAT.register((message, text) -> {
			readProfile(text);
			return true;
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			// Init runs again on every resize; only the first one is an opening.
			if (screen instanceof AbstractContainerScreen<?> container && screen != lastContainer) {
				lastContainer = screen;
				SkyblockEvents.CONTAINER_OPEN.invoker().onContainerOpen(container, ChatFormatting.stripFormatting(screen.getTitle().getString()));
			}
		});
	}

	/** Call every client tick. */
	public static void tick(Minecraft client) {
		if (client.level == null) {
			return;
		}
		if (FAKE_ISLAND != null && !onSkyblock) {
			applyLocation("dev", GameType.SKYBLOCK.name(), FAKE_ISLAND, null);
		}
		if (++ticks % READ_INTERVAL == 0) {
			onHypixel = FAKE_ISLAND != null || isHypixelServer(client);
			readSidebar(client);
			readTabList(client);
		}
	}

	/**
	 * Takes in where the Mod API says the player is now. {@code serverType} is the game's name, such as
	 * {@code SKYBLOCK}; null in a lobby or limbo.
	 */
	public static void applyLocation(String server, @Nullable String serverType, @Nullable String newMode, @Nullable String newMap) {
		onHypixel = true;
		serverName = server;
		mode = newMode;
		map = newMap;
		boolean skyblock = GameType.SKYBLOCK.name().equals(serverType);
		if (skyblock) {
			SkyblockIsland previous = onSkyblock ? island : null;
			island = SkyblockIsland.fromMode(newMode);
			if (!onSkyblock) {
				onSkyblock = true;
				SkyblockEvents.JOIN.invoker().run();
			}
			SkyblockEvents.ISLAND_CHANGE.invoker().onIslandChange(previous, island);
			if (island == SkyblockIsland.UNKNOWN) {
				EMSkyblockClient.LOGGER.info("EMSkyblock doesn't know SkyBlock mode '{}' (server {}) yet.", newMode, server);
			}
		} else if (onSkyblock) {
			leaveSkyblock();
		}
	}

	private static void leaveSkyblock() {
		onSkyblock = false;
		island = SkyblockIsland.UNKNOWN;
		setArea(null);
		purse = OptionalDouble.empty();
		bits = OptionalInt.empty();
		SkyblockEvents.LEAVE.invoker().run();
	}

	private static void reset() {
		if (onSkyblock) {
			leaveSkyblock();
		}
		onHypixel = false;
		serverName = null;
		mode = null;
		map = null;
		sidebar = List.of();
		tabList = List.of();
		lastContainer = null;
		profileId = null;
		profileName = null;
	}

	private static boolean isHypixelServer(Minecraft client) {
		String address = client.getCurrentServer() == null ? "" : client.getCurrentServer().ip.toLowerCase(Locale.ROOT);
		String brand = client.getConnection() == null ? null : client.getConnection().serverBrand();
		return address.contains("hypixel.net") || address.contains("hypixel.io") || (brand != null && brand.contains("Hypixel"));
	}

	/** Reads the sidebar's lines, top to bottom, title first, without formatting. */
	private static void readSidebar(Minecraft client) {
		Scoreboard scoreboard = client.level.getScoreboard();
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) {
			sidebar = List.of();
		} else {
			List<String> lines = new ArrayList<>();
			for (ScoreHolder holder : scoreboard.getTrackedPlayers()) {
				if (!scoreboard.listPlayerScores(holder).containsKey(objective)) {
					continue;
				}
				PlayerTeam team = scoreboard.getPlayersTeam(holder.getScoreboardName());
				if (team != null) {
					String line = ChatFormatting.stripFormatting(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());
					if (line != null && !line.isBlank()) {
						lines.add(line);
					}
				}
			}
			Collections.reverse(lines);
			lines.addFirst(ChatFormatting.stripFormatting(objective.getDisplayName().getString()));
			sidebar = List.copyOf(lines);
		}
		if (onSkyblock) {
			setArea(SidebarParser.area(sidebar));
			purse = SidebarParser.purse(sidebar);
			bits = SidebarParser.bits(sidebar);
		}
	}

	private static void readTabList(Minecraft client) {
		if (client.getConnection() == null) {
			tabList = List.of();
			return;
		}
		List<String> lines = new ArrayList<>();
		for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
			Component name = info.getTabListDisplayName();
			if (name != null) {
				String line = ChatFormatting.stripFormatting(name.getString());
				if (line != null && !line.isBlank()) {
					lines.add(line.strip());
				}
			}
		}
		tabList = List.copyOf(lines);
		for (String line : tabList) {
			Matcher matcher = PROFILE_TAB.matcher(line);
			if (matcher.find()) {
				profileName = matcher.group(1);
			}
		}
	}

	/** Takes the profile's ID or name from the messages Hypixel sends on joining a profile. */
	static void readProfile(String text) {
		Matcher id = PROFILE_ID.matcher(text);
		if (id.find()) {
			profileId = id.group(1).replace("-", "").toLowerCase(Locale.ROOT);
		}
		Matcher playing = PROFILE_PLAYING.matcher(text);
		if (playing.find()) {
			profileName = playing.group(1);
		}
	}

	private static void setArea(@Nullable String newArea) {
		if (!Objects.equals(area, newArea)) {
			String previous = area;
			area = newArea;
			SkyblockEvents.AREA_CHANGE.invoker().onAreaChange(previous, newArea);
		}
	}

	/** The SkyBlock profile's ID, without dashes; null until Hypixel has said which profile this is. */
	public static @Nullable String profileId() {
		return profileId;
	}

	/** The SkyBlock profile's name, such as {@code Apple}; null until known. */
	public static @Nullable String profileName() {
		return profileName;
	}

	/**
	 * A key for data kept per profile: the profile ID when known, else its name, else null. Data saved under a
	 * name moves to the ID once that's known, see {@code StorageData}.
	 */
	public static @Nullable String profileKey() {
		if (profileId != null) {
			return profileId;
		}
		return profileName == null ? null : "name:" + profileName.toLowerCase(Locale.ROOT);
	}

	public static boolean onHypixel() {
		return onHypixel;
	}

	public static boolean onSkyblock() {
		return onSkyblock;
	}

	/** The island; {@link SkyblockIsland#UNKNOWN} outside SkyBlock. */
	public static SkyblockIsland island() {
		return island;
	}

	public static boolean isOn(SkyblockIsland candidate) {
		return onSkyblock && island == candidate;
	}

	/** The server's name, such as {@code mini123A}; null outside Hypixel. */
	public static @Nullable String serverName() {
		return serverName;
	}

	/** The Mod API's raw mode, such as {@code mining_3}, for islands {@link SkyblockIsland} doesn't list yet. */
	public static @Nullable String mode() {
		return mode;
	}

	/** The map, which the Mod API sends in some places, such as a dungeon floor. */
	public static @Nullable String map() {
		return map;
	}

	/** The area from the sidebar, such as {@code Village}; null when it doesn't show one. */
	public static @Nullable String area() {
		return area;
	}

	public static OptionalDouble purse() {
		return purse;
	}

	public static OptionalInt bits() {
		return bits;
	}

	/** The sidebar's lines without formatting, title first; empty when there is no sidebar. */
	public static List<String> sidebar() {
		return sidebar;
	}

	/** The tab list's lines without formatting, in the server's order. */
	public static List<String> tabList() {
		return tabList;
	}
}
