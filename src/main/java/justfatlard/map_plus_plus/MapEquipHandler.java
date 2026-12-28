package justfatlard.map_plus_plus;

import justfatlard.map_plus_plus.integration.FishingOverlay;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.HudBuilder;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side handler that watches equipped map/compass changes
 * and drives the Pandorical HUD overlay for each player.
 */
public class MapEquipHandler {
	private static final String OVERLAY_ID = "map-plus-plus:minimap";
	private static final String MAP_COMPONENT_ID = "minimap";

	/**
	 * The compass with no map: a needle and a distance, nothing else.
	 *
	 * <p>A compass used to be decoration on a minimap, so equipping one without a
	 * map showed nothing at all. That is wrong for the case the compass is best
	 * at: a death compass, or a lodestone you are walking back to, is a single
	 * bearing and a number, and drawing a whole map around it is the part you do
	 * not need.
	 */
	private static final String NEEDLE_OVERLAY_ID = "map-plus-plus:needle";
	private static final String NEEDLE_COMPONENT_ID = "needle";
	private static final String NEEDLE_LABEL_ID = "needle_distance";
	private static final String NEEDLE_TEXTURE = "map-plus-plus:textures/gui/sprites/needle.png";
	private static final int NEEDLE_SIZE = 16;

	/** Players currently shown the needle, so it is only pushed when it changes. */
	/**
	 * What the needle is currently showing each player, so nothing is pushed twice.
	 *
	 * <p>Was the bearing alone, which meant walking straight at the target never changed it and
	 * the distance under the needle sat frozen the whole way in. Holding what is actually drawn
	 * means anything that changes on screen gets sent and nothing else does.
	 */
	private record NeedleState(int bearing, String label) {}

	private static final Map<UUID, NeedleState> needleBearing = new HashMap<>();

	/**
	 * The eight-point heading the player is facing.
	 *
	 * <p>Minecraft's yaw has zero facing south and grows clockwise, so the labels start there.
	 * The half-step in the rounding puts the boundary between two names in the middle of the gap
	 * between them, rather than on top of one, which is what stops a name flickering when you
	 * stand on a diagonal.
	 */
	private static final String[] HEADINGS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

	private static String headingOf(float yaw) {
		return HEADINGS[Math.floorMod((int) Math.floor(yaw / 45.0F + 0.5F), HEADINGS.length)];
	}

	// Per-player last-known state
	private static final Map<UUID, PlayerState> playerStates = new HashMap<>();

	/** The dots last sent to each player, so the same list is never sent twice. */
	private static final Map<UUID, SentDots> lastMobData = new HashMap<>();

	/** The places last sent to each player, and which map frame they were placed on. */
	private static final Map<UUID, SentMarkers> lastMarkers = new HashMap<>();

	private record SentMarkers(String frame, String markers) {}

	/**
	 * How often the places other mods mark are looked at again for a player's map. Pandorical asks
	 * each mod at most every five seconds, so sooner would only send the same list; a map moving under
	 * the player is sent at once.
	 */
	private static final int MARKERS_EVERY_TICKS = 20;

	/** A dot list as sent: {@code who} is every dot's key, or the entry itself for one that never moves. */
	private record SentDots(String dots, Set<String> who) {}

	/**
	 * How often a player whose client glides the dots is sent where they have got to, and how long
	 * each glide takes, so a dot reaches one place as the next arrives and is drawn half a second
	 * behind the mob. A dot arriving or leaving, or the map moving under them, goes at once.
	 */
	private static final int MOB_SIGHT_GLIDE_TICKS = 10;

	/**
	 * How often Mob Sight looks for what is on the map. The dots are read off the mobs it found
	 * whenever they go out; this only decides how soon a newcomer appears and an old one is let go.
	 */
	private static final int MOB_SIGHT_EVERY_TICKS = 4;
	private static final int MOB_SIGHT_MOST = 50;

	/** The nearest mobs on a player's map when Mob Sight last looked, nearest first. */
	private record MobSightPicks(ResourceKey<Level> dimension, MapId mapId, int centerX, int centerZ, List<LivingEntity> mobs) {}

	private static final Map<UUID, MobSightPicks> mobSightPicks = new HashMap<>();

	/** Everything on a map this tick, looked for once however many players carry it. */
	private record MobSightScan(ResourceKey<Level> dimension, MapId mapId, int centerX, int centerZ) {}

	private static final Map<MobSightScan, List<LivingEntity>> mobSightScans = new HashMap<>();

	/**
	 * Tracks last-sent state per player. compassTargetX/Z are NaN when no target is known.
	 * selfDecX/Y are the player's current decoration bytes on the map (for client self-identification).
	 */
	private record PlayerState(int mapId, boolean hasCompass, double compassTargetX, double compassTargetZ,
			byte selfDecX, byte selfDecY, String view, String sheets, boolean docked) {}

	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("MapEquipHandler");

	public static void tick(MinecraftServer server) {
		if (!PandoricalApi.isAvailable()) return;

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!PandoricalApi.isAvailable(player)) continue;

			MapPlusPlusInventory inv = ((MapPlusPlusPlayerAccess) player).mapPlusPlus$getInventory();
			ItemStack mapStack = inv.getMapStack();
			boolean hasCompass = inv.hasCompass();

			// Before anything is read off the map, in case this is the tick it moves: everything
			// below wants the centre it will have, not the one it is about to leave behind.
			ScrollMap.tick(player, mapStack);

			UUID playerId = player.getUUID();
			PlayerState lastState = playerStates.get(playerId);

			// The minigame gets the screen. Both sit in a corner of it, and only one of them is
			// asking to be watched right now - the map will still be there when the fish is landed.
			// Handled exactly like having no map at all: hidden, and the remembered state dropped,
			// so it comes back fresh rather than resuming mid-thought.
			if (FishingOverlay.isUp(player)) {
				hideMap(player);
				hideNeedle(player);
				hideRadar(player);
				continue;
			}

			if (mapStack.isEmpty()) {
				// No map equipped: the compass can still stand on its own.
				hideMap(player);
				tickNeedleOnly(player, inv, hasCompass);
				continue;
			}

			MapId mapId = mapStack.get(DataComponents.MAP_ID);
			if (mapId == null) {
				hideMap(player);
				tickNeedleOnly(player, inv, hasCompass);
				continue;
			}

			// A map is up, so the needle would be saying the same thing twice. A radar is not: it
			// says what is close and how far above or below, which the map cannot. By default it
			// sits in a corner of the map itself, standing in for the map's needle, so a map and a
			// compass are one thing in the corner rather than two compasses down the screen.
			hideNeedle(player);
			ItemStack compassStack = inv.getCompassStack();
			boolean radarMobs = mobSightLevel(player, compassStack) > 0;
			boolean radarBlocks = BlockMagnet.isMagnet(player, compassStack);
			boolean radar = radarMobs || radarBlocks;
			boolean docked = radar && MinimapPrefs.radarDocked(player);
			if (radar && !docked) tickRadar(player, compassStack, radarMobs, radarBlocks, true);
			else hideRadar(player);

			int mapIdValue = mapId.id();
			MapId slottedId = mapId;

			// Compute compass target (NaN if none)
			double[] target = hasCompass ? computeCompassTarget(player, compassStack) : null;
			double compassTx = (target != null) ? target[0] : Double.NaN;
			double compassTz = (target != null) ? target[1] : Double.NaN;

			// Compute self decoration bytes (server-side, using actual map center).
			// Also compute compass target dec bytes so client can position the X marker
			// without depending on mc.player.getX() (which drifts when clamped at map edge).
			byte selfDecX = 0;
			byte selfDecY = 0;
			int compassDecX = 0;
			int compassDecY = 0;
			boolean compassOffMap = false;
			MapItemSavedData mapData = MapItem.getSavedData(mapId, player.level());
			MapSheets sheets = null;
			ItemStack slottedStack = mapStack;
			MapItemSavedData slottedData = mapData;
			if (mapData != null && PandoricalApi.hasCapability(player, Capabilities.MAP_SHEETS)) {
				// Everything below is about the sheet the player is on, which past the slotted map's
				// edge is the one they carry of the ground there
				sheets = MapSheets.around(player, new MapSheets.Sheet(mapStack, mapId, mapData), MinimapPrefs.zoom(player));
				mapStack = sheets.on().stack();
				mapId = sheets.on().id();
				mapIdValue = mapId.id();
				mapData = sheets.on().data();
			}
			if (mapData != null) {
				int scaleFactor = 1 << mapData.scale;
				int rawX = (int)Math.round((player.getX() - mapData.centerX) / scaleFactor * 2.0);
				int rawY = (int)Math.round((player.getZ() - mapData.centerZ) / scaleFactor * 2.0);
				selfDecX = (byte)Math.max(-127, Math.min(127, rawX));
				selfDecY = (byte)Math.max(-127, Math.min(127, rawY));
				// Compass target as stable map dec bytes (independent of player position).
				//
				// Walked back along its own bearing when it falls outside, rather than clamped
				// per axis: two independent clamps put anything past a corner *in* that corner,
				// so a target away to the north-east and one away to the east arrived at the
				// same pixel. Scaling both by the same factor keeps the direction, which is the
				// only thing an off-map marker has left to say.
				if (!Double.isNaN(compassTx) && !Double.isNaN(compassTz)) {
					double dx = (compassTx - mapData.centerX) / scaleFactor * 2.0;
					double dz = (compassTz - mapData.centerZ) / scaleFactor * 2.0;
					if (sheets != null) {
						compassOffMap = !sheets.shows(dx / 2 + 64, dz / 2 + 64);
						if (compassOffMap) {
							double[] rim = towards(selfDecX, selfDecY, dx, dz, sheets);
							dx = rim[0];
							dz = rim[1];
						}
					} else {
						double furthest = Math.max(Math.abs(dx), Math.abs(dz));
						compassOffMap = furthest > 127.0;
						if (compassOffMap) {
							dx = dx / furthest * 127.0;
							dz = dz / furthest * 127.0;
						}
					}
					compassDecX = (int) Math.round(dx);
					compassDecY = (int) Math.round(dz);
				}
			}

			PlayerState currentState = new PlayerState(mapIdValue, hasCompass, compassTx, compassTz, selfDecX, selfDecY,
				sheets == null ? "" : sheets.view(), sheets == null ? "" : sheets.entries(), docked);

			// Tick the map, and then post it, because nothing else will.
			if (mapData != null) {
				// Registers the player as a carrier and keeps their position decoration current.
				slottedData.tickCarriedBy(player, slottedStack, null);

				// The terrain scan: this is what turns fog into ground as somebody walks. It draws over a
				// locked map as well, vanilla looking at the lock before calling it.
				Item item = mapStack.getItem();
				if (!mapData.locked && item instanceof MapItem mapItem) {
					MapItemSavedData drawn = mapData;
					MapSlices.drawing(mapId, () -> mapItem.update(player.level(), player, drawn));
				}

				// And the delivery, which vanilla will not do for a map kept here.
				//
				// ServerPlayer walks its own Inventory - all 41 slots of it - and posts a map
				// packet for every map it finds. This slot is an attachment and not part of that
				// inventory, so a map in it was scanned into the server's copy every tick and
				// never sent anywhere: the ground was explored, recorded, and invisible. Taking
				// the map into a hand put it back in the walk and the whole backlog arrived at
				// once, which reads as the map filling in the instant you unequip it.
				//
				// Null when there is nothing new, so this costs a comparison on a still player.
				// One carried in the inventory goes out by that walk.
				Packet<?> update = slottedData.getUpdatePacket(slottedId, player);
				if (update != null) {
					player.connection.send(update);
				}
			}

			if (lastState == null || lastState.docked() != docked
					|| lastState.hasCompass() != hasCompass) {
				// New, or the radar came onto the map or left it, or a compass did: the overlay is built again
				dockedShown.remove(playerId);
				showHud(player, currentState, compassDecX, compassDecY, compassOffMap, sheets);
				playerStates.put(playerId, currentState);
			} else if (lastState.mapId() != mapIdValue) {
				// Map changed
				PandoricalApi.hud().update(player, OVERLAY_ID, List.of(
					new ComponentUpdate(MAP_COMPONENT_ID, buildProps(currentState, compassDecX, compassDecY, compassOffMap))
				));
				playerStates.put(playerId, currentState);
			} else if (!coordEqual(lastState.compassTargetX(), compassTx)
					|| !coordEqual(lastState.compassTargetZ(), compassTz)
					|| lastState.selfDecX() != selfDecX
					|| lastState.selfDecY() != selfDecY
					|| !lastState.view().equals(currentState.view())
					|| !lastState.sheets().equals(currentState.sheets())) {
				// Compass/target/position changed
				PandoricalApi.hud().update(player, OVERLAY_ID, List.of(
					new ComponentUpdate(MAP_COMPONENT_ID, buildProps(currentState, compassDecX, compassDecY, compassOffMap))
				));
				playerStates.put(playerId, currentState);
			}

			if (docked) tickDockedRadar(player, compassStack, radarMobs, radarBlocks, compassTx, compassTz, selfDecX, selfDecY, sheets);

			// --- Mob Sight enchantment: scan nearby mobs and send as HUD prop ---
			// After the overlay is shown, so the first list has a map to land on.
			if (mapData != null) {
				int mobSightLevel = mobSightLevel(player, compassStack);

				int scaleFactor = 1 << mapData.scale;
				Dots dots = new Dots(frameTag(mapIdValue, mapData));

				// Other players, always. Mob Sight decides whether you can see the wildlife;
				// knowing where the people you are playing with are standing is what a shared
				// map is for, and it should not depend on an enchantment.
				otherPlayerDots(player, mapData, scaleFactor, sheets, dots);

				if (mobSightLevel > 0) {
					double cx = mapData.centerX;
					double cz = mapData.centerZ;
					AABB scanBox = mobSightBox(mapData, scaleFactor);
					List<LivingEntity> mobs = mobSightPicks(server, player, mapId, mapData, scaleFactor);

					for (LivingEntity mob : mobs) {
						// Picked up to MOB_SIGHT_EVERY_TICKS ago: gone, or wandered off the map, since.
						if (mob.isRemoved() || !mob.getBoundingBox().intersects(scanBox)) continue;
						int rawDecX = (int) Math.round((mob.getX() - cx) / scaleFactor * 2);
						int rawDecZ = (int) Math.round((mob.getZ() - cz) / scaleFactor * 2);
						byte decX = (byte) Math.max(-127, Math.min(127, rawDecX));
						byte decZ = (byte) Math.max(-127, Math.min(127, rawDecZ));
						int color = mobColor(mob);
						String entityTypeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
						dots.add(decX, decZ, color, entityTypeId, mob);
					}
				} else {
					mobSightPicks.remove(playerId);
				}

				if (BlockMagnet.seeks(player, compassStack)) {
					blockDots(player, mapData, scaleFactor, dots);
				}

				sendDots(server, player, dots);
				sendMarkers(server, player, mapIdValue, mapData, scaleFactor, sheets);
			}
		}
		mobSightScans.clear();
	}

	private static AABB mobSightBox(MapItemSavedData mapData, int scaleFactor) {
		int range = 64 * scaleFactor;
		return new AABB(
			mapData.centerX - range, -64, mapData.centerZ - range,
			mapData.centerX + range, 384, mapData.centerZ + range
		);
	}

	/** The mobs a player's Mob Sight shows, picked again every {@link #MOB_SIGHT_EVERY_TICKS}. */
	private static List<LivingEntity> mobSightPicks(MinecraftServer server, ServerPlayer player, MapId mapId,
			MapItemSavedData mapData, int scaleFactor) {
		ResourceKey<Level> dimension = player.level().dimension();
		MobSightPicks last = mobSightPicks.get(player.getUUID());
		if (last != null && last.mapId().equals(mapId) && last.dimension() == dimension
				&& last.centerX() == mapData.centerX && last.centerZ() == mapData.centerZ
				&& server.getTickCount() % MOB_SIGHT_EVERY_TICKS != 0) {
			return last.mobs();
		}

		// Players are drawn from their own list; without this they arrive twice, once in team
		// colour and once in whatever mobColor makes of them.
		List<LivingEntity> onMap = mobSightScans.computeIfAbsent(new MobSightScan(dimension, mapId, mapData.centerX, mapData.centerZ),
			key -> player.level().getEntitiesOfClass(LivingEntity.class, mobSightBox(mapData, scaleFactor),
				e -> !(e instanceof Player)));

		double px = player.getX(), pz = player.getZ();
		List<LivingEntity> mobs = new ArrayList<>(onMap);
		mobs.sort(Comparator.comparingDouble(e -> {
			double dx = e.getX() - px, dz = e.getZ() - pz;
			return dx * dx + dz * dz;
		}));
		if (mobs.size() > MOB_SIGHT_MOST) {
			mobs = List.copyOf(mobs.subList(0, MOB_SIGHT_MOST));
		}
		mobSightPicks.put(player.getUUID(), new MobSightPicks(dimension, mapId, mapData.centerX, mapData.centerZ, mobs));
		return mobs;
	}

	/**
	 * Where the compass points, as x/z in the player's own dimension, or null: nothing to point
	 * at, or a place in another world, which on this map is the same as nothing.
	 */
	private static double[] computeCompassTarget(ServerPlayer player, ItemStack compassStack) {
		return CompassTarget.resolve(player, compassStack)
			.filter(place -> place.dimension().equals(player.level().dimension()))
			.map(place -> new double[]{place.pos().getX(), place.pos().getZ()})
			.orElse(null);
	}

	/** Format a coordinate as a string, or "" if NaN (no target). */
	private static String formatCoord(double coord) {
		return Double.isNaN(coord) ? "" : String.valueOf(coord);
	}

	/** NaN-aware coordinate equality with 0.5-block tolerance (block centres). */
	private static boolean coordEqual(double a, double b) {
		if (Double.isNaN(a) && Double.isNaN(b)) return true;
		if (Double.isNaN(a) || Double.isNaN(b)) return false;
		return Math.abs(a - b) < 0.5;
	}

	/**
	 * Everyone else on this map, as dots in their team's colour.
	 *
	 * <p>Rides the same channel the mob dots use, because the client already knows how to draw
	 * that: position in map bytes, a colour, and the entity type. Team colour rather than one
	 * flat shade so a glance at the minimap says who is who, and white for anybody unteamed,
	 * which is what {@code getTeamColor} already answers for them.
	 *
	 * <p>The player holding the map is not in the list: they get vanilla's own arrow, drawn from
	 * the self position the server sends separately, so they can tell which dot is theirs by it
	 * not being a dot.
	 */
	private static void otherPlayerDots(ServerPlayer self, MapItemSavedData mapData, int scaleFactor, MapSheets sheets, Dots out) {
		double cx = mapData.centerX;
		double cz = mapData.centerZ;

		for (ServerPlayer other : self.level().players()) {
			// Hidden the way the locator bar hides them: a spectator is not there, and somebody
			// who drank invisibility meant it. And anyone who asked not to be shown on maps.
			if (other == self || other.isSpectator() || other.isInvisible()) continue;
			if (!shownOnMaps(other)) continue;
			int[] at = mark(other.getX(), other.getZ(), mapData, scaleFactor, sheets);
			if (at == null) continue;

			out.add(at[0], at[1], playerColor(other), "minecraft:player", other);
		}
	}

	/** A place in map decoration units, or null when it is neither on the map nor on ground shown beside it. */
	private static int[] mark(double x, double z, MapItemSavedData map, int scaleFactor, MapSheets sheets) {
		double px = (x - map.centerX) / scaleFactor, pz = (z - map.centerZ) / scaleFactor;
		if (Math.abs(px) <= 64 && Math.abs(pz) <= 64) {
			return new int[] {(int) Math.clamp(Math.round(px * 2), -127, 127), (int) Math.clamp(Math.round(pz * 2), -127, 127)};
		}
		if (sheets == null || !sheets.shows(px + 64, pz + 64)) return null;
		return new int[] {(int) Math.round(px * 2), (int) Math.round(pz * 2)};
	}

	/** Where a line from the player to a place out of view leaves the view, all in map decoration units. */
	private static double[] towards(double selfX, double selfZ, double x, double z, MapSheets sheets) {
		double dx = x - selfX, dz = z - selfZ;
		double minX = (sheets.viewX() - 64) * 2 + 1, minZ = (sheets.viewZ() - 64) * 2 + 1;
		double maxX = minX + sheets.across() * 2 - 2, maxZ = minZ + sheets.across() * 2 - 2;
		double reach = Math.min(1, Math.min(
			dx > 0 ? (maxX - selfX) / dx : dx < 0 ? (minX - selfX) / dx : 1,
			dz > 0 ? (maxZ - selfZ) / dz : dz < 0 ? (minZ - selfZ) / dz : 1));
		return new double[] {selfX + dx * Math.max(0, reach), selfZ + dz * Math.max(0, reach)};
	}

	/**
	 * A map's dots as they go out: entries for the {@code mobs} prop and, in step with them, the
	 * keys a client glides them by.
	 */
	private static final class Dots {
		private final String frame;
		private final StringBuilder entries = new StringBuilder();
		private final StringBuilder keys = new StringBuilder();
		private final Set<String> who = new HashSet<>();

		Dots(String frame) {
			this.frame = frame;
		}

		/** A dot that moves with {@code entity}, or that never moves when it is null. */
		void add(int decX, int decZ, int color, String typeId, Entity entity) {
			int start = entries.length();
			if (start > 0) {
				entries.append(';');
				keys.append(',');
				start++;
			}
			entries.append(decX).append(',').append(decZ).append(',').append(color).append(',').append(typeId);
			if (entity == null) {
				who.add(entries.substring(start));
			} else {
				String key = dotKey(frame, entity);
				keys.append(key);
				who.add(key);
			}
		}
	}

	/**
	 * Which map, centred where, a dot is on: in its key, so when the map moves under it the dot is
	 * drawn on the new one where it lands, not slid across from where it sat on the old.
	 */
	private static String frameTag(int mapId, MapItemSavedData map) {
		return Integer.toString((31 * (31 * mapId + map.centerX) + map.centerZ) & 0xFFF, 36);
	}

	/** The key {@code entity}'s dot on this map is sent under. */
	public static String dotKey(int mapId, MapItemSavedData map, Entity entity) {
		return dotKey(frameTag(mapId, map), entity);
	}

	private static String dotKey(String frame, Entity entity) {
		return frame + "." + entity.getId();
	}

	/**
	 * Sent when they differ from what was. A client that glides them gets where they have got to
	 * every {@link #MOB_SIGHT_GLIDE_TICKS}, and at once when one comes or goes; any other gets
	 * every change, drawn where it lands.
	 */
	private static void sendDots(MinecraftServer server, ServerPlayer player, Dots dots) {
		UUID playerId = player.getUUID();
		String entries = dots.entries.toString();
		SentDots last = lastMobData.get(playerId);
		if (entries.equals(last == null ? "" : last.dots())) return;

		boolean glides = PandoricalApi.hasCapability(player, Capabilities.DECLARED_MOTION);
		if (glides && last != null && last.who().equals(dots.who)
				&& Math.floorMod(server.getTickCount() + playerId.hashCode(), MOB_SIGHT_GLIDE_TICKS) != 0) {
			return;
		}

		lastMobData.put(playerId, new SentDots(entries, dots.who));
		Map<String, String> mobProps = new java.util.HashMap<>();
		mobProps.put(ComponentType.PROP_MAP_DOTS, entries);
		if (glides) mobProps.put(ComponentType.PROP_MAP_DOT_KEYS, dots.keys.toString());
		PandoricalApi.hud().update(player, OVERLAY_ID, List.of(
			new ComponentUpdate(MAP_COMPONENT_ID, mobProps)
		));
	}

	/**
	 * The places other mods mark for every map, those on this one: shared places, portals, ships,
	 * villages, whatever is published to Pandorical's markers. Pandorical has already left off what
	 * this player may not see, a player still held at the gate seeing none.
	 */
	private static void sendMarkers(MinecraftServer server, ServerPlayer player, int mapId, MapItemSavedData mapData, int scaleFactor, MapSheets sheets) {
		UUID playerId = player.getUUID();
		String frame = frameTag(mapId, mapData) + mapData.scale + mapData.dimension.identifier();
		SentMarkers last = lastMarkers.get(playerId);
		boolean sameFrame = last != null && last.frame().equals(frame);
		if (sameFrame && Math.floorMod(server.getTickCount() + playerId.hashCode(), MARKERS_EVERY_TICKS) != 0) return;

		String entries = MinimapPrefs.markers(player) ? markerEntries(player, mapData, scaleFactor, sheets) : "";
		if (sameFrame && last.markers().equals(entries)) return;
		// A first list with nothing in it has nothing to clear either
		if (last == null && entries.isEmpty()) {
			lastMarkers.put(playerId, new SentMarkers(frame, entries));
			return;
		}
		lastMarkers.put(playerId, new SentMarkers(frame, entries));
		PandoricalApi.hud().update(player, OVERLAY_ID, List.of(
			new ComponentUpdate(MAP_COMPONENT_ID, Map.of(ComponentType.PROP_MAP_MARKERS, entries))
		));
	}

	/** The markers on this map, as {@link ComponentType#PROP_MAP_MARKERS} entries. */
	private static String markerEntries(ServerPlayer player, MapItemSavedData mapData, int scaleFactor, MapSheets sheets) {
		List<justfatlard.pandorical.api.MapMarker> markers;
		try {
			markers = PandoricalApi.maps().markersFor(player);
		} catch (LinkageError older) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		Map<String, justfatlard.pandorical.api.MapMarker.Kind> kinds = new java.util.HashMap<>();
		for (justfatlard.pandorical.api.MapMarker marker : markers) {
			if (!marker.dimension().equals(mapData.dimension)) continue;
			int[] at = mark(marker.x() + 0.5, marker.z() + 0.5, mapData, scaleFactor, sheets);
			if (at == null) continue;
			justfatlard.pandorical.api.MapMarker.Kind kind = kinds.computeIfAbsent(marker.kind(), PandoricalApi.maps()::markerKind);
			int color = marker.color() != 0 ? marker.color() : kind != null ? kind.color() : 0xFFFFFFFF;
			String icon = kind != null && kind.icon() != null ? kind.icon() : "";
			if (!out.isEmpty()) out.append(';');
			out.append(at[0]).append(',').append(at[1]).append(',').append(color).append(',').append(icon);
		}
		return out.toString();
	}

	/** What the player chose about how the map is drawn; the client draws whatever it is told. */
	private static Map<String, String> displayProps(ServerPlayer player) {
		Map<String, String> m = new java.util.HashMap<>();
		m.put(ComponentType.PROP_MAP_ZOOM, String.valueOf(MinimapPrefs.zoom(player)));
		m.put(ComponentType.PROP_MAP_SHOW_COORDS, String.valueOf(MinimapPrefs.coords(player)));
		m.put(ComponentType.PROP_MAP_SHOW_HOSTILE, String.valueOf(MinimapPrefs.hostile(player)));
		m.put(ComponentType.PROP_MAP_SHOW_PASSIVE, String.valueOf(MinimapPrefs.passive(player)));
		return m;
	}

	/**
	 * A preference changed: take the overlays down and forget them, so the next tick puts them
	 * back where and how the player now wants them. Cheaper than teaching every update path
	 * about geometry that changes once in a blue moon.
	 */
	public static void refresh(ServerPlayer player) {
		hideMap(player);
		hideNeedle(player);
		hideRadar(player);
	}

	private static Map<String, String> buildProps(PlayerState state, int compassDecX, int compassDecY, boolean offMap) {
		Map<String, String> m = new java.util.HashMap<>();
		m.put("map_id",       String.valueOf(state.mapId()));
		m.put("rotate",       String.valueOf(state.hasCompass()));
		m.put("compass_tx",   formatCoord(state.compassTargetX()));
		m.put("compass_tz",   formatCoord(state.compassTargetZ()));
		m.put("self_dec_x",   String.valueOf(state.selfDecX()));
		m.put("self_dec_y",   String.valueOf(state.selfDecY()));
		m.put(ComponentType.PROP_MAP_VIEW, state.view());
		m.put(ComponentType.PROP_MAP_SHEETS, state.sheets());
		m.put("compass_off_map", String.valueOf(offMap));
		// The heading arrow the client lays in the corner. Ours to supply, because the texture
		// ships in this mod and pandorical has no business knowing its name. None when the radar
		// has that corner: its rim mark is the needle.
		m.put("needle", state.docked() ? "" : NEEDLE_TEXTURE);
		// Stable map-coord bytes for the X marker: avoids drift when player is clamped at edge
		m.put("compass_dec_x", String.valueOf(compassDecX));
		m.put("compass_dec_y", String.valueOf(compassDecY));
		return m;
	}

	/**
	 * Room under the map for the facing-and-coordinates line: the vanilla font's line height plus
	 * a pixel above and below it.
	 */
	private static final int READOUT_HEIGHT = 11;
	/**
	 * And for a second line, which way and how far, with a compass. Kept whether or not it has a
	 * place to point at just now, or a magnet finding and losing a block would jog all that is below.
	 */
	private static final int DISTANCE_HEIGHT = 10;

	private static int readoutHeight(boolean hasCompass) {
		return READOUT_HEIGHT + (hasCompass ? DISTANCE_HEIGHT : 0);
	}

	private static void showHud(ServerPlayer player, PlayerState state, int compassDecX, int compassDecY, boolean offMap,
			MapSheets sheets) {
		int size = MinimapPrefs.size(player);
		String anchor = MinimapPrefs.anchor(player);
		int padding = MinimapPrefs.padding(player);

		Map<String, String> props = buildProps(state, compassDecX, compassDecY, offMap);
		props.putAll(displayProps(player));
		if (PandoricalApi.hasCapability(player, Capabilities.DECLARED_MOTION)) {
			props.put(ComponentType.PROP_INTERP_TICKS, String.valueOf(MOB_SIGHT_GLIDE_TICKS));
		}
		// Taller than it is wide, by a line or two. The map itself stays square - the component draws
		// it at min(width, height) - and the extra height is the strip the coordinate readout sits
		// in, under the frame instead of printed across the ground it is naming.
		ComponentBuilder comp = new ComponentBuilder(MAP_COMPONENT_ID, ComponentType.MAP)
			.bounds(0, 0, size, size + readoutHeight(state.hasCompass()));
		props.forEach(comp::prop);

		HudBuilder hud = new HudBuilder(OVERLAY_ID)
			.anchor(anchor)
			.offset(padding, padding)
			.component(comp.build());
		if (state.docked()) {
			// After the map, so drawn over it. Empty until the first feed, which follows at once.
			Dock at = dock(player, state.selfDecX(), state.selfDecY(), sheets, false);
			hud.component(new ComponentBuilder(RADAR_COMPONENT_ID, ComponentType.RADAR)
				.bounds(at.x(), at.y(), at.disc(), at.disc())
				.prop(ComponentType.PROP_RADAR_RANGE, String.valueOf(RADAR_RANGE))
				.build());
		}

		PandoricalApi.hud().show(player, hud.build());
	}

	/** Pixels between the docked radar and the edge of the map it sits on. */
	private static final int DOCK_MARGIN = 2;

	private record Dock(int x, int y, int disc, boolean right) {}

	private record DockedState(String blips, String targetX, String targetZ, boolean right) {}

	/** The radars sitting on a map, and what each last showed. */
	private static final Map<UUID, DockedState> dockedShown = new HashMap<>();

	/**
	 * Where the radar sits on the map: a bottom corner, the left by default, and the other one
	 * while the player's own arrow is under it. The arrow is the one mark nothing may cover, so the
	 * radar steps aside rather than the arrow disappearing beneath it.
	 *
	 * <p>Worked out as the map component lays the map in its frame, which is
	 * {@code MapComponent}'s 128 map pixels inside a 7-pixel border either side.
	 */
	private static Dock dock(ServerPlayer player, byte selfDecX, byte selfDecY, MapSheets sheets, boolean wasRight) {
		int size = MinimapPrefs.size(player);
		int mapSize = Math.round(size * 128f / 142f);
		int border = Math.max(1, (size - mapSize) / 2);
		int disc = Math.max(24, mapSize * 2 / 5);
		float perPixel = mapSize / 128f;
		float zoom = MinimapPrefs.zoom(player);

		// The arrow, in pixels from the frame's top left. A client that is not told where the view
		// starts keeps the arrow in the middle zoomed in, and otherwise shows the whole map.
		float ax, ay;
		if (sheets != null) {
			ax = (selfDecX / 2f + 64f - sheets.viewX()) * zoom * perPixel;
			ay = (selfDecY / 2f + 64f - sheets.viewZ()) * zoom * perPixel;
		} else if (zoom > 1f) {
			ax = ay = mapSize / 2f;
		} else {
			ax = (selfDecX / 2f + 64f) * zoom * perPixel;
			ay = (selfDecY / 2f + 64f) * zoom * perPixel;
		}
		// Half the arrow's eight map pixels, and a pixel to spare.
		float reach = 5f * perPixel * Math.max(1f, zoom);
		int top = mapSize - disc - DOCK_MARGIN;
		boolean low = ay > top - reach;
		boolean underLeft = low && ax < DOCK_MARGIN + disc + reach;
		boolean underRight = low && ax > mapSize - DOCK_MARGIN - disc - reach;
		boolean right = wasRight ? !underRight : underLeft;

		return new Dock(border + (right ? mapSize - disc - DOCK_MARGIN : DOCK_MARGIN), border + top, disc, right);
	}

	/**
	 * Feed the radar sitting on the map, and move it to the other corner when the arrow comes
	 * under it. Its heading and distance are in the line under the map, so it has no label.
	 */
	private static void tickDockedRadar(ServerPlayer player, ItemStack compass, boolean mobSight, boolean magnet,
			double targetX, double targetZ, byte selfDecX, byte selfDecY, MapSheets sheets) {
		UUID playerId = player.getUUID();
		DockedState last = dockedShown.get(playerId);
		Dock at = dock(player, selfDecX, selfDecY, sheets, last != null && last.right());
		boolean moved = last == null || last.right() != at.right();
		if (!moved && player.tickCount % RADAR_EVERY_TICKS != 0) return;

		DockedState now = new DockedState(radarFeed(player, mobSight, magnet),
			Double.isNaN(targetX) ? "" : String.valueOf(targetX),
			Double.isNaN(targetZ) ? "" : String.valueOf(targetZ),
			at.right());
		if (now.equals(last)) return;
		dockedShown.put(playerId, now);

		Map<String, String> props = new HashMap<>();
		props.put(ComponentType.PROP_RADAR_BLIPS, now.blips());
		props.put(ComponentType.PROP_RADAR_TARGET_X, now.targetX());
		props.put(ComponentType.PROP_RADAR_TARGET_Z, now.targetZ());
		if (moved) {
			props.put(ComponentType.PROP_X, String.valueOf(at.x()));
			props.put(ComponentType.PROP_Y, String.valueOf(at.y()));
		}
		PandoricalApi.hud().update(player, OVERLAY_ID, List.of(new ComponentUpdate(RADAR_COMPONENT_ID, props)));
	}

	/** Hide the minimap, and forget everything sent to it. */
	private static void hideMap(ServerPlayer player) {
		UUID playerId = player.getUUID();
		if (playerStates.remove(playerId) != null) PandoricalApi.hud().hide(player, OVERLAY_ID);
		lastMobData.remove(playerId);
		lastMarkers.remove(playerId);
		mobSightPicks.remove(playerId);
		dockedShown.remove(playerId);
	}

	/**
	 * Show, update or hide the standalone needle for a player with no map.
	 *
	 * <p>Only pushed when something on screen would differ, so a player standing still costs
	 * nothing and one walking sends about as much as the minimap did.
	 */
	private static void tickNeedleOnly(ServerPlayer player, MapPlusPlusInventory inv, boolean hasCompass) {
		if (!hasCompass) {
			hideNeedle(player);
			hideRadar(player);
			return;
		}

		// Mob Sight or a Block Magnet: the compass draws its own ground. The needle's job goes with
		// it, as the mark on the radar's rim. A magnet that has taken nothing up yet draws it too,
		// empty, so the compass shows what it is for before it is first used.
		boolean mobSight = mobSightLevel(player, inv.getCompassStack()) > 0;
		boolean magnet = BlockMagnet.isMagnet(player, inv.getCompassStack());
		if (mobSight || magnet) {
			hideNeedle(player);
			tickRadar(player, inv.getCompassStack(), mobSight, magnet, false);
			return;
		}
		hideRadar(player);

		double[] target = computeCompassTarget(player, inv.getCompassStack());
		if (target == null) {
			hideNeedle(player);
			return;
		}

		double dx = target[0] - player.getX();
		double dz = target[1] - player.getZ();

		// Yaw that faces the target, then made relative to where the player is
		// already looking, so the needle reads as "that way from here" rather than
		// "north is over there".
		double facing = Math.toDegrees(Math.atan2(-dx, dz));
		int bearing = Math.floorMod((int) Math.round(facing - player.getYRot()), 360);
		int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));

		// Which way the player is facing, which is a different question from which way the
		// needle points: the needle is relative to their heading, so on its own it says
		// "that way from here" and never says where here is pointed.
		String label = headingOf(player.getYRot()) + "  " + distance + "m";

		UUID playerId = player.getUUID();
		NeedleState last = needleBearing.get(playerId);
		if (last != null && last.bearing() == bearing && last.label().equals(label)) return;

		needleBearing.put(playerId, new NeedleState(bearing, label));

		if (last == null) {
			showNeedle(player, bearing, label);
		} else {
			PandoricalApi.hud().update(player, NEEDLE_OVERLAY_ID, List.of(
				new ComponentUpdate(NEEDLE_COMPONENT_ID,
					Map.of(ComponentType.PROP_ROTATION, String.valueOf(bearing))),
				new ComponentUpdate(NEEDLE_LABEL_ID,
					Map.of(ComponentType.PROP_TEXT, label))
			));
		}
	}

	private static void showNeedle(ServerPlayer player, int bearing, String label) {
		String anchor = MinimapPrefs.anchor(player);
		int padding = MinimapPrefs.padding(player);

		HudBuilder hud = new HudBuilder(NEEDLE_OVERLAY_ID)
			.anchor(anchor)
			.offset(padding, padding)
			// Centred over its label, which is the wider of the two and so sets the overlay's
			// width: left-aligned, the needle sat a label's width out of a right-hand corner.
			.component(new ComponentBuilder(NEEDLE_COMPONENT_ID, ComponentType.SPRITE)
				.bounds(NEEDLE_SIZE, 0, NEEDLE_SIZE, NEEDLE_SIZE)
				.prop(ComponentType.PROP_TEXTURE, NEEDLE_TEXTURE)
				.prop(ComponentType.PROP_ROTATION, String.valueOf(bearing))
				// Turning is continuous, so the default short blend is right here:
				// it hides the gap between pushes without lagging the needle.
				.build())
			.component(new ComponentBuilder(NEEDLE_LABEL_ID, ComponentType.TEXT)
				.bounds(0, NEEDLE_SIZE + 2, NEEDLE_SIZE * 3, 9)
				.prop(ComponentType.PROP_TEXT, label)
				.prop(ComponentType.PROP_ALIGN, "center")
				.prop(ComponentType.PROP_SHADOW, "true")
				.build());

		PandoricalApi.hud().show(player, hud.build());
	}

	private static final String RADAR_OVERLAY_ID = "map-plus-plus:radar";
	private static final String RADAR_COMPONENT_ID = "radar";
	private static final String RADAR_LABEL_ID = "radar_label";
	private static final int RADAR_SIZE = 64;
	/** Blocks from the centre to the rim. Mob Sight has the one level, so the one range. */
	private static final int RADAR_RANGE = 32;
	/** How far above and below still counts as near: a cave under your feet is. */
	private static final int RADAR_HEIGHT = 24;
	/**
	 * The list goes out five times a second. The dots move more smoothly than that, because the
	 * client follows each entity it can see; this only decides how soon a newcomer appears.
	 */
	private static final int RADAR_EVERY_TICKS = 4;
	private static final int RADAR_MOST = 64;

	/** Room between the minimap and a radar placed beside it. */
	private static final int RADAR_GAP = 4;

	private record RadarState(String blips, String label, String targetX, String targetZ, int offsetX, int offsetY) {}

	private static final Map<UUID, RadarState> radarShown = new HashMap<>();

	private static int mobSightLevel(ServerPlayer player, ItemStack compass) {
		ItemEnchantments enchantments = compass.get(DataComponents.ENCHANTMENTS);
		if (enchantments == null) return 0;
		return player.level().registryAccess()
			.lookupOrThrow(Registries.ENCHANTMENT)
			.get(Main.MOB_SIGHT)
			.map(enchantments::getLevel)
			.orElse(0);
	}

	/**
	 * Show or update the radar, in the corner itself or, with a minimap there, next along from it:
	 * stacked further from the corner than the map, or beside it, as the player chose. The anchor
	 * takes the offset as a margin from whichever corner it is, so stacked reads as under a map at
	 * the top of the screen and over one at the bottom.
	 */
	private static void tickRadar(ServerPlayer player, ItemStack compass, boolean mobSight, boolean magnet, boolean besideMap) {
		UUID playerId = player.getUUID();
		int padding = MinimapPrefs.padding(player);
		int offsetX = padding, offsetY = padding;
		if (besideMap) {
			if (MinimapPrefs.radarBeside(player)) offsetX += MinimapPrefs.size(player) + RADAR_GAP;
			else offsetY += MinimapPrefs.size(player) + readoutHeight(true) + RADAR_GAP;
		}
		RadarState last = radarShown.get(playerId);
		// The map just came or went: move now, not up to a beat late on top of it
		if (last != null && (last.offsetX() != offsetX || last.offsetY() != offsetY)) {
			hideRadar(player);
			last = null;
		}
		if (last != null && player.tickCount % RADAR_EVERY_TICKS != 0) return;

		double[] target = computeCompassTarget(player, compass);
		String label = headingOf(player.getYRot());
		String targetX = "", targetZ = "";
		if (target != null) {
			double dx = target[0] - player.getX(), dz = target[1] - player.getZ();
			label += "  " + Math.round(Math.sqrt(dx * dx + dz * dz)) + "m";
			targetX = String.valueOf(target[0]);
			targetZ = String.valueOf(target[1]);
		}

		RadarState now = new RadarState(radarFeed(player, mobSight, magnet), label, targetX, targetZ, offsetX, offsetY);
		if (now.equals(last)) return;
		radarShown.put(playerId, now);

		Map<String, String> radarProps = Map.of(
			ComponentType.PROP_RADAR_BLIPS, now.blips(),
			ComponentType.PROP_RADAR_TARGET_X, now.targetX(),
			ComponentType.PROP_RADAR_TARGET_Z, now.targetZ());

		if (last == null) {
			HudBuilder hud = new HudBuilder(RADAR_OVERLAY_ID)
				.anchor(MinimapPrefs.anchor(player))
				.offset(offsetX, offsetY)
				.component(new ComponentBuilder(RADAR_COMPONENT_ID, ComponentType.RADAR)
					.bounds(0, 0, RADAR_SIZE, RADAR_SIZE)
					.prop(ComponentType.PROP_RADAR_RANGE, String.valueOf(RADAR_RANGE))
					.prop(ComponentType.PROP_RADAR_BLIPS, now.blips())
					.prop(ComponentType.PROP_RADAR_TARGET_X, now.targetX())
					.prop(ComponentType.PROP_RADAR_TARGET_Z, now.targetZ())
					.build())
				// No wider than the disc: the overlay is as wide as its widest piece, and a label
				// twice the radar's width held the radar a whole radar's width out of a right-hand
				// corner.
				.component(new ComponentBuilder(RADAR_LABEL_ID, ComponentType.TEXT)
					.bounds(0, RADAR_SIZE + 2, RADAR_SIZE, 9)
					.prop(ComponentType.PROP_TEXT, now.label())
					.prop(ComponentType.PROP_ALIGN, "center")
					.prop(ComponentType.PROP_SHADOW, "true")
					.build());
			PandoricalApi.hud().show(player, hud.build());
		} else {
			PandoricalApi.hud().update(player, RADAR_OVERLAY_ID, List.of(
				new ComponentUpdate(RADAR_COMPONENT_ID, radarProps),
				new ComponentUpdate(RADAR_LABEL_ID, Map.of(ComponentType.PROP_TEXT, now.label()))));
		}
	}

	/** What the radar shows: who is near, what the magnet feels, and what was just heard. */
	private static String radarFeed(ServerPlayer player, boolean mobSight, boolean magnet) {
		String blips = radarBlips(player, mobSight);
		if (magnet) {
			String blocks = blockBlips(player);
			blips = blips.isEmpty() ? blocks : blocks.isEmpty() ? blips : blips + ";" + blocks;
		}
		if (MinimapPrefs.sounds(player)) {
			String heard = soundBlips(player);
			blips = blips.isEmpty() ? heard : heard.isEmpty() ? blips : blips + ";" + heard;
		}
		return blips;
	}

	/**
	 * Everything alive within range, nearest first: who it is, where it was, its colour and how
	 * big it is. The minimap's own filters apply, so a player who hid the wildlife there has it
	 * hidden here too. Without Mob Sight only other players, whom the minimap shows regardless.
	 */
	private static String radarBlips(ServerPlayer player, boolean mobs) {
		boolean hostile = MinimapPrefs.hostile(player);
		boolean passive = MinimapPrefs.passive(player);
		double px = player.getX(), pz = player.getZ();
		double reach = (double) RADAR_RANGE * RADAR_RANGE;

		List<Entity> near = player.level().getEntities(player,
			player.getBoundingBox().inflate(RADAR_RANGE, RADAR_HEIGHT, RADAR_RANGE),
			e -> e instanceof LivingEntity living && living.isAlive() && !e.isSpectator()
				&& !(e instanceof ArmorStand)
				// A block wearing a mob as a costume is a block, not something walking about.
				&& !e.entityTags().contains("block_tip:stand_in")
				// Mob Sight sees through a potion; it does not see through a friend's.
				&& !(e instanceof Player && e.isInvisible()));
		near.removeIf(e -> {
			double dx = e.getX() - px, dz = e.getZ() - pz;
			return dx * dx + dz * dz > reach;
		});
		near.sort(Comparator.comparingDouble(e -> {
			double dx = e.getX() - px, dz = e.getZ() - pz;
			return dx * dx + dz * dz;
		}));

		StringBuilder out = new StringBuilder();
		int count = 0;
		for (Entity e : near) {
			boolean person = e instanceof ServerPlayer;
			int color = person ? playerColor((ServerPlayer) e) : mobColor((LivingEntity) e);
			if (!person && !mobs) continue;
			// People are never wildlife, whatever colour their dot happens to be.
			if (!person && !hostile && color == 0xFFFF3333) continue;
			if (!person && !passive && (color == 0xFF33FF33 || color == 0xFFFFAA00)) continue;
			if (count++ >= RADAR_MOST) break;
			if (out.length() > 0) out.append(';');
			out.append(e.getId()).append(',');
			appendTenths(out, e.getX());
			out.append(',');
			appendTenths(out, e.getY());
			out.append(',');
			appendTenths(out, e.getZ());
			out.append(',').append(color).append(',').append(sizeOf(e));
			if (person) out.append(",p");
		}
		return out.toString();
	}

	private static void appendTenths(StringBuilder out, double value) {
		long tenths = Math.round(Math.abs(value) * 10.0);
		if (value < 0 && tenths != 0) out.append('-');
		out.append(tenths / 10).append('.').append(tenths % 10);
	}

	/**
	 * The blocks the slotted Block Magnet feels, as radar blips, each kind in its own colour. Not entities, so each goes by an
	 * id no entity has, and the radar keeps it where it was put rather than following anything.
	 */
	private static String blockBlips(ServerPlayer player) {
		StringBuilder out = new StringBuilder();
		for (BlockMagnet.Sighting seen : BlockMagnet.seenBy(player)) {
			BlockPos block = seen.pos();
			if (out.length() > 0) out.append(';');
			out.append(-1).append(',')
				.append(block.getX() + 0.5).append(',').append(block.getY() + 0.5).append(',').append(block.getZ() + 0.5)
				.append(',').append(BlockMagnet.colourOf(seen.kind())).append(',').append(1);
		}
		return out.toString();
	}

	/** Points on a sound's ring. Eight two-pixel dots read as a ring at any size the radar draws one. */
	private static final int RING_POINTS = 8;

	/**
	 * What was just heard nearby, each as a small ring rather than a dot, so a noise is never taken for
	 * a mob: it opens out and fades over the two seconds it stays, coloured by what made it. Built of
	 * the smallest blips, each going by an id no entity has so the radar keeps it where it was put; the
	 * radar dims it, as it does a mob, when it was well above or below.
	 */
	private static String soundBlips(ServerPlayer player) {
		List<SoundMarks.Heard> heard = SoundMarks.heardBy(player, RADAR_RANGE, RADAR_HEIGHT);
		if (heard.isEmpty()) return "";
		int now = player.level().getServer().getTickCount();
		StringBuilder out = new StringBuilder();
		for (SoundMarks.Heard sound : heard) {
			float age = Math.clamp((now - sound.tick()) / (float) SoundMarks.LASTS_TICKS, 0f, 1f);
			// Fainter than a mob's dot from the start: a ring says something was heard, not that it is there.
			int alpha = Math.round(180 * (1f - age * 0.8f));
			int colour = (alpha << 24) | (sound.colour() & 0x00FFFFFF);
			// In blocks; the radar is a little under a pixel to the block.
			double radius = sound.big() ? 5.0 + 3.0 * age : 3.0 + 2.0 * age;
			for (int i = 0; i < RING_POINTS; i++) {
				double a = Math.PI * 2 * i / RING_POINTS;
				if (out.length() > 0) out.append(';');
				out.append(-1).append(',');
				appendTenths(out, sound.x() + Math.cos(a) * radius);
				out.append(',');
				appendTenths(out, sound.y());
				out.append(',');
				appendTenths(out, sound.z() + Math.sin(a) * radius);
				out.append(',').append(colour).append(',').append(1);
			}
		}
		return out.toString();
	}

	/** Whether anyone has a radar up, and so whether sounds are worth keeping at all. */
	public static boolean anyRadar() {
		return !radarShown.isEmpty() || !dockedShown.isEmpty();
	}

	/** The same blocks as minimap dots, where they fall on the map. */
	private static void blockDots(ServerPlayer player, MapItemSavedData map, int scaleFactor, Dots out) {
		int half = 64 * scaleFactor;
		for (BlockMagnet.Sighting seen : BlockMagnet.seenBy(player)) {
			BlockPos block = seen.pos();
			double dx = block.getX() + 0.5 - map.centerX, dz = block.getZ() + 0.5 - map.centerZ;
			if (Math.abs(dx) > half || Math.abs(dz) > half) continue;
			byte decX = (byte) Math.max(-127, Math.min(127, Math.round(dx / scaleFactor * 2)));
			byte decZ = (byte) Math.max(-127, Math.min(127, Math.round(dz / scaleFactor * 2)));
			out.add(decX, decZ, BlockMagnet.colourOf(seen.kind()), Main.MOD_ID + ":block", null);
		}
	}

	/** 1 to 3, by how much of the world the thing takes up: a chicken, a cow, a ravager. */
	private static int sizeOf(Entity e) {
		float bulk = e.getBbWidth() * e.getBbHeight();
		if (bulk < 0.5F) return 1;
		if (bulk < 2.5F) return 2;
		return 3;
	}

	private static void hideRadar(ServerPlayer player) {
		if (radarShown.remove(player.getUUID()) != null) {
			PandoricalApi.hud().hide(player, RADAR_OVERLAY_ID);
		}
	}

	private static void hideNeedle(ServerPlayer player) {
		if (needleBearing.remove(player.getUUID()) != null) {
			PandoricalApi.hud().hide(player, NEEDLE_OVERLAY_ID);
		}
	}

	/**
	 * The colour this player's dot has on everybody's locator bar, so the map and the radar name
	 * them the same way the experience bar already does. Worked out the way the game works it
	 * out: a colour set with /waypoint, then their team's, and failing both the one the client
	 * derives from their UUID.
	 */
	private static int playerColor(ServerPlayer player) {
		return player.waypointIcon().cloneAndAssignStyle(player).color
			.orElseGet(() -> net.minecraft.util.ARGB.setBrightness(
				net.minecraft.util.ARGB.color(255, player.getUUID().hashCode()), 0.9F))
			| 0xFF000000;
	}

	/** Returns ARGB color for a mob dot based on its type. */
	private static int mobColor(LivingEntity entity) {
		if (entity instanceof Villager) return 0xFF3399FF; // blue: villager
		if (entity instanceof Enemy)   return 0xFFFF3333; // red: hostile
		if (entity instanceof Animal)  return 0xFF33FF33; // green: passive
		return 0xFFFFAA00;                                 // orange: other
	}

	public static void onPlayerDisconnect(UUID playerId) {
		playerStates.remove(playerId);
		lastMobData.remove(playerId);
		lastMarkers.remove(playerId);
		mobSightPicks.remove(playerId);
		needleBearing.remove(playerId);
		radarShown.remove(playerId);
		dockedShown.remove(playerId);
	}

	/** A Pandorical from before the choice has nobody asking to be left off. */
	private static boolean shownOnMaps(ServerPlayer player) {
		try {
			return justfatlard.pandorical.api.PandoricalApi.maps().shown(player.level().getServer(), player.getUUID());
		} catch (LinkageError older) {
			return true;
		}
	}
}
