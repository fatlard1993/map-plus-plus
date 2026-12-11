package justfatlard.map_plus_plus.gametest;

import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.MapMarker;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.client.component.MapComponent;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.client.hud.HudOverlay;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Places another mod publishes to Pandorical's map markers reach the minimap: those on the map and in
 * its world, not one kept for somebody else, one in another dimension or one off the map's edge; and a
 * new one turns up without the minimap being taken down and put back.
 */
public final class MarkersOnMinimap implements FabricClientGameTest {
	private static final String OVERLAY = "map-plus-plus:minimap";
	private static final String MAP = "minimap";
	private static final String KIND = "map-plus-plus-gametest:camp";

	/** What the source answers, changed by the test: read on the server thread. */
	private static final List<MapMarker> PUBLISHED = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));

			server.runOnServer(s -> {
				var player = connection.getServerPlayer();
				int x = player.getBlockX(), z = player.getBlockZ();
				ItemStack map = MapItem.create(s.overworld(), x, z, (byte) 0, true, false);
				PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.MAP_SLOT, map);
				PUBLISHED.clear();
				PUBLISHED.add(MapMarker.at(KIND, "here", Level.OVERWORLD, x + 5, z + 5, "Here"));
				PUBLISHED.add(MapMarker.at(KIND, "theirs", Level.OVERWORLD, x - 5, z, "Theirs").onlyFor(Set.of(UUID.randomUUID())));
				PUBLISHED.add(MapMarker.at(KIND, "nether", Level.NETHER, x, z, "Nether"));
				PUBLISHED.add(MapMarker.at(KIND, "far", Level.OVERWORLD, x + 5000, z, "Far"));
				PandoricalApi.maps().markers(new MapMarker.Kind(KIND, "Camps", 0xFFFFAA00, "minecraft:orange_banner"),
					source -> List.copyOf(PUBLISHED));
			});
			context.waitFor(client -> markers() == 1, 200);

			server.runOnServer(s -> {
				var player = connection.getServerPlayer();
				PUBLISHED.add(MapMarker.at(KIND, "mine", Level.OVERWORLD, player.getBlockX() - 10, player.getBlockZ() + 3, "Mine")
					.onlyFor(Set.of(player.getUUID())));
				PandoricalApi.maps().markersChanged(KIND);
			});
			context.waitFor(client -> markers() == 2, 200);

			server.runOnServer(s -> {
				PUBLISHED.clear();
				PandoricalApi.maps().markersChanged(KIND);
			});
			context.waitFor(client -> markers() == 0, 200);
		}
	}

	/** How many markers the minimap holds to draw, or -1 with no minimap up. */
	private static int markers() {
		HudOverlay overlay = HudManager.getActiveOverlays().get(OVERLAY);
		if (overlay == null || !(overlay.componentIndex.get(MAP) instanceof MapComponent map)) return -1;
		return map.markerCount();
	}
}
