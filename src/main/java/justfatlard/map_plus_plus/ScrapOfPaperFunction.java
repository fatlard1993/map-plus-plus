package justfatlard.map_plus_plus;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.List;
import java.util.Optional;

/**
 * An item modifier, {@code map-plus-plus:scrap_of_paper}: the item becomes a blank map with an X on the
 * nearest of {@code destination} that no map has pointed to yet, or nothing at all if there is none near.
 * The game's own {@code minecraft:exploration_map} wants to be told where it is made, which a barter does
 * not say: this asks whoever gives it.
 */
public final class ScrapOfPaperFunction extends LootItemConditionalFunction {
	public static final MapCodec<ScrapOfPaperFunction> CODEC = RecordCodecBuilder.mapCodec(instance -> commonFields(instance)
		.and(RegistryCodecs.holderSet(Registries.STRUCTURE).fieldOf("destination").forGetter(function -> function.destination))
		.apply(instance, ScrapOfPaperFunction::new));

	/** In the structures' own spacing, so about 2,500 blocks for the Nether's: a gold farm runs out of places, not the server of time. */
	private static final int SEARCH_RADIUS = 6;
	private static final byte ZOOM = 2;

	private final HolderSet<Structure> destination;

	private ScrapOfPaperFunction(Optional<Holder<LootItemCondition>> condition, HolderSet<Structure> destination) {
		super(condition);
		this.destination = destination;
	}

	@Override
	public MapCodec<ScrapOfPaperFunction> codec() {
		return CODEC;
	}

	@Override
	protected ItemStack run(ItemStack stack, LootContext context) {
		Entity giver = context.getOptional(LootContextParams.THIS_ENTITY);
		if (giver == null) return ItemStack.EMPTY;
		ServerLevel level = context.getLevel();
		BlockPos from = giver.blockPosition();
		// Never to where it was given
		StructureStart here = level.structureManager().getStructureAt(from, destination);
		if (here != null && here.canBeReferenced()) level.structureManager().addReference(here);
		BlockPos place = level.findNearestMapStructure(destination, from, SEARCH_RADIUS, true);
		if (place == null) return ItemStack.EMPTY;

		ItemStack scrap = new ItemStack(Items.FILLED_MAP);
		MapItem.applyNewSavedData(level, scrap, place.getX(), place.getZ(), ZOOM, true, true);
		MapItemSavedData.addTargetDecoration(scrap, place, "+", MapDecorationTypes.TARGET_X);
		scrap.set(DataComponents.ITEM_NAME, Component.translatableWithFallback("item.map-plus-plus.scrap_of_paper", "Scrap of Paper"));
		scrap.set(DataComponents.LORE, new ItemLore(List.of(Component.translatableWithFallback("item.map-plus-plus.scrap_of_paper.lore",
			"An X, and no word of what it marks").withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)))));
		return scrap;
	}

	@Override
	protected void validateCustom(ValidationContext context) {}
}
