package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.kragnoth.toomanybackports.worldgen.BuiltinLookup;
import net.minecraft.core.Cloner;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySetBuilder;
import org.spongepowered.asm.mixin.Mixin;

/** Other mods build these lookups while playing: Hephaestus does when the creative inventory opens. */
@Mixin(RegistrySetBuilder.class)
abstract class RegistrySetBuilderMixin {
    @WrapMethod(method = "build")
    private HolderLookup.Provider toomanybackports$markBuild(RegistryAccess context, Operation<HolderLookup.Provider> original) {
        boolean before = BuiltinLookup.setBuilding(true);
        try {
            return original.call(context);
        } finally {
            BuiltinLookup.setBuilding(before);
        }
    }

    @WrapMethod(method = "buildPatch")
    private RegistrySetBuilder.PatchedRegistries toomanybackports$markPatch(RegistryAccess context, HolderLookup.Provider fallback,
        Cloner.Factory cloners, Operation<RegistrySetBuilder.PatchedRegistries> original) {
        boolean before = BuiltinLookup.setBuilding(true);
        try {
            return original.call(context, fallback, cloners);
        } finally {
            BuiltinLookup.setBuilding(before);
        }
    }
}
