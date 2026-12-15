package justfatlard.map_plus_plus;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import justfatlard.map_plus_plus.MapPlusPlusConfig.MinimapPosition;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.SettingsApi;
import net.minecraft.server.level.ServerPlayer;

/**
 * How each player wants their minimap: where it sits, how big, how close, and what it shows.
 *
 * <p>Every one of these is the player's own, kept per player by Pandorical and changed from
 * the mod menu; the config file only says what a player gets before they have chosen. Nothing
 * about a minimap in someone else's corner is the server's business.
 */
public final class MinimapPrefs {
	private MinimapPrefs() {}

	private static SettingsApi.Setting<String> corner;
	private static SettingsApi.Setting<Integer> size;
	private static SettingsApi.Setting<Integer> padding;
	private static SettingsApi.Setting<Integer> zoomTenths;
	private static SettingsApi.Setting<Boolean> coords;
	private static SettingsApi.Setting<Boolean> hostile;
	private static SettingsApi.Setting<Boolean> passive;
	private static SettingsApi.Setting<Boolean> markers;
	private static SettingsApi.Setting<String> radarWithMap;
	private static SettingsApi.Setting<Boolean> sounds;

	/** Declare the settings, once, after the config file has been read for the defaults. */
	public static void register() {
		SettingsApi.Group group = PandoricalApi.settings().group(Main.MOD_ID, "Map++");
		Map<String, String> corners = new LinkedHashMap<>();
		for (MinimapPosition at : MinimapPosition.values()) {
			String id = at.name().toLowerCase(Locale.ROOT);
			corners.put(id, Character.toUpperCase(id.charAt(0)) + id.substring(1).replace('_', ' '));
		}
		corner = group.choice("minimapPosition", "Minimap corner", corners,
				MapPlusPlusConfig.getPosition().name().toLowerCase(Locale.ROOT))
			.onChange(MinimapPrefs::changed);
		size = group.number("minimapSize", "Minimap size", 50, 200, 10, MapPlusPlusConfig.getMinimapSize())
			.describe("Pixels across")
			.onChange(MinimapPrefs::changed);
		padding = group.number("minimapPadding", "Minimap padding", 0, 20, 1, MapPlusPlusConfig.getMinimapPadding())
			.describe("Pixels in from the edge of the screen")
			.onChange(MinimapPrefs::changed);
		zoomTenths = group.number("minimapZoom", "Minimap zoom, tenths", 5, 40, 5, 10)
			.describe("Ten shows the whole map; more shows less of it, closer")
			.onChange(MinimapPrefs::changed);
		coords = group.toggle("minimapCoords", "Minimap coordinates", true)
			.describe("Your facing and position, under the map")
			.onChange(MinimapPrefs::changed);
		hostile = group.toggle("minimapHostile", "Minimap shows hostile mobs", true)
			.onChange(MinimapPrefs::changed);
		passive = group.toggle("minimapPassive", "Minimap shows other mobs", true)
			.onChange(MinimapPrefs::changed);
		markers = group.toggle("minimapMarkers", "Minimap shows places", true)
			.describe("Shared places, portals, ships, villages and whatever else other mods mark on maps")
			.onChange(MinimapPrefs::changed);
		Map<String, String> placements = new LinkedHashMap<>();
		placements.put("docked", "On the map");
		placements.put("stacked", "Stacked");
		placements.put("beside", "Side by side");
		radarWithMap = group.choice("radarWithMap", "Radar with a map", placements, "docked")
			.describe("Where a Mob Sight or Block Magnet radar sits when a map is in the corner too: in a corner of the map, or next to it at full size")
			.onChange(MinimapPrefs::changed);
		sounds = group.toggle("radarSounds", "Sounds on the radar", true)
			.describe("A brief ring where something nearby made a noise, coloured by what made it")
			.onChange(MinimapPrefs::changed);
	}

	private static void changed(ServerPlayer player, Object value) {
		MapEquipHandler.refresh(player);
	}

	/** The anchor name Pandorical's HUD takes. */
	public static String anchor(ServerPlayer player) {
		return corner == null ? MapPlusPlusConfig.getPosition().name().toLowerCase(Locale.ROOT) : corner.get(player);
	}

	public static int size(ServerPlayer player) {
		return size == null ? MapPlusPlusConfig.getMinimapSize() : size.get(player);
	}

	public static int padding(ServerPlayer player) {
		return padding == null ? MapPlusPlusConfig.getMinimapPadding() : padding.get(player);
	}

	public static float zoom(ServerPlayer player) {
		return zoomTenths == null ? 1.0f : zoomTenths.get(player) / 10.0f;
	}

	public static boolean coords(ServerPlayer player) {
		return coords == null || coords.get(player);
	}

	public static boolean hostile(ServerPlayer player) {
		return hostile == null || hostile.get(player);
	}

	public static boolean passive(ServerPlayer player) {
		return passive == null || passive.get(player);
	}

	/** The places other mods mark on maps. */
	public static boolean markers(ServerPlayer player) {
		return markers == null || markers.get(player);
	}

	/** The radar small, in a corner of the minimap, rather than next to it. */
	public static boolean radarDocked(ServerPlayer player) {
		return radarWithMap == null || "docked".equals(radarWithMap.get(player));
	}

	/** The radar beside a minimap rather than stacked past it, along the screen edge. */
	public static boolean radarBeside(ServerPlayer player) {
		return radarWithMap != null && "beside".equals(radarWithMap.get(player));
	}

	/** Rings on the radar where something was just heard. */
	public static boolean sounds(ServerPlayer player) {
		return sounds == null || sounds.get(player);
	}
}
