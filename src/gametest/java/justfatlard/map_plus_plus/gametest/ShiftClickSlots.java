package justfatlard.map_plus_plus.gametest;

import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.PlayerInventoryApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;

/**
 * Shift-clicking a compass or a map in the pack puts it in its slot, and shift-clicking it there
 * takes it back out.
 */
public final class ShiftClickSlots implements FabricClientGameTest {
	/** The inventory menu's first hotbar slot: result, grid, armour and pack come before it. */
	private static final int HOTBAR_0 = 36, HOTBAR_1 = 37;
	/** Vanilla's inventory menu slots; the slots mods add follow, in the order they registered. */
	private static final int VANILLA_SLOTS = 46;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			// Other mods' added slots sit among ours in the menu, and one that takes a compass or a
			// map would be offered it first if it registered first: fill those, so ours are the only
			// empty slots a shift-click can reach.
			server.runOnServer(s -> occupyOtherAcceptingSlots(connection));
			int compassMenuSlot = menuSlotOf(MapPlusPlusInventory.COMPASS_SLOT);

			server.runOnServer(s -> {
				var player = connection.getServerPlayer();
				player.getInventory().setItem(0, new ItemStack(Items.COMPASS));
				player.getInventory().setItem(1, MapItem.create(s.overworld(), player.getBlockX(), player.getBlockZ(), (byte) 0, true, false));
			});
			context.waitFor(client -> client.player.getInventory().getItem(0).is(Items.COMPASS)
				&& client.player.getInventory().getItem(1).is(Items.FILLED_MAP));

			shiftClick(context, HOTBAR_0);
			shiftClick(context, HOTBAR_1);
			server.waitFor(s -> slot(connection, MapPlusPlusInventory.COMPASS_SLOT).is(Items.COMPASS)
				&& slot(connection, MapPlusPlusInventory.MAP_SLOT).is(Items.FILLED_MAP));
			check(server.computeOnServer(s -> connection.getServerPlayer().getInventory().getItem(0).isEmpty()
				&& connection.getServerPlayer().getInventory().getItem(1).isEmpty()),
				"the compass and map were copied into their slots, not moved");

			// A full slot takes no more: the next compass goes where vanilla would put it
			server.runOnServer(s -> connection.getServerPlayer().getInventory().setItem(0, new ItemStack(Items.COMPASS)));
			context.waitFor(client -> client.player.getInventory().getItem(0).is(Items.COMPASS));
			shiftClick(context, HOTBAR_0);
			server.waitFor(s -> connection.getServerPlayer().getInventory().getItem(0).isEmpty());
			check(server.computeOnServer(s -> slot(connection, MapPlusPlusInventory.COMPASS_SLOT).getCount() == 1),
				"a second compass went into a full compass slot");

			// Out of a stack, an empty slot takes one and the rest stay put
			server.runOnServer(s -> {
				var player = connection.getServerPlayer();
				player.getInventory().clearContent();
				PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.COMPASS_SLOT, ItemStack.EMPTY);
				player.getInventory().setItem(0, new ItemStack(Items.COMPASS, 5));
			});
			context.waitFor(client -> client.player.getInventory().getItem(0).getCount() == 5);
			shiftClick(context, HOTBAR_0);
			server.waitFor(s -> slot(connection, MapPlusPlusInventory.COMPASS_SLOT).is(Items.COMPASS));
			check(server.computeOnServer(s -> slot(connection, MapPlusPlusInventory.COMPASS_SLOT).getCount() == 1
				&& connection.getServerPlayer().getInventory().countItem(Items.COMPASS) == 4),
				"shift-clicking a stack did not equip exactly one compass");

			shiftClick(context, compassMenuSlot);
			server.waitFor(s -> slot(connection, MapPlusPlusInventory.COMPASS_SLOT).isEmpty());
			check(server.computeOnServer(s -> connection.getServerPlayer().getInventory().countItem(Items.COMPASS) == 5),
				"shift-clicking out of the compass slot lost it");
		}
	}

	private static void shiftClick(ClientGameTestContext context, int menuSlot) {
		context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId,
			menuSlot, 0, ContainerInput.QUICK_MOVE, client.player));
		context.waitTicks(2);
	}

	/**
	 * Where one of ours sits in the inventory menu: Pandorical adds every registration's slots
	 * after vanilla's, registration by registration, each in the order it listed them.
	 */
	private static int menuSlotOf(int slotIndex) {
		int menuSlot = VANILLA_SLOTS;
		for (PlayerInventoryApi.SlotRegistration registration : PandoricalApi.playerInventory().registeredSlots()) {
			boolean ours = registration.namespace().equals(Main.SLOTS_NAMESPACE);
			for (PlayerInventoryApi.SlotEntry entry : registration.slots()) {
				if (ours && entry.slotIndex() == slotIndex) return menuSlot;
				menuSlot++;
			}
		}
		throw new AssertionError("map-plus-plus's slot " + slotIndex + " is not registered with Pandorical");
	}

	/** Puts something in every other mod's empty added slot that would take a compass or a map. */
	private static void occupyOtherAcceptingSlots(TestServerConnection connection) {
		var player = connection.getServerPlayer();
		ItemStack compass = new ItemStack(Items.COMPASS), map = new ItemStack(Items.FILLED_MAP);
		for (PlayerInventoryApi.SlotRegistration registration : PandoricalApi.playerInventory().registeredSlots()) {
			if (registration.namespace().equals(Main.SLOTS_NAMESPACE)) continue;
			for (PlayerInventoryApi.SlotEntry entry : registration.slots()) {
				var accepts = entry.validator();
				if (!accepts.test(compass) && !accepts.test(map)) continue;
				if (!PandoricalApi.playerInventory().getSlot(player, registration.namespace(), entry.slotIndex()).isEmpty()) continue;
				ItemStack filler = accepts.test(new ItemStack(Items.STICK)) ? new ItemStack(Items.STICK)
					: accepts.test(compass) ? compass.copy() : map.copy();
				PandoricalApi.playerInventory().setSlot(player, registration.namespace(), entry.slotIndex(), filler);
			}
		}
	}

	private static ItemStack slot(TestServerConnection connection, int index) {
		return PandoricalApi.playerInventory().getSlot(connection.getServerPlayer(), Main.SLOTS_NAMESPACE, index);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
