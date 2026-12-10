package justfatlard.map_plus_plus;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The sounds the server has just sent, kept a moment so the radar can show where they came from.
 *
 * <p>Only what the server itself sends is here: a sound a client makes up for its own ambience never
 * reaches the server, so every mark on a radar is something that really made a noise. Each level keeps
 * the last {@link #KEPT} in a ring, overwritten as new ones come, and nothing is kept at all while
 * nobody has a radar up.
 */
public final class SoundMarks {
	private SoundMarks() {}

	/** How long a mark stays on the radar, in ticks. */
	public static final int LASTS_TICKS = 40;
	/** The most sounds one level keeps; a ring, so the oldest goes first. */
	private static final int KEPT = 128;
	/** The most marks one radar draws at once. */
	private static final int MOST = 10;
	/** Two sounds of one kind this close together are one mark: a zombie's footsteps, not a trail of them. */
	private static final double SAME_SPOT = 2.5;

	/** What was heard, where and when, and the player who made it, who has no need to be told. */
	public record Heard(double x, double y, double z, SoundSource source, int tick, int causedBy, float reach) {}

	private static final class Ring {
		final Heard[] heard = new Heard[KEPT];
		int next;

		void add(Heard sound) {
			heard[next] = sound;
			next = (next + 1) % KEPT;
		}
	}

	private static final Map<ResourceKey<Level>, Ring> rings = new HashMap<>();

	/** Called for every sound a level sends. Cheap when nobody is watching a radar, which is most of the time. */
	public static void sent(ServerLevel level, Entity except, double x, double y, double z,
	                        Holder<SoundEvent> sound, SoundSource source, float volume) {
		if (colourOf(source) == 0) return;
		if (!MapEquipHandler.anyRadar()) return;
		// Only the server's own thread: the ring is not shared, and a sound sent from elsewhere is rare.
		if (!level.getServer().isSameThread()) return;
		float reach = sound.value().getRange(volume);
		int causedBy = except instanceof Player player ? player.getId() : -1;
		rings.computeIfAbsent(level.dimension(), k -> new Ring())
			.add(new Heard(x, y, z, source, level.getServer().getTickCount(), causedBy, reach));
	}

	/** The colour a sound of this kind has on the radar, or 0 for one the radar leaves out. */
	public static int colourOf(SoundSource source) {
		return switch (source) {
			case HOSTILE -> 0xFFFF3333;
			case NEUTRAL -> 0xFF33FF33;
			case PLAYERS -> 0xFF3399FF;
			case BLOCKS -> 0xFFFFDD33;
			default -> 0;
		};
	}

	/**
	 * What this player could have heard within {@code range} blocks across and {@code height} up or
	 * down, newest first, leaving out their own: a sound as loud as it was, from where they stand now.
	 * One mark for each spot, and no more than {@link #MOST}.
	 */
	public static List<Heard> heardBy(ServerPlayer player, int range, int height) {
		Ring ring = rings.get(player.level().dimension());
		if (ring == null) return List.of();
		int now = player.level().getServer().getTickCount();
		double px = player.getX(), py = player.getY(), pz = player.getZ();
		List<Heard> out = new ArrayList<>();
		for (int i = 1; i <= KEPT && out.size() < MOST; i++) {
			Heard sound = ring.heard[Math.floorMod(ring.next - i, KEPT)];
			if (sound == null) break;
			int age = now - sound.tick();
			// The ring is newest first going back, so the first one too old ends the look.
			if (age >= LASTS_TICKS || age < 0) break;
			if (sound.causedBy() == player.getId()) continue;
			double dx = sound.x() - px, dy = sound.y() - py, dz = sound.z() - pz;
			if (dx * dx + dz * dz > (double) range * range || Math.abs(dy) > height) continue;
			if (dx * dx + dy * dy + dz * dz > (double) sound.reach() * sound.reach()) continue;
			if (sameSpot(out, sound)) continue;
			out.add(sound);
		}
		return out;
	}

	private static boolean sameSpot(List<Heard> kept, Heard sound) {
		for (Heard other : kept) {
			if (other.source() != sound.source()) continue;
			double dx = other.x() - sound.x(), dy = other.y() - sound.y(), dz = other.z() - sound.z();
			if (dx * dx + dy * dy + dz * dz < SAME_SPOT * SAME_SPOT) return true;
		}
		return false;
	}

	/** A new world is a new server in singleplayer: last world's sounds are not this one's. */
	public static void forgetAll() {
		rings.clear();
	}
}
