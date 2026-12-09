package monster.east.matchaff.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ShapelessRecipe.class)
public abstract class MinecartUncraftingMixin implements CraftingRecipe {
	@Override
	public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
		NonNullList<ItemStack> remaining = CraftingRecipe.defaultCraftingReminder(input);
		if (input.ingredientCount() != 1) return remaining;
		ItemStack result = ((ShapelessRecipe) (Object) this).assemble(input);
		for (int i = 0; i < input.size(); i++) {
			ItemStack item = input.getItem(i);
			if (item.is(Items.CHEST_MINECART) && result.is(Items.CHEST)
					|| item.is(Items.FURNACE_MINECART) && result.is(Items.FURNACE)
					|| item.is(Items.HOPPER_MINECART) && result.is(Items.HOPPER)
					|| item.is(Items.TNT_MINECART) && result.is(Items.TNT)) {
				remaining.set(i, new ItemStack(Items.MINECART));
				break;
			}
		}
		return remaining;
	}
}
