package justfatlard.map_plus_plus.gametest;

import java.util.List;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * The narrator reads the pack as columns and rows only while its slots fill a grid. The map and compass slots are a
 * group of their own, named Map++, so the pack is still its 27-slot grid.
 */
public final class SlotsReadAsTheirOwn implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			world.getServer().waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			context.waitTicks(20);

			context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
			context.waitTicks(5);

			String verdict = context.computeOnClient(client -> {
				if (!(client.gui.screen() instanceof InventoryScreen screen)) return "the inventory did not open";

				List<SlotGroup> groups = screen.children().stream()
					.filter(SlotGroup.class::isInstance).map(SlotGroup.class::cast).toList();
				SlotGroup pack = groups.stream().filter(group -> group.getMessage().getString().equals("Inventory")).findFirst().orElse(null);
				SlotGroup ours = groups.stream().filter(group -> group.getMessage().getString().equals("Map++")).findFirst().orElse(null);

				if (pack == null) return "no Inventory group among " + groups.stream().map(group -> group.getMessage().getString()).toList();
				if (pack.children().size() != 27) return "the pack group holds " + pack.children().size() + " slots, not its 27";
				if (ours == null) return "the map and compass slots have no group of their own among " + groups.stream().map(group -> group.getMessage().getString()).toList();
				if (ours.children().size() != 2) return "the Map++ group holds " + ours.children().size() + " slots, not the map and compass";

				return null;
			});

			context.setScreen(() -> null);

			if (verdict != null) throw new AssertionError(verdict);
		}

		context.waitTicks(10);
		System.out.println("[map-plus-plus-test] slots read as their own passed");
	}
}
