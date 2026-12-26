package justfatlard.map_plus_plus.integration;

import java.util.List;
import java.util.function.Predicate;
import justfatlard.map_plus_plus.Main;
import justfatlard.map_plus_plus.MapPlusPlusPlayerAccess;
import justfatlard.map_plus_plus.inventory.MapPlusPlusInventory;
import justfatlard.map_plus_plus.inventory.MapSlot;
import justfatlard.village_quests.api.LessonApi;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * A cartographer who teaches what a map and a needle are actually for.
 *
 * <p>Registered with Village Quests when that mod is present. Everything about
 * pacing an apprenticeship is its business; what is here is the trade -- and
 * the trade is mostly this mod's, so it belongs in this mod. The vanilla half
 * underneath it, what each kind of compass points at and why all three go
 * blank across a dimension line for three different reasons, is the part the
 * game explains least.
 *
 * <p>The last lesson gains a paragraph when {@code dead-heads} is installed,
 * because the two mods together change what a recovery compass is for: a death
 * there leaves a head holding your things rather than a pile on a despawn
 * timer, so the bearing stops being a race and becomes a walk. Neither mod can
 * say that on its own.
 *
 * <p>This class must only be touched behind a mod-loaded check. It refers to
 * Village Quests types directly, so loading it without that mod present throws.
 */
public final class VillageQuestsLessons {
	private VillageQuestsLessons() {}

	private static final boolean DEAD_HEADS = FabricLoader.getInstance().isModLoaded("dead-heads");
	private static final int BLANK_MAPS_AT_THE_END = 3;

	public static void register() {
		LessonApi.register(new LessonApi.Craft(
			"map-plus-plus:cartography",
			"cartographer",
			LessonApi.Policy.standard(),
			lessons(),
			new LessonApi.Openings(
				LessonApi.lines(
					"{former} has died, and I'm sorry. They were teaching you about maps, and I can teach you the rest. ",
					"I know {former} was teaching you about maps. I can carry on now that they've died. ",
					"You were {former}'s student. I'll start from where they stopped. "),
				LessonApi.lines(
					"I've got your next map lesson ready. Ask me for work when you have time.",
					"I can teach you something else about maps and compasses. Ask me for work when you're ready.",
					"There's another map lesson for you. Ask me for work whenever you like."),
				LessonApi.lines(
					"{former} has died. They were teaching you about maps, weren't they? I can teach you the rest if you ask "
						+ "me for work.",
					"I heard about {former}. I'm a cartographer too, so ask me for work if you want to finish your lessons."),
				LessonApi.lines(
					"You know where to keep a map! Most people still carry theirs in their hand.",
					"I hear you know all about compasses now. You'll never get lost.",
					"{mentor} taught you about maps, didn't they? They're a good teacher.")),
			new LessonApi.Hooks() {
				/**
				 * A cartographer's lessons are examinations, not purchases. The
				 * first thing taught is where to keep the map; confiscating it
				 * at the counter would undo the lesson and take the minimap
				 * with it.
				 */
				@Override
				public boolean takesTheWork() {
					return false;
				}

				/**
				 * The dedicated slots are a container of their own, so a map
				 * equipped exactly as lesson one instructs is not in the main
				 * inventory. Without this the better student is the one who
				 * fails.
				 */
				@Override
				public boolean holdsElsewhere(ServerPlayer player, Predicate<ItemStack> wanted) {
					if (!(player instanceof MapPlusPlusPlayerAccess access)) return false;

					MapPlusPlusInventory equipped = access.mapPlusPlus$getInventory();
					for (int slot = 0; slot < equipped.getContainerSize(); slot++) {
						ItemStack stack = equipped.getItem(slot);
						if (!stack.isEmpty() && wanted.test(stack)) return true;
					}
					return false;
				}

				/**
				 * The fifth lesson hands Mob Sight over rather than asking for it.
				 *
				 * <p>It used to want a compass that already carried the enchantment, back when Mob
				 * Sight was in no obtainment tag at all and the table would not offer it. The table
				 * does now; the cartographer still gives it, which is the better lesson: they are
				 * showing you a thing nobody would think to try.
				 */
				@Override
				public void onLesson(ServerPlayer player, ServerLevel world, int beat, LessonApi.Teacher teacher) {
					if (beat != MOB_SIGHT_LESSON) return;
					ItemStack book = mobSightBook(world);
					if (book != null) teacher.give(book);
				}

				@Override
				public void onGraduate(ServerPlayer player, ServerLevel world, LessonApi.Teacher teacher) {
					teacher.give(new ItemStack(Items.MAP, BLANK_MAPS_AT_THE_END));
					teacher.says("Here are 3 empty maps. Use them for the next places you find!");
					teacher.laterInTheVillage("I heard you finished all the map lessons. Well done!", 0);
				}
			}));
	}

	/** Which lesson puts the book on the counter; the lessons are counted from one. */
	private static final int MOB_SIGHT_LESSON = 5;

	/** Mob Sight on a book, for the cartographer to set down beside your compass. */
	private static ItemStack mobSightBook(ServerLevel world) {
		return world.registryAccess()
			.lookup(Registries.ENCHANTMENT)
			.flatMap(registry -> registry.get(Main.MOB_SIGHT))
			.map(enchantment -> {
				ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
				ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
				stored.set(enchantment, 1);
				book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
				return book;
			})
			.orElse(null);
	}

	/** Bound to a lodestone; a Block Magnet points the same way at no lodestone at all. */
	private static boolean isBoundCompass(ItemStack stack) {
		LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
		return tracker != null && tracker.tracked() && tracker.target().isPresent();
	}

	/**
	 * The dead-heads paragraph is folded into the last lesson's text rather
	 * than said as an extra line: held speech is capped at three per villager,
	 * and the graduation line takes the third slot.
	 */
	private static String wayBackClosing() {
		String base = "Now you know what every compass points at, so you can always find your way back.";
		if (!DEAD_HEADS) return base;

		return "When you die here, everything you were carrying goes into a head that stands where you died. For a while "
			+ "nobody else can open it, and after that anybody can. A recovery compass takes you straight to it, so go "
			+ "soon, but you don't have to run. "
			+ base;
	}

	private static List<LessonApi.Lesson> lessons() {
		return List.of(
			new LessonApi.Lesson(
				"Do you carry your map in your hand? There's a special slot for it, next to your armor. Show me a map you've "
					+ "made yourself. Use an empty map and walk around with it to fill it in.",
				"show {name} a map you made yourself",
				"Well done! You can keep it.",
				"Open your bag and put the map in the slot next to your chestplate, the one with a little map on it. Then "
					+ "you'll see it in the corner of your screen while you walk, and it keeps filling in.",
				"That leaves your hands free, and you get a space back in your hotbar.",
				Items.FILLED_MAP, stack -> stack.is(Items.FILLED_MAP) && MapSlot.isMap(stack), 6),

			new LessonApi.Lesson(
				"Now show me a map somebody else made, like a buried treasure map, a village map or an explorer map. I sell "
					+ "some of those, and you can find treasure maps in shipwrecks.",
				"show {name} a treasure, village or explorer map",
				"Well done! You can keep it.",
				"There are 16 different maps like this. They lead to buried treasure, woodland mansions, ocean monuments, "
					+ "mineshafts, ancient cities, villages and more.",
				"They all fit in the map slot too, so you can see where you are on them while you walk there.",
				Items.BURIED_TREASURE_MAP, stack -> MapSlot.isMap(stack) && !stack.is(Items.FILLED_MAP), 6),

			new LessonApi.Lesson(
				"Would you show me an ordinary compass? You make one from iron and redstone. Take your map out of its slot and "
					+ "put the compass in the one beside it, and see what happens.",
				"show {name} an ordinary compass",
				"Well done! You can keep it.",
				"If you have a compass in its slot and no map, you see a needle in the corner of your screen, and how many "
					+ "blocks away the place is. The needle turns as you turn.",
				"An ordinary compass points to the place where the world starts, not to your bed. It doesn't work in the "
					+ "Nether or the End, because that place isn't there.",
				Items.COMPASS, stack -> stack.is(Items.COMPASS) && !isBoundCompass(stack), 8),

			new LessonApi.Lesson(
				"You can make a compass point anywhere you like. Make a lodestone from 8 chiseled stone bricks and an iron "
					+ "ingot, and put it down at the place you want to find. Right-click it with a compass, then show "
					+ "me the compass.",
				"show {name} a compass that points to a lodestone",
				"Well done! You can keep it.",
				"That compass always points to your lodestone now. It won't go back to being an ordinary one, so make another "
					+ "if you need it.",
				"It only works in the same world as the lodestone. If your lodestone is up here, the compass shows nothing in "
					+ "the Nether. It isn't broken, and it works again when you come back.",
				Items.COMPASS, stack -> stack.is(Items.COMPASS) && isBoundCompass(stack), 8),

			new LessonApi.Lesson(
				"Did you know you can enchant a compass? Show me an ordinary one, and I'll give you a book to put on it.",
				"show {name} a compass",
				"Here's the book. You can keep your compass too.",
				"The book is Mob Sight. Put it on your compass with an anvil, and you'll see dots on your map for whatever is "
					+ "near you. Blue is villagers, red is monsters, green is animals, and orange is anything else.",
				"It works while the compass is in its slot, so you don't have to hold it. You can get Mob Sight from an "
					+ "enchanting table too, or buy the book from a librarian.",
				Items.COMPASS, stack -> stack.is(Items.COMPASS), 10),

			new LessonApi.Lesson(
				"This is the last lesson, and it takes a while. Would you show me a recovery compass? You make it from an "
					+ "ordinary compass and 8 echo shards. You find echo shards in chests in ancient cities, deep "
					+ "underground. Be careful of the warden there!",
				"show {name} a recovery compass",
				"Well done! You can keep it.",
				"A recovery compass points to the last place you died. It only works in the world you died in, so if you died "
					+ "in the Nether, you have to go back there to use it.",
				wayBackClosing(),
				Items.RECOVERY_COMPASS, stack -> stack.is(Items.RECOVERY_COMPASS), 14));
	}
}
