package justfatlard.map_plus_plus.gametest;

import java.util.List;

import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.ScrollMap;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * A scroll map that moves leaves its copies where they were, picture and all, and from then on
 * moves under the id it took. One copied after that leaves its own copies alone just the same.
 */
public final class ScrollLeavesCopies implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = world.getConnection().getServerPlayer();
				ItemStack map = MapItem.create(level, player.getBlockX() + 2000, player.getBlockZ(), (byte) 0, true, false);
				map.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Main.SCROLL), 1);
				ItemStack framed = map.copy();
				MapItemSavedData picture = MapItem.getSavedData(framed, level);
				picture.setColor(5, 5, (byte) 9);

				ScrollMap.tick(player, map);
				check(Math.abs(MapItem.getSavedData(map, level).centerX - player.getX()) < 130, "the map did not come to the player");
				check(MapItem.getSavedData(framed, level) == picture && picture.colors[5 + 5 * 128] == 9, "a copy lost its picture when the map moved");

				MapId own = map.get(DataComponents.MAP_ID);
				drift(level, player, own);
				ScrollMap.tick(player, map);
				check(map.get(DataComponents.MAP_ID).equals(own), "the map takes a new id every time it moves");

				CraftingInput grid = CraftingInput.of(2, 1, List.of(map, new ItemStack(Items.MAP)));
				ItemStack copies = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value().assemble(grid);
				check(copies.getCount() == 2 && own.equals(copies.get(DataComponents.MAP_ID)), "the map was not copied: " + copies);
				ItemStack carried = copies.split(1);
				drift(level, player, own);
				ScrollMap.tick(player, carried);
				check(!carried.get(DataComponents.MAP_ID).equals(own), "a map copied after it had moved still takes its copy with it");
			});
		}
		System.out.println("[map-plus-plus test] PASSED ScrollLeavesCopies");
	}

	/** As if the player had walked off this map. */
	private static void drift(ServerLevel level, ServerPlayer player, MapId id) {
		level.setMapData(id, MapItemSavedData.createFresh(player.getX() + 2000, player.getZ(), (byte) 0, true, true, level.dimension()));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
