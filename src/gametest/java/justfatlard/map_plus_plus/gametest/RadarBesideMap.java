package justfatlard.map_plus_plus.gametest;

import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.client.component.AbstractComponent;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.client.hud.HudOverlay;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * A Block Magnet compass draws the radar, even before it has taken anything up, and keeps drawing
 * it when a map joins it in the corner: on the map by default, in a bottom corner the player's own
 * arrow is not in, or, stacked, moved out of the map's way rather than hidden under it.
 * A sound nearby is a ring on it for a moment, a block breaking and an explosion included, and the
 * player's own is not. And the enchanting
 * table offers both compass enchantments.
 */
public final class RadarBesideMap implements FabricClientGameTest {
	private static final String MINIMAP = "map-plus-plus:minimap";
	private static final String RADAR = "map-plus-plus:radar";
	private static final String NEEDLE = "map-plus-plus:needle";

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));

			// Mob Sight costs little and comes up on the lower rows; Block Magnet only on the top one
			String low = offeredAt(server, Items.COMPASS, 15), top = offeredAt(server, Items.COMPASS, 30);
			check(low.contains("map-plus-plus:mob_sight"), "the table at level 15 does not offer Mob Sight, only: " + low);
			check(top.contains("map-plus-plus:block_magnet"), "the table at level 30 does not offer Block Magnet, only: " + top);
			String onMap = offeredAt(server, Items.FILLED_MAP, 20);
			check(onMap.contains("map-plus-plus:scroll"), "the table at level 20 does not offer Scroll for a map, only: " + onMap);

			int[] geometry = server.computeOnServer(s -> {
				var player = connection.getServerPlayer();
				ItemStack compass = new ItemStack(Items.COMPASS);
				compass.enchant(s.overworld().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Main.BLOCK_MAGNET), 1);
				PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.COMPASS_SLOT, compass);
				return new int[] {
					justfatlard.map_plus_plus.MinimapPrefs.padding(player),
					justfatlard.map_plus_plus.MinimapPrefs.size(player)};
			});
			int padding = geometry[0], size = geometry[1];

			context.waitFor(client -> overlay(RADAR) != null);
			check(overlay(NEEDLE) == null, "an unused magnet drew the plain needle as well as the radar");
			check(overlay(RADAR).offsetY == padding, "alone, the radar is not in the corner: " + overlay(RADAR).offsetY);

			// A groan six blocks west is a red ring there; the player's own burp six blocks east is
			// nothing, as their own client already played it to them, and nor is a zombie's footstep
			// six blocks north: the mob is a dot on the radar already.
			double playerX = server.computeOnServer(s -> {
				var player = connection.getServerPlayer();
				player.level().playSound(player, player.getX() + 6, player.getY(), player.getZ(),
					SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 1f, 1f);
				player.level().playSound(null, player.getX() - 6, player.getY(), player.getZ(),
					SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE, 1f, 1f);
				player.level().playSound(null, player.getX(), player.getY(), player.getZ() - 6,
					SoundEvents.ZOMBIE_STEP, SoundSource.HOSTILE, 1f, 1f);
				return player.getX();
			});
			context.waitFor(client -> !marks(0xFF3333).isEmpty());
			List<double[]> groan = context.computeOnClient(client -> marks(0xFF3333));
			check(groan.size() >= 4, "the sound is a dot, not a ring: " + groan.size() + " points");
			check(groan.size() <= 8, "a footstep was marked as well as the groan: " + groan.size() + " points");
			double ringX = groan.stream().mapToDouble(p -> p[0]).average().orElse(0);
			check(Math.abs(ringX - (playerX - 6)) < 1.5, "the ring is not where the sound was: " + ringX + " for " + (playerX - 6));
			check(context.computeOnClient(client -> marks(0x3399FF)).isEmpty(), "the player's own sound was marked on their radar");
			context.waitFor(client -> marks(0xFF3333).isEmpty());

			// A block broken eight blocks south by nobody in particular is a yellow ring there; the
			// player's own break eight blocks north is not. An explosion ten blocks east is an orange one.
			double[] at = server.computeOnServer(s -> {
				var player = connection.getServerPlayer();
				var level = player.level();
				BlockPos theirs = player.blockPosition().south(8), mine = player.blockPosition().north(8);
				BlockState stone = Blocks.STONE.defaultBlockState();
				level.setBlock(theirs, stone, Block.UPDATE_ALL);
				level.setBlock(mine, stone, Block.UPDATE_ALL);
				level.levelEvent(player, LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, mine, Block.getId(stone));
				level.removeBlock(mine, false);
				level.destroyBlock(theirs, false);
				level.explode(null, player.getX() + 10, player.getY(), player.getZ(), 1f, Level.ExplosionInteraction.NONE);
				return new double[] {theirs.getX() + 0.5, theirs.getZ() + 0.5, mine.getX() + 0.5, mine.getZ() + 0.5,
					player.getX() + 10, player.getZ()};
			});
			context.waitFor(client -> !marks(0xFFDD33).isEmpty() && !marks(0xFF8800).isEmpty());
			List<double[]> broken = context.computeOnClient(client -> marks(0xFFDD33));
			for (double[] point : broken) {
				check(Math.hypot(point[0] - at[2], point[1] - at[3]) > 6, "the player's own block break was marked on their radar");
				check(Math.hypot(point[0] - at[0], point[1] - at[1]) < 6, "a yellow mark is not where the block broke: " + point[0] + ", " + point[1]);
			}
			List<double[]> boom = context.computeOnClient(client -> marks(0xFF8800));
			double boomX = boom.stream().mapToDouble(p -> p[0]).average().orElse(0);
			double boomZ = boom.stream().mapToDouble(p -> p[1]).average().orElse(0);
			check(Math.hypot(boomX - at[4], boomZ - at[5]) < 1.5, "the explosion's ring is not where it went off: " + boomX + ", " + boomZ);
			context.waitFor(client -> marks(0xFFDD33).isEmpty() && marks(0xFF8800).isEmpty());

			int[] centre = server.computeOnServer(s -> {
				var player = connection.getServerPlayer();
				ItemStack map = MapItem.create(s.overworld(), player.getBlockX(), player.getBlockZ(), (byte) 0, true, false);
				PandoricalApi.playerInventory().setSlot(player, Main.SLOTS_NAMESPACE, MapPlusPlusInventory.MAP_SLOT, map);
				var data = MapItem.getSavedData(map, s.overworld());
				return new int[] {data.centerX, data.centerZ};
			});

			// By default the radar goes onto the map, one thing in the corner: no radar of its own,
			// and no needle on the map, the radar's rim mark being the needle.
			context.waitFor(client -> overlay(RADAR) == null && overlay(MINIMAP) != null
				&& overlay(MINIMAP).componentIndex.get("radar") != null);
			check(context.computeOnClient(client -> propOf(overlay(MINIMAP), "minimap", "needle")).isEmpty(),
				"the map still draws its needle under a radar that has taken its corner");
			int[] docked = context.computeOnClient(client -> placed(overlay(MINIMAP)));
			check(docked[0] >= 0 && docked[0] < size / 2 && docked[1] > size / 2 && docked[1] + docked[2] <= size,
				"the radar is not in the map's bottom left corner: " + docked[0] + ", " + docked[1] + ", " + docked[2] + " across, on a map of " + size);

			// The player's own arrow goes in that corner, and the radar steps across to the other.
			server.runOnServer(s -> connection.getServerPlayer().teleportTo(centre[0] - 58, connection.getServerPlayer().getY(), centre[1] + 58));
			context.waitFor(client -> placed(overlay(MINIMAP))[0] > size / 2);

			// Stacked, it is its own radar again, out past the map.
			server.runOnServer(s -> radarWithMap(connection.getServerPlayer(), "stacked"));
			context.waitFor(client -> overlay(MINIMAP) != null && overlay(RADAR) != null && overlay(RADAR).offsetY > padding);
			check(context.computeOnClient(client -> overlay(MINIMAP).componentIndex.get("radar") == null),
				"stacked, the radar is on the map as well");
			int stacked = context.computeOnClient(client -> overlay(RADAR).offsetY);
			check(stacked >= padding + size, "the radar is still under the map: offset " + stacked + ", map " + size);
			check(overlay(RADAR).offsetX == padding, "stacked, the radar moved sideways: " + overlay(RADAR).offsetX);

			server.runOnServer(s -> PandoricalApi.playerInventory().setSlot(connection.getServerPlayer(),
				Main.SLOTS_NAMESPACE, MapPlusPlusInventory.MAP_SLOT, ItemStack.EMPTY));
			context.waitFor(client -> overlay(MINIMAP) == null && overlay(RADAR) != null && overlay(RADAR).offsetY == padding);
			server.runOnServer(s -> radarWithMap(connection.getServerPlayer(), "docked"));
		}
	}

	/** The radar's left, top and width on the map, in pixels from the map's own corner. */
	private static int[] placed(HudOverlay minimap) {
		var map = minimap.componentIndex.get("minimap");
		var radar = minimap.componentIndex.get("radar");
		return new int[] {radar.getX() - map.getX(), radar.getY() - map.getY(), radar.getWidth()};
	}

	private static String propOf(HudOverlay overlay, String component, String key) {
		try {
			Field props = AbstractComponent.class.getDeclaredField("props");
			props.setAccessible(true);
			@SuppressWarnings("unchecked")
			Map<String, String> values = (Map<String, String>) props.get(overlay.componentIndex.get(component));
			return values.getOrDefault(key, "");
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot read " + component + "'s " + key, e);
		}
	}

	/** Choose where the radar goes with a map, as the player would from the mod menu. */
	private static void radarWithMap(net.minecraft.server.level.ServerPlayer player, String placement) {
		try {
			Field field = justfatlard.map_plus_plus.MinimapPrefs.class.getDeclaredField("radarWithMap");
			field.setAccessible(true);
			@SuppressWarnings("unchecked")
			var setting = (justfatlard.pandorical.api.SettingsApi.Setting<String>) field.get(null);
			setting.set(player, placement);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot choose where the radar goes", e);
		}
	}

	private static String offeredAt(TestServerContext server, net.minecraft.world.item.Item item, int power) {
		return server.computeOnServer(s -> {
			ItemStack compass = new ItemStack(item);
			check(compass.isEnchantable(), item + " is not enchantable, so the table will not take it");
			var table = s.overworld().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
				.getTagOrEmpty(EnchantmentTags.IN_ENCHANTING_TABLE);
			List<EnchantmentInstance> results = EnchantmentHelper.getAvailableEnchantmentResults(power, compass,
				StreamSupport.stream(table.spliterator(), false));
			return results.stream().map(r -> r.enchantment().unwrapKey().map(k -> k.identifier().toString()).orElse("?"))
				.collect(Collectors.joining(","));
		});
	}

	/** The radar's sound-mark points of one colour, as x and z, read from what the server pushed. */
	private static List<double[]> marks(int rgb) {
		HudOverlay radar = overlay(RADAR);
		if (radar == null) return List.of();
		String blips;
		try {
			Field props = AbstractComponent.class.getDeclaredField("props");
			props.setAccessible(true);
			@SuppressWarnings("unchecked")
			Map<String, String> values = (Map<String, String>) props.get(radar.componentIndex.get("radar"));
			blips = values.getOrDefault(ComponentType.PROP_RADAR_BLIPS, "");
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot read the radar's blips", e);
		}
		List<double[]> out = new ArrayList<>();
		if (blips.isEmpty()) return out;
		for (String entry : blips.split(";")) {
			String[] parts = entry.split(",");
			if (parts.length < 6 || !parts[0].equals("-1")) continue;
			if ((Integer.parseInt(parts[4]) & 0xFFFFFF) != rgb) continue;
			out.add(new double[] {Double.parseDouble(parts[1]), Double.parseDouble(parts[3])});
		}
		return out;
	}

	private static HudOverlay overlay(String id) {
		return HudManager.getActiveOverlays().get(id);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
