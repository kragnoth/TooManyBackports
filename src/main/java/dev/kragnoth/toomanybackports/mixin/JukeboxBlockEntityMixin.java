package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves on to the playlist's next disc when a song ends, and remembers the place in the playlist. */
@Mixin(JukeboxBlockEntity.class)
abstract class JukeboxBlockEntityMixin implements JukeboxPlaylist.Position {
    @Unique
    private int toomanybackports$position = -1;

    @Override
    public int toomanybackports$playlistPosition() {
        return toomanybackports$position;
    }

    @Override
    public void toomanybackports$setPlaylistPosition(int slot) {
        toomanybackports$position = slot;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private static void toomanybackports$playNext(Level level, BlockPos pos, BlockState state, JukeboxBlockEntity jukebox, CallbackInfo info) {
        JukeboxPlaylist.tick(level, pos, state, jukebox);
    }

    /** Ejects above the chest instead of inside it. */
    @WrapOperation(method = "popOutTheItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;offsetRandomXZ(Lnet/minecraft/util/RandomSource;F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 toomanybackports$ejectAboveChest(Vec3 position, RandomSource random, float spread, Operation<Vec3> original) {
        JukeboxBlockEntity jukebox = (JukeboxBlockEntity) (Object) this;
        return JukeboxPlaylist.hasPlaylist(jukebox.getLevel(), jukebox.getBlockPos())
            ? Vec3.atBottomCenterOf(jukebox.getBlockPos()).add(0.0, 2.2, 0.0)
            : original.call(position, random, spread);
    }

    // The name 26.4 uses, so worlds keep their place when they move there.
    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void toomanybackports$save(ValueOutput output, CallbackInfo info) {
        if (toomanybackports$position >= 0) {
            output.putInt("playlist_position", toomanybackports$position);
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void toomanybackports$load(ValueInput input, CallbackInfo info) {
        toomanybackports$position = input.getIntOr("playlist_position", -1);
    }
}
