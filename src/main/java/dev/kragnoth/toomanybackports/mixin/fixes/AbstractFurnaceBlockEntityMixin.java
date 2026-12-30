package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.Feature;
import java.util.Optional;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A furnace remembers recipes by name. If that name now belongs to a recipe of another kind, it has no experience to give. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class AbstractFurnaceBlockEntityMixin {
    @ModifyExpressionValue(method = "getRecipesToAwardAndPopExperience", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/crafting/RecipeManager;byKey(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"))
    private Optional<RecipeHolder<?>> toomanybackports$onlyCooking(Optional<RecipeHolder<?>> recipe) {
        return Feature.FURNACE_RECIPES.isEnabled() ? recipe.filter(holder -> holder.value() instanceof AbstractCookingRecipe) : recipe;
    }
}
