package justfatlard.map_plus_plus.mixin;

import justfatlard.map_plus_plus.ScrollMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A map copied in the crafting grid: what comes out is two copies, neither with an id of its own. */
@Mixin(TransmuteRecipe.class)
abstract class TransmuteRecipeMixin {
	@Inject(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"))
	private void mapPlusPlus$copied(CraftingInput input, CallbackInfoReturnable<ItemStack> cir) {
		ScrollMap.copied(cir.getReturnValue());
	}
}
