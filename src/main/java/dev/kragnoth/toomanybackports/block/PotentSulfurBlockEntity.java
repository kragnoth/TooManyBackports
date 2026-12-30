package dev.kragnoth.toomanybackports.block;

import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.particle.GeyserParticleOptions;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/** Gas and geysers. "Outlet" is the open block on top of the water, where both come out. */
public class PotentSulfurBlockEntity extends BlockEntity {
    public static final float GAS_RANGE = 3.0F;
    private static final int MAX_WATER = 4;
    private static final int FORCE_PER_WATER = 6;
    /** Every geyser keeps its own rhythm, fixed by the world seed and where it is. The same salt gives the rhythm of 26.4. */
    private static final long RHYTHM_SALT = -904011478L;
    private static final Predicate<Entity> AFFECTED = EntitySelector.NO_SPECTATORS.and(EntitySelector.ENTITY_STILL_ALIVE);

    /** In seconds. */
    private int countdown = -1;
    private long eruptionStart = -1L;

    public PotentSulfurBlockEntity(BlockPos pos, BlockState state) {
        super(SulfurContent.POTENT_SULFUR_ENTITY.get(), pos, state);
    }

    void resetCountdown() {
        countdown = -1;
    }

    void eruptionStarted(long time) {
        eruptionStart = time;
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (eruptionStart == -1L) {
            eruptionStart = level.getGameTime();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("countdown", countdown);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        input.getInt("countdown").ifPresent(value -> countdown = value);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, PotentSulfurBlockEntity entity) {
        GeyserState geyser = state.getValue(PotentSulfurBlock.STATE);
        boolean second = level.getGameTime() % 20L == 0L;
        boolean gas = !geyser.isErupting() && level.getGameTime() % 10L == 0L;
        BlockPos outlet = second || gas || geyser.isErupting() ? findOutlet(level, pos) : null;
        if (outlet == null) {
            return;
        }
        if (geyser.isErupting()) {
            launch(level, pos, outlet);
        }
        if (second && (geyser == GeyserState.DORMANT || geyser == GeyserState.ERUPTING)) {
            entity.countDown((ServerLevel) level, pos, state, waterAbove(pos, outlet));
        }
        if (gas) {
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(outlet).inflate(2.5, 0.0, 2.5), AFFECTED)) {
                if (gasReaches(level, outlet, victim.getEyePosition())) {
                    victim.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0, true, true));
                }
            }
        }
    }

    static void clientTick(Level level, BlockPos pos, BlockState state, PotentSulfurBlockEntity entity) {
        GeyserState geyser = state.getValue(PotentSulfurBlock.STATE);
        if (!geyser.isErupting()) {
            if (level.getGameTime() % 20L == 0L && findOutlet(level, pos) instanceof BlockPos outlet) {
                Vec3 center = Vec3.atCenterOf(outlet);
                level.addParticle(SulfurContent.NOXIOUS_GAS_CLOUD.get(), center.x, center.y, center.z, 0.0, 0.0, 0.0);
            }
            return;
        }
        BlockPos outlet = findOutlet(level, pos);
        if (outlet == null) {
            return;
        }
        long time = level.getGameTime() - entity.eruptionStart;
        if (time % 20L == 0L) {
            level.addParticle(new GeyserParticleOptions(SulfurContent.GEYSER.get(), waterAbove(pos, outlet)), outlet.getX() + 0.5, outlet.getY(),
                outlet.getZ() + 0.5, 0.0, 0.0, 0.0);
        }
        if (time % 40L == 0L) {
            SoundEvent sound = (geyser == GeyserState.CONTINUOUS ? SulfurContent.CONTINUOUS_ACTIVE : SulfurContent.ERUPTION_ACTIVE).get();
            level.playLocalSound(outlet.getX() + 0.5, outlet.getY() + 0.5, outlet.getZ() + 0.5, sound, SoundSource.BLOCKS, 1.0F, 1.0F, false);
        }
        // Players move on their own client, so it has to push them too.
        launch(level, pos, outlet);
    }

    private void countDown(ServerLevel level, BlockPos pos, BlockState state, int water) {
        boolean dormant = state.getValue(PotentSulfurBlock.STATE) == GeyserState.DORMANT;
        if (countdown <= 0) {
            RandomSource rhythm = new XoroshiroRandomSource(level.getSeed() ^ RHYTHM_SALT).forkPositional().at(pos);
            if (dormant) {
                countdown = 10 * (water - 1) + rhythm.nextIntBetweenInclusive(15, 30);
            } else {
                rhythm.nextInt();
                countdown = water - 1 + rhythm.nextIntBetweenInclusive(1, 2);
            }
        }
        if (countdown > 0) {
            countdown--;
        }
        if (countdown == 0) {
            level.setBlockAndUpdate(pos, state.setValue(PotentSulfurBlock.STATE, dormant ? GeyserState.ERUPTING : GeyserState.DORMANT));
            if (!dormant) {
                level.gameEvent(GameEvent.BLOCK_DEACTIVATE, pos, GameEvent.Context.of(state));
            }
        }
    }

    private static void launch(Level level, BlockPos pos, BlockPos outlet) {
        int water = waterAbove(pos, outlet);
        AABB column = new AABB(pos.above()).expandTowards(0.0, openBlocksAbove(level, pos, FORCE_PER_WATER * water) - 1, 0.0);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, column, AFFECTED)) {
            entity.checkFallDistanceAccumulation();
            if (entity.canSimulateMovement() && !(entity instanceof Player player && player.getAbilities().flying) && !entity.isPassenger()
                && !entity.is(SulfurContent.NOT_AFFECTED_BY_GEYSERS) && entity.getDeltaMovement().y < 0.3F + water * 0.1) {
                entity.addDeltaMovement(new Vec3(0.0, 0.2F, 0.0));
            }
        }
    }

    private static int waterAbove(BlockPos pos, BlockPos outlet) {
        return outlet.getY() - pos.getY() - 1;
    }

    private static int openBlocksAbove(Level level, BlockPos pos, int limit) {
        CollisionContext context = CollisionContext.withPosition(null, pos.getY());
        for (int i = 0; i < limit; i++) {
            BlockPos above = pos.above(i + 1);
            if (!isOpen(level.getBlockState(above), level, above, context)) {
                return i;
            }
        }
        return limit;
    }

    private static boolean isOpen(BlockState state, Level level, BlockPos pos, CollisionContext context) {
        return state.isAir() || state.is(Blocks.WATER) || state.getCollisionShape(level, pos, context).isEmpty();
    }

    /** Goes up through at most four blocks of still water. Null if something blocks the way or the water is deeper. */
    private static @Nullable BlockPos findOutlet(Level level, BlockPos pos) {
        CollisionContext context = CollisionContext.withPosition(null, pos.getY());
        for (int i = 1; i <= MAX_WATER + 1; i++) {
            BlockPos above = pos.above(i);
            BlockState state = level.getBlockState(above);
            boolean open = isOpen(state, level, above, context);
            if (!open || !state.getFluidState().isSourceOfType(Fluids.WATER)) {
                return open ? above : null;
            }
        }
        return null;
    }

    /** Gas stays close to the outlet and on top of still water, and doesn't go through walls. */
    public static boolean gasReaches(Level level, BlockPos outlet, Vec3 target) {
        BlockPos block = BlockPos.containing(target);
        if (!isOpen(level.getBlockState(block), level, block, CollisionContext.withPosition(null, block.getY() - 1))
            || target.distanceToSqr(Vec3.atCenterOf(outlet)) > GAS_RANGE * GAS_RANGE) {
            return false;
        }
        Vec3 below = target.with(Direction.Axis.Y, target.y - 1.0);
        return level.getFluidState(BlockPos.containing(below)).isSourceOfType(Fluids.WATER)
            && level.clip(new ClipContext(Vec3.atCenterOf(outlet.below()), below, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                CollisionContext.empty())).getType() != HitResult.Type.BLOCK;
    }
}
