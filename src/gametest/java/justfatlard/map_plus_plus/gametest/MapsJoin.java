package justfatlard.map_plus_plus.gametest;

import com.mojang.authlib.GameProfile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.MinimapPrefs;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.MapMarker;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.SettingsApi;
import justfatlard.pandorical.client.component.AbstractComponent;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.client.hud.HudOverlay;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Near the edge of the map in the slot, a map of the ground beside it carried in the inventory goes
 * on where it ends: the player stays in the middle of the minimap, across the edge and past it, and
 * what is marked on either is marked where it is. With no such map the view stops at the edge, so
 * none of it is spent on ground there is no map of, however close it is zoomed.
 */
public final class MapsJoin implements FabricClientGameTest {
	private static final String ICONS = "map-plus-plus-gametest:icons", SQUARES = "map-plus-plus-gametest:squares";
	/** Whether the marks are published, so no other test's map has them. */
	private static volatile boolean marking;
	private static final int RED = MapColor.COLOR_RED.col, BLUE = MapColor.COLOR_BLUE.col, GREEN = MapColor.COLOR_GREEN.col;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			server.runCommand("gamemode creative @a");
			server.runCommand("gamerule spawn_mobs false");

			int[] centre = server.computeOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.getAbilities().flying = true;
				player.onUpdateAbilities();
				ItemStack slotted = painted(s, player.getBlockX(), player.getBlockZ(), MapColor.COLOR_RED);
				PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.MAP_SLOT, slotted);
				MapItemSavedData data = MapItem.getSavedData(slotted, s.overworld());
				// One that is nowhere near, which has no business being drawn
				player.getInventory().setItem(20, painted(s, data.centerX + 1280, data.centerZ, MapColor.COLOR_GREEN));
				ItemStack compass = new ItemStack(Items.COMPASS);
				compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(
					Optional.of(GlobalPos.of(s.overworld().dimension(), new BlockPos(data.centerX + 40, 64, data.centerZ))), false));
				PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.COMPASS_SLOT, compass);
				return new int[] {data.centerX, data.centerZ, slotted.get(DataComponents.MAP_ID).id()};
			});

			// Alone, the map stays where it is and the player walks across it
			stand(server, connection, centre[0] + 60, centre[1]);
			expect(context, "view", "0.0,0.0");
			picture(context, "alone at the edge", RED, RED, RED);
			zoom(server, connection, 20);
			expect(context, "view", "64.0,32.0");
			picture(context, "alone at the edge, twice as close", RED, RED, RED);
			zoom(server, connection, 10);

			int east = server.computeOnServer(s -> {
				ItemStack beside = painted(s, centre[0] + 128, centre[1], MapColor.COLOR_BLUE);
				connection.getServerPlayer().getInventory().setItem(21, beside);
				return beside.get(DataComponents.MAP_ID).id();
			});
			expect(context, "view", "60.0,0.0");
			check(prop(context, "sheets").equals(east + ",128.0,0.0"), "beside the slotted map: " + prop(context, "sheets"));
			picture(context, "at the edge with the next map", RED, RED, BLUE);

			stand(server, connection, centre[0] + 63, centre[1]);
			expect(context, "view", "63.0,0.0");
			check(prop(context, "map_id").equals(centre[2] + ""), "off the slotted map before its edge");
			// Two blocks on, over the edge: the view has moved by two and no more
			stand(server, connection, centre[0] + 65, centre[1]);
			expect(context, "view", "-63.0,0.0");
			check(prop(context, "map_id").equals(east + ""), "past the edge the player is not on the next map");
			check(prop(context, "sheets").equals(centre[2] + ",-128.0,0.0"), "the slotted map is not beside it: " + prop(context, "sheets"));
			picture(context, "just past the edge", RED, null, BLUE);
			// The lodestone back on the slotted map, 25 blocks behind: marked there, not at a border
			check(prop(context, "compass_dec_x").equals("-176") && prop(context, "compass_off_map").equals("false"),
				"the lodestone is marked at " + prop(context, "compass_dec_x") + ", off the map: " + prop(context, "compass_off_map"));

			// At the far side the view stops with the ground, the lodestone out of it and on its rim
			stand(server, connection, centre[0] + 128 + 50, centre[1]);
			expect(context, "view", "0.0,0.0");
			picture(context, "at the far side of the next map", BLUE, BLUE, BLUE);
			check(prop(context, "compass_dec_x").equals("-127") && prop(context, "compass_off_map").equals("true"),
				"the lodestone out of view is marked at " + prop(context, "compass_dec_x"));

			// Half as close, both maps fill the frame's width and lie across its middle
			zoom(server, connection, 5);
			expect(context, "view", "-128.0,-64.0");
			picture(context, "both maps at half size", RED, null, BLUE);
			zoom(server, connection, 10);

			// Every kind of mark, on the slotted map alone and then across the two
			ItemStack beside = server.computeOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				ItemStack next = player.getInventory().removeItemNoUpdate(21);
				var level = s.overworld();
				for (int[] at : new int[][] {{10, 5}, {110, 5}}) {
					BlockPos pos = new BlockPos(centre[0] + at[0], 100, centre[1] + at[1]);
					level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
					level.setBlockAndUpdate(pos, Blocks.BANNER.black().defaultBlockState());
					MapId map = at[0] < 64 ? new MapId(centre[2]) : next.get(DataComponents.MAP_ID);
					check(MapItem.getSavedData(map, level).toggleBanner(level, pos), "the banner did not go on its map");
				}
				for (String kind : List.of(ICONS, SQUARES)) {
					int z = centre[1] + (kind.equals(ICONS) ? -40 : 30);
					List<MapMarker> marked = List.of(
						MapMarker.at(kind, "near", Level.OVERWORLD, centre[0] + 20, z, "Near"),
						MapMarker.at(kind, "next", Level.OVERWORLD, centre[0] + 100, z, "Next"));
					PandoricalApi.maps().markers(new MapMarker.Kind(kind, "Marks", 0xFFFFAA00, kind.equals(ICONS) ? "minecraft:orange_banner" : null),
						source -> marking ? marked : List.of());
				}
				marking = true;
				for (int x : new int[] {45, 85}) {
					FakePlayer other = FakePlayer.get(level, new GameProfile(UUID.nameUUIDFromBytes(("maps-join-" + x).getBytes()), "Other" + x));
					other.setPos(centre[0] + x, 150, centre[1] - 25);
					level.players().add(other);
				}
				return next;
			});
			List<String> wrong = new ArrayList<>();
			// Clear of the map's edge, where the frame would pass for a mark.
			stand(server, connection, centre[0] + 52, centre[1]);
			expect(context, "view", "0.0,0.0");
			context.waitTicks(40);
			marked(context, "one map", wrong, Map.of("the player's own arrow", new int[] {52, 0}, "the compass's place", new int[] {40, 0},
				"a banner", new int[] {10, 5}, "another mod's icon", new int[] {20, -40}, "another mod's square", new int[] {20, 30}, "another player", new int[] {45, -25}));
			server.runOnServer(s -> connection.getServerPlayer().getInventory().setItem(21, beside));
			stand(server, connection, centre[0] + 60, centre[1]);
			expect(context, "view", "60.0,0.0");
			context.waitTicks(40);
			Map<String, int[]> both = new LinkedHashMap<>();
			both.put("the player's own arrow", new int[] {60, 0});
			both.put("the compass's place", new int[] {40, 0});
			both.put("a banner", new int[] {10, 5});
			both.put("a banner on the next map", new int[] {110, 5});
			both.put("another mod's icon", new int[] {20, -40});
			both.put("another mod's icon on the next map", new int[] {100, -40});
			both.put("another mod's square", new int[] {20, 30});
			both.put("another mod's square on the next map", new int[] {100, 30});
			both.put("another player", new int[] {45, -25});
			both.put("another player on the next map", new int[] {85, -25});
			marked(context, "two maps", wrong, both);
			server.runOnServer(s -> {
				marking = false;
				s.overworld().players().removeIf(FakePlayer.class::isInstance);
			});
			if (!wrong.isEmpty()) throw new AssertionError("not drawn where they are: " + String.join("; ", wrong));
		}
		System.out.println("[map-plus-plus test] PASSED MapsJoin");
	}

	/** Whether each of these, in blocks from the slotted map's centre, has something drawn over the flat ground there. */
	private static void marked(ClientGameTestContext context, String name, List<String> wrong, Map<String, int[]> marks) {
		Shot shot = shoot(context, "marks on " + name);
		String[] view = prop(context, "view").split(",");
		for (var mark : marks.entrySet()) {
			// A place that takes in anything past the ground could never be found empty.
			float x = mark.getValue()[0] + 64 - Float.parseFloat(view[0]), y = mark.getValue()[1] + 64 - Float.parseFloat(view[1]);
			check(x >= 5 && x <= 123 && y >= 5 && y <= 123, mark.getKey() + " is too near the edge to look for");
			int drawn = 0;
			for (int dx = -4; dx <= 4; dx++) {
				for (int dy = -4; dy <= 4; dy++) {
					int seen = shot.at(x + dx, y + dy);
					if (!near(seen, RED) && !near(seen, BLUE)) drawn++;
				}
			}
			if (drawn < 6) wrong.add(mark.getKey() + " on " + name);
		}
	}

	/** A map of one flat colour, locked so nothing is drawn over it. */
	private static ItemStack painted(MinecraftServer server, int x, int z, MapColor colour) {
		ItemStack map = MapItem.create(server.overworld(), x, z, (byte) 0, true, false);
		MapItemSavedData data = MapItem.getSavedData(map, server.overworld()).locked();
		Arrays.fill(data.colors, colour.getPackedId(MapColor.Brightness.HIGH));
		server.overworld().setMapData(map.get(DataComponents.MAP_ID), data);
		return map;
	}

	private static void stand(TestServerContext server, TestServerConnection connection, int x, int z) {
		server.runOnServer(s -> connection.getServerPlayer().teleportTo(x, 150, z));
	}

	@SuppressWarnings("unchecked")
	private static void zoom(TestServerContext server, TestServerConnection connection, int tenths) {
		server.runOnServer(s -> {
			try {
				var field = MinimapPrefs.class.getDeclaredField("zoomTenths");
				field.setAccessible(true);
				((SettingsApi.Setting<Integer>) field.get(null)).set(connection.getServerPlayer(), tenths);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("cannot set the minimap's zoom", e);
			}
		});
	}

	private static void expect(ClientGameTestContext context, String prop, String value) {
		String was = "";
		for (int tries = 0; tries < 40; tries++) {
			context.waitTicks(5);
			if ((was = prop(context, prop)).equals(value)) return;
		}
		throw new AssertionError("the minimap's " + prop + " is " + was + ", not " + value);
	}

	private static String prop(ClientGameTestContext context, String name) {
		return context.computeOnClient(client -> {
			HudOverlay map = HudManager.getActiveOverlays().get("map-plus-plus:minimap");
			if (map == null) return "";
			try {
				var field = AbstractComponent.class.getDeclaredField("props");
				field.setAccessible(true);
				return ((Map<?, ?>) field.get(map.componentIndex.get("minimap"))).get(name) + "";
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("cannot read the minimap", e);
			}
		});
	}

	/** A picture of the game, and where the minimap's ground is in it, in the window's own units. */
	private record Shot(BufferedImage image, float scale, float left, float top, float inner) {
		/** The colour at a place in the frame, in map pixels from its top left at no zoom. */
		int at(float x, float y) {
			int px = Math.round((left + x * inner / 128f) * scale), py = Math.round((top + y * inner / 128f) * scale);
			return image.getRGB(Math.clamp(px, 0, image.getWidth() - 1), Math.clamp(py, 0, image.getHeight() - 1)) & 0xFFFFFF;
		}
	}

	private static Shot shoot(ClientGameTestContext context, String name) {
		context.waitTicks(10);
		int[] frame = context.computeOnClient(client -> {
			HudOverlay map = HudManager.getActiveOverlays().get("map-plus-plus:minimap");
			AbstractComponent minimap = (AbstractComponent) map.componentIndex.get("minimap");
			return new int[] {client.getWindow().getGuiScaledWidth(), Math.round(minimap.displayedGeometry(0f).width()), map.offsetX, map.offsetY};
		});
		BufferedImage image;
		try {
			image = ImageIO.read(context.takeScreenshot("maps-join-" + name.replace(' ', '-').replace(",", "")).toFile());
		} catch (IOException e) {
			throw new AssertionError("cannot read the picture", e);
		}
		float inner = frame[1] * 128f / 142f;
		return new Shot(image, image.getWidth() / (float) frame[0], frame[0] - frame[2] - frame[1] + (frame[1] - inner) / 2f, frame[3] + (frame[1] - inner) / 2f, inner);
	}

	/** What is drawn an eighth, a half and seven eighths of the way across the minimap, above its middle; null for not looked at. */
	private static void picture(ClientGameTestContext context, String name, Integer... colours) {
		Shot shot = shoot(context, name);
		float[] across = {0.125f, 0.5f, 0.875f};
		for (int i = 0; i < across.length; i++) {
			if (colours[i] == null) continue;
			int seen = shot.at(across[i] * 128, 0.35f * 128);
			check(near(seen, colours[i]), name + ": " + across[i] + " of the way across is " + Integer.toHexString(seen)
				+ (near(seen, GREEN) ? ", a map from far away" : "") + ", not " + Integer.toHexString(colours[i]));
		}
	}

	private static boolean near(int a, int b) {
		for (int shift = 0; shift <= 16; shift += 8) if (Math.abs((a >> shift & 255) - (b >> shift & 255)) > 12) return false;
		return true;
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
