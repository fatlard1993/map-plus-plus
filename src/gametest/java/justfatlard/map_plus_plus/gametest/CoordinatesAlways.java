package justfatlard.map_plus_plus.gametest;

import java.util.List;
import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.MinimapPrefs;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.SettingsApi;
import justfatlard.pandorical.client.component.MapComponent;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.client.hud.HudOverlay;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;

/**
 * The line under the minimap says where the player is, on a map alone and with a compass beside
 * it, far out where the numbers are long and on the smallest map there is; the compass's distance
 * is under it.
 */
public final class CoordinatesAlways implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a -13591 100 -17255");
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.getAbilities().flying = true;
				player.onUpdateAbilities();
				slot(player, MapPlusPlusInventory.MAP_SLOT, MapItem.create(s.overworld(), player.getBlockX(), player.getBlockZ(), (byte) 0, true, false));
			});
			says(context, "with a map alone", false);
			server.runOnServer(s -> slot(connection.getServerPlayer(), MapPlusPlusInventory.COMPASS_SLOT, new ItemStack(Items.COMPASS)));
			says(context, "with a compass", true);
			context.takeScreenshot("coordinates-with-a-compass");
			server.runOnServer(s -> size(connection.getServerPlayer(), 50));
			says(context, "with a compass, on the smallest map", true);
			context.takeScreenshot("coordinates-on-the-smallest-map");
			server.runOnServer(s -> size(connection.getServerPlayer(), 100));
		}
		System.out.println("[map-plus-plus test] PASSED CoordinatesAlways");
	}

	// The game can lag seconds behind while far-off land loads, so the readout gets a while to come right.
	private static void says(ClientGameTestContext context, String when, boolean distance) {
		String wrong = "";
		for (int tries = 0; tries < 30; tries++) {
			context.waitTicks(20);
			wrong = context.computeOnClient(client -> {
				HudOverlay map = HudManager.getActiveOverlays().get("map-plus-plus:minimap");
				if (map == null) return "there is no minimap";
				List<String> lines = ((MapComponent) map.componentIndex.get("minimap")).readout();
				BlockPos at = client.player.blockPosition();
				String where = at.getX() + "/" + at.getY() + "/" + at.getZ();
				if (lines.stream().noneMatch(line -> line.replace(" ", "").contains(where))) return "the minimap does not say " + where + ", only " + lines;
				if (lines.stream().anyMatch(line -> line.matches(".*\\dm$")) != distance) return "the distance is wrong: " + lines;
				return "";
			});
			if (wrong.isEmpty()) return;
		}
		throw new AssertionError(when + " " + wrong);
	}

	private static void slot(ServerPlayer player, int slot, ItemStack stack) {
		PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, slot, stack);
	}

	private static void size(ServerPlayer player, int size) {
		try {
			var field = MinimapPrefs.class.getDeclaredField("size");
			field.setAccessible(true);
			@SuppressWarnings("unchecked")
			var setting = (SettingsApi.Setting<Integer>) field.get(null);
			setting.set(player, size);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot set the minimap's size", e);
		}
	}
}
