package justfatlard.map_plus_plus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LevelEvent;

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
	private static final int MOST = 5;
	/** Two sounds of one kind this close together are one mark: a zombie's footsteps, not a trail of them. */
	private static final double SAME_SPOT = 2.5;

	/** An explosion's ring: orange, between a hostile's red and a block's yellow, and drawn larger. */
	public static final int EXPLOSION = 0xFFFF8800;
	/** How far a block breaking, or another sound the server sends as a level event, carries. */
	private static final float LEVEL_EVENT_REACH = 16f;
	/** How far the server sends an explosion; the radar's own range is well inside it. */
	private static final float EXPLOSION_REACH = 64f;

	/**
	 * What was heard, where and when, in the colour of what made it, and the player who made it, who
	 * has no need to be told. A big one is an explosion.
	 */
	public record Heard(double x, double y, double z, int colour, boolean big, int tick, int causedBy, float reach) {}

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
		int colour = colourOf(source);
		if (colour == 0 || footstep(sound) || !worthKeeping(level)) return;
		keep(level, new Heard(x, y, z, colour, false, level.getServer().getTickCount(), causedBy(except), sound.value().getRange(volume)));
	}

	/**
	 * Called for every level event a level sends. Some of these are sounds the client plays for itself on
	 * being told, a block breaking above all, and those are marked like any other sound.
	 */
	public static void levelEvent(ServerLevel level, Entity except, int event, BlockPos pos) {
		int colour = colourOf(levelEventSource(event));
		if (colour == 0 || !worthKeeping(level)) return;
		keep(level, new Heard(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, colour, false,
			level.getServer().getTickCount(), causedBy(except), LEVEL_EVENT_REACH));
	}

	/** Called for every explosion; one set off by something silent makes no sound, and is not marked. */
	public static void exploded(ServerLevel level, Entity source, double x, double y, double z) {
		if (source != null && source.isSilent()) return;
		if (!worthKeeping(level)) return;
		keep(level, new Heard(x, y, z, EXPLOSION, true, level.getServer().getTickCount(), -1, EXPLOSION_REACH));
	}

	/**
	 * The sound a level event makes, by what the client plays for it, or null for one that is silent,
	 * quiet, music, or not worth a mark. A mob's are a mob's; the rest are the world's.
	 */
	private static SoundSource levelEventSource(int event) {
		return switch (event) {
			case LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK,
			     LevelEvent.SOUND_DISPENSER_DISPENSE, LevelEvent.SOUND_DISPENSER_FAIL,
			     LevelEvent.SOUND_EXTINGUISH_FIRE, LevelEvent.SOUND_ANVIL_BROKEN, LevelEvent.SOUND_ANVIL_USED,
			     LevelEvent.SOUND_ANVIL_LAND, LevelEvent.SOUND_CHORUS_GROW, LevelEvent.SOUND_CHORUS_DEATH,
			     LevelEvent.SOUND_BREWING_STAND_BREW, LevelEvent.SOUND_GRINDSTONE_USED,
			     LevelEvent.SOUND_SMITHING_TABLE_USED, LevelEvent.SOUND_POINTED_DRIPSTONE_LAND,
			     LevelEvent.SOUND_CRAFTER_CRAFT, LevelEvent.SOUND_CRAFTER_FAIL, LevelEvent.SOUND_ICICLE_LAND,
			     LevelEvent.SOUND_SULFUR_SPIKE_LAND, LevelEvent.SOUND_SPELL_POTION_SPLASH,
			     LevelEvent.SOUND_INSTANT_POTION_SPLASH, LevelEvent.PARTICLES_AND_SOUND_BRUSH_BLOCK_COMPLETE,
			     LevelEvent.END_PORTAL_FRAME_FILL, LevelEvent.REDSTONE_TORCH_BURNOUT,
			     LevelEvent.LAVA_FIZZ -> SoundSource.BLOCKS;
			case LevelEvent.SOUND_GHAST_WARNING, LevelEvent.SOUND_GHAST_FIREBALL, LevelEvent.SOUND_DRAGON_FIREBALL,
			     LevelEvent.SOUND_BLAZE_FIREBALL, LevelEvent.SOUND_ZOMBIE_WOODEN_DOOR,
			     LevelEvent.SOUND_ZOMBIE_IRON_DOOR, LevelEvent.SOUND_ZOMBIE_DOOR_CRASH,
			     LevelEvent.SOUND_WITHER_BLOCK_BREAK, LevelEvent.SOUND_WITHER_BOSS_SHOOT,
			     LevelEvent.SOUND_ZOMBIE_INFECTED, LevelEvent.SOUND_ZOMBIE_CONVERTED, LevelEvent.SOUND_PHANTOM_BITE,
			     LevelEvent.SOUND_ZOMBIE_TO_DROWNED, LevelEvent.SOUND_HUSK_TO_ZOMBIE,
			     LevelEvent.SOUND_SKELETON_TO_STRAY, LevelEvent.SOUND_ZOMBIE_TO_FROSTBITE,
			     LevelEvent.SOUND_FROSTBITE_TO_ZOMBIE, LevelEvent.SOUND_DROWNED_TO_ZOMBIE -> SoundSource.HOSTILE;
			default -> null;
		};
	}

	/** A creature's steps: what made them is a dot on the radar already, and a walking mob would ring at every one. */
	private static boolean footstep(Holder<SoundEvent> sound) {
		return sound.value().location().getPath().endsWith(".step");
	}

	private static boolean worthKeeping(ServerLevel level) {
		// Only the server's own thread: the ring is not shared, and a sound sent from elsewhere is rare.
		return MapEquipHandler.anyRadar() && level.getServer().isSameThread();
	}

	private static int causedBy(Entity except) {
		return except instanceof Player player ? player.getId() : -1;
	}

	private static void keep(ServerLevel level, Heard sound) {
		rings.computeIfAbsent(level.dimension(), k -> new Ring()).add(sound);
	}

	/** The colour a sound of this kind has on the radar, or 0 for one the radar leaves out. */
	public static int colourOf(SoundSource source) {
		if (source == null) return 0;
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
			if (other.colour() != sound.colour()) continue;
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
