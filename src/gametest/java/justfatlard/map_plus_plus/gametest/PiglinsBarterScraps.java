package justfatlard.map_plus_plus.gametest;

import justfatlard.pandorical.gametest.LootFinds;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** A piglin in the Nether barters a scrap of paper now and then, each with an X on a bastion or a fortress no other marks, and what the game gives as often as ever. Anywhere without either, it has none to give. */
public final class PiglinsBarterScraps implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(creation -> creation.setGenerateStructures(true)).create()) {
			world.getConnection().waitForChunksRender();
			String wrong = world.getServer().computeOnServer(s -> wrong(s.overworld(), world.getConnection().getServerPlayer().blockPosition()));
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		System.out.println("[map-plus-plus test] PASSED PiglinsBarterScraps");
	}

	private static String wrong(ServerLevel level, BlockPos at) {
		ServerLevel nether = level.getServer().getLevel(Level.NETHER);
		String wrong = LootFinds.wrong(nether, at, BuiltInLootTables.PIGLIN_BARTERING, Map.of("1 minecraft:filled_map", 0.01), 5_000);
		if (!wrong.isEmpty()) return wrong;
		Structure bastion = nether.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.BASTION_REMNANT);
		Structure fortress = nether.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.FORTRESS);
		Set<String> places = new HashSet<>();
		int scraps = 0;
		for (ItemStack given : LootFinds.rolls(nether, at, BuiltInLootTables.PIGLIN_BARTERING, 2_000)) {
			if (!given.is(Items.FILLED_MAP)) continue;
			scraps++;
			if (MapItem.getSavedData(given, nether) == null) return "a scrap of paper is no map: " + given;
			var marks = given.getOrDefault(DataComponents.MAP_DECORATIONS, MapDecorations.EMPTY).decorations().values();
			if (marks.size() != 1) return "a scrap of paper has " + marks.size() + " marks";
			MapDecorations.Entry mark = marks.iterator().next();
			ChunkAccess chunk = nether.getChunk((int) mark.x() >> 4, (int) mark.z() >> 4, ChunkStatus.STRUCTURE_STARTS);
			boolean there = Stream.of(bastion, fortress).map(chunk::getStartForStructure).anyMatch(Objects::nonNull);
			if (!there) return "a scrap of paper points at nothing, at " + mark.x() + ", " + mark.z();
			places.add(mark.x() + ", " + mark.z());
		}
		if (scraps == 0) return "no scraps of paper in 2000 barters";
		if (places.size() != scraps) return scraps + " scraps of paper point to only " + places.size() + " places";
		return LootFinds.rolls(level, at, BuiltInLootTables.PIGLIN_BARTERING, 2_000).stream().anyMatch(given -> given.is(Items.FILLED_MAP))
			? "a piglin in the overworld bartered a scrap of paper" : "";
	}
}
