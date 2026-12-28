package justfatlard.map_plus_plus.gametest;

import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** A map locked with a glass pane keeps its picture in the map slot; one that is not is drawn as its owner stands on it. */
public final class LockedMapStays implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));

			for (boolean locked : new boolean[] {false, true}) {
				server.runOnServer(s -> {
					var player = connection.getServerPlayer();
					ItemStack map = MapItem.create(s.overworld(), player.getBlockX(), player.getBlockZ(), (byte) 0, true, false);
					if (locked) s.overworld().setMapData(map.get(DataComponents.MAP_ID), MapItem.getSavedData(map, s.overworld()).locked());
					PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.MAP_SLOT, map);
				});
				context.waitTicks(100);
				int drawn = server.computeOnServer(s -> {
					ItemStack map = PandoricalApi.playerInventory().getSlot(connection.getServerPlayer(), Main.SLOTS_NAMESPACE, MapPlusPlusInventory.MAP_SLOT);
					MapItemSavedData data = MapItem.getSavedData(map, s.overworld());
					int known = 0;
					for (byte colour : data.colors) if (colour != 0) known++;
					return known;
				});
				if (locked && drawn > 0) throw new AssertionError(drawn + " pixels of a locked map were drawn over in the slot");
				if (!locked && drawn == 0) throw new AssertionError("nothing is drawn on an unlocked map either, so this shows nothing");
			}
		}
		System.out.println("[map-plus-plus test] PASSED LockedMapStays");
	}
}
