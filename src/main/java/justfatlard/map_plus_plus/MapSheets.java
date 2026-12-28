package justfatlard.map_plus_plus;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * What of the ground the minimap shows: the map in the slot, and any other of the same scale the
 * player carries that touches it, or touches one that does, laid beside it as on a wall of maps.
 *
 * <p>All of it is measured in map pixels from the top left corner of the sheet the player is on.
 */
public record MapSheets(Sheet on, List<Sheet> beside, float selfX, float selfZ, float viewX, float viewZ, float across) {
	/** Map pixels across a map. */
	static final int SIDE = 128;

	public record Sheet(ItemStack stack, MapId id, MapItemSavedData data) {
		private float left(MapItemSavedData from) {
			return (float) (data.centerX - from.centerX) / (1 << data.scale);
		}

		private float top(MapItemSavedData from) {
			return (float) (data.centerZ - from.centerZ) / (1 << data.scale);
		}

		private boolean touches(Sheet other) {
			return Math.abs(left(other.data)) <= SIDE && Math.abs(top(other.data)) <= SIDE;
		}

		/** Blocks from this sheet's edge to a place outside it, or 0 on it. */
		private double beyond(double x, double z) {
			double half = SIDE / 2.0 * (1 << data.scale);
			return Math.max(0, Math.max(Math.abs(x - data.centerX), Math.abs(z - data.centerZ)) - half);
		}
	}

	public static MapSheets around(ServerPlayer player, Sheet slotted, float zoom) {
		List<Sheet> joined = joined(player, slotted);
		Sheet on = slotted;
		double nearest = slotted.beyond(player.getX(), player.getZ());
		for (Sheet sheet : joined) {
			double beyond = sheet.beyond(player.getX(), player.getZ());
			if (beyond < nearest) {
				nearest = beyond;
				on = sheet;
			}
		}

		float minX = 0, minZ = 0, maxX = SIDE, maxZ = SIDE;
		for (Sheet sheet : joined) {
			minX = Math.min(minX, sheet.left(on.data));
			minZ = Math.min(minZ, sheet.top(on.data));
			maxX = Math.max(maxX, sheet.left(on.data) + SIDE);
			maxZ = Math.max(maxZ, sheet.top(on.data) + SIDE);
		}
		int blocks = 1 << on.data.scale;
		float selfX = place(player.getX(), on.data.centerX, blocks), selfZ = place(player.getZ(), on.data.centerZ, blocks);
		float across = SIDE / zoom;
		List<Sheet> beside = new ArrayList<>(joined);
		beside.remove(on);
		return new MapSheets(on, beside, selfX, selfZ, from(selfX, across, minX, maxX), from(selfZ, across, minZ, maxZ), across);
	}

	/** A player's place along one axis, held on the sheet and in the half pixels a map marks places in. */
	private static float place(double at, int centre, int blocks) {
		return Math.clamp(Math.round((at - centre) / blocks * 2), -127, 127) / 2f + SIDE / 2f;
	}

	/**
	 * Where the view starts along one axis: with the player in the middle of it, or up against the end
	 * of the ground there is a map of. Ground that does not fill the view is drawn in its middle.
	 */
	static float from(float self, float across, float min, float max) {
		if (max - min <= across) return (min + max - across) / 2f;
		return Math.clamp(self - across / 2f, min, max - across);
	}

	/** The slotted map first, then every carried one that joins on to it. */
	private static List<Sheet> joined(ServerPlayer player, Sheet slotted) {
		List<Sheet> joined = new ArrayList<>(List.of(slotted));
		List<Sheet> carried = new ArrayList<>();
		// A map of another world has the player held at its edge, not walking about on it
		if (!slotted.data.dimension.equals(player.level().dimension())) return joined;
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.is(Items.FILLED_MAP)) continue;
			MapId id = stack.get(DataComponents.MAP_ID);
			if (id == null || id.equals(slotted.id) || carried.stream().anyMatch(other -> other.id.equals(id))) continue;
			MapItemSavedData data = MapItem.getSavedData(id, player.level());
			if (data == null || data.scale != slotted.data.scale || !data.dimension.equals(slotted.data.dimension)) continue;
			carried.add(new Sheet(stack, id, data));
		}
		for (int i = 0; i < joined.size() && !carried.isEmpty(); i++) {
			Sheet from = joined.get(i);
			carried.removeIf(sheet -> sheet.touches(from) && joined.add(sheet));
		}
		return joined;
	}

	/** The sheets beside this one that come into view, as {@code PROP_MAP_SHEETS} entries. */
	public String entries() {
		StringBuilder out = new StringBuilder();
		for (Sheet sheet : beside) {
			float left = sheet.left(on.data), top = sheet.top(on.data);
			if (left >= viewX + across || left + SIDE <= viewX || top >= viewZ + across || top + SIDE <= viewZ) continue;
			if (!out.isEmpty()) out.append(';');
			out.append(sheet.id.id()).append(',').append(left).append(',').append(top);
		}
		return out.toString();
	}

	public String view() {
		return viewX + "," + viewZ;
	}

	/** Whether a place is in view, in map pixels. */
	public boolean shows(double x, double z) {
		return x >= viewX && x <= viewX + across && z >= viewZ && z <= viewZ + across;
	}
}
