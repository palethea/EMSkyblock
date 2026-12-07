package net.emskyblock.client.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.emskyblock.client.debug.DevChecks;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;
import static net.emskyblock.client.debug.DevChecks.command;

/**
 * Dev checks for the SkyBlock context. The check run pretends to be on the Hub ({@code -Demskyblock.fakeIsland=hub})
 * and builds a sidebar like SkyBlock's with commands.
 */
public final class SkyblockChecks {
	private static int joins;
	private static int leaves;
	private static final List<String> islandChanges = new ArrayList<>();
	private static final List<String> chats = new ArrayList<>();
	private static final List<String> containers = new ArrayList<>();

	private SkyblockChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		SkyblockEvents.JOIN.register(() -> joins++);
		SkyblockEvents.LEAVE.register(() -> leaves++);
		SkyblockEvents.ISLAND_CHANGE.register((previous, island) -> islandChanges.add((previous == null ? "-" : previous.name()) + ">" + island.name()));
		SkyblockEvents.CHAT.register((message, text) -> {
			chats.add(text);
			return !text.contains("emsb-hide");
		});
		SkyblockEvents.CONTAINER_OPEN.register((screen, title) -> containers.add(title));

		DevChecks.add(new DevChecks.Step("sidebar parsing", 0, client -> {
		}, client -> {
			List<String> lines = List.of("SKYBLOCK", "12/07/26 m12A", "Late Winter 3rd", "⏣ Village", " ", "Purse: 1,234,567.8", "Bits: 12,345", "www.hypixel.net");
			checkEquals("Village", SidebarParser.area(lines), "area after the ⏣ mark");
			checkEquals("Bazaar Alley", SidebarParser.area(List.of(" Bazaar Alley")), "area after the private-use area glyph");
			checkEquals(1234567.8, SidebarParser.purse(lines).orElse(-1), "purse with commas and decimals");
			checkEquals(250.0, SidebarParser.purse(List.of("Piggy: 250")).orElse(-1), "piggy bank as purse");
			checkEquals(12345, SidebarParser.bits(lines).orElse(-1), "bits");
			check(SidebarParser.area(List.of("Purse: 5")) == null, "no area line gives no area");
			check(SidebarParser.isSkyblockTitle("SKY BLOCK CO-OP"), "SkyBlock title with a space and co-op");
			check(!SidebarParser.isSkyblockTitle("BED WARS"), "another game's title isn't SkyBlock");
		}));

		DevChecks.add(new DevChecks.Step("islands from Mod API modes", 0, client -> {
		}, client -> {
			checkEquals(SkyblockIsland.DWARVEN_MINES, SkyblockIsland.fromMode("mining_3"), "mining_3 is the Dwarven Mines");
			checkEquals(SkyblockIsland.PRIVATE_ISLAND, SkyblockIsland.fromMode("dynamic"), "dynamic is the private island");
			checkEquals(SkyblockIsland.UNKNOWN, SkyblockIsland.fromMode("some_new_island"), "an unlisted mode is Unknown");
			checkEquals(SkyblockIsland.UNKNOWN, SkyblockIsland.fromMode(null), "no mode is Unknown");
		}));

		DevChecks.add(new DevChecks.Step("fake island in dev", 0, client -> {
		}, client -> {
			check(SkyblockLocation.onSkyblock(), "the check run counts as SkyBlock");
			checkEquals(SkyblockIsland.HUB, SkyblockLocation.island(), "the fake island is the Hub");
			checkEquals(1, joins, "joining SkyBlock fired once");
			checkEquals(List.of("->HUB"), islandChanges, "the island change into the Hub");
		}));

		DevChecks.add(new DevChecks.Step("server switches", 0, client -> {
		}, client -> {
			SkyblockLocation.applyLocation("mini12A", "SKYBLOCK", "mining_3", null);
			checkEquals(SkyblockIsland.DWARVEN_MINES, SkyblockLocation.island(), "switching to a Dwarven Mines server");
			checkEquals("HUB>DWARVEN_MINES", islandChanges.getLast(), "island change from the Hub to the Mines");
			SkyblockLocation.applyLocation("lobby3", "MAIN", null, null);
			check(!SkyblockLocation.onSkyblock(), "a main lobby isn't SkyBlock");
			checkEquals(1, leaves, "leaving SkyBlock fired once");
			checkEquals(SkyblockIsland.UNKNOWN, SkyblockLocation.island(), "no island outside SkyBlock");
			SkyblockLocation.applyLocation("mini1", "SKYBLOCK", "hub", null);
			checkEquals(2, joins, "coming back to SkyBlock fires join again");
			checkEquals("-" + ">HUB", islandChanges.getLast(), "coming back has no previous island");
		}));

		DevChecks.add(new DevChecks.Step("sidebar from the scoreboard", 30, client -> {
			command(client, "scoreboard objectives add emsb dummy \"SKYBLOCK\"");
			command(client, "scoreboard objectives setdisplay sidebar emsb");
			line(client, "a", 4, "\"⏣ Village\"", "\"\"");
			line(client, "b", 3, "{text:\"Purse: \",color:\"gray\"}", "{text:\"98,765.4\",color:\"gold\"}");
			line(client, "c", 2, "{text:\"Bits: \",color:\"gray\"}", "{text:\"4,321\",color:\"aqua\"}");
			line(client, "d", 1, "\"www.hypixel.net\"", "\"\"");
		}, client -> {
			checkEquals("SKYBLOCK", SkyblockLocation.sidebar().isEmpty() ? null : SkyblockLocation.sidebar().getFirst(), "sidebar title first");
			checkEquals(5, SkyblockLocation.sidebar().size(), "title and four lines");
			checkEquals("Village", SkyblockLocation.area(), "area read from the sidebar");
			checkEquals(98765.4, SkyblockLocation.purse().orElse(-1), "purse read from colored team text");
			checkEquals(4321, SkyblockLocation.bits().orElse(-1), "bits read from colored team text");
		}));

		DevChecks.add(new DevChecks.Step("chat event", 20, client -> {
			command(client, "tellraw @a \"emsb-show hello\"");
			command(client, "tellraw @a {text:\"emsb-hide \",color:\"red\",extra:[{text:\"bye\"}]}");
		}, client -> {
			check(chats.contains("emsb-show hello"), "a chat message reaches listeners");
			check(chats.contains("emsb-hide bye"), "a colored message reaches listeners without formatting");
		}));

		DevChecks.add(new DevChecks.Step("container open event", 10, client -> client.gui.setScreen(new InventoryScreen(client.player)), client -> {
			checkEquals(1, containers.size(), "opening the inventory fires container open once");
			client.gui.setScreen(null);
		}));
	}

	/** One sidebar line: a fake player on the objective, whose team's prefix and suffix are the text. */
	private static void line(net.minecraft.client.Minecraft client, String team, int score, String prefix, String suffix) {
		command(client, "team add emsb_" + team);
		command(client, "team modify emsb_" + team + " prefix " + prefix);
		command(client, "team modify emsb_" + team + " suffix " + suffix);
		command(client, "team join emsb_" + team + " #line_" + team);
		command(client, "scoreboard players set #line_" + team + " emsb " + score);
	}
}
