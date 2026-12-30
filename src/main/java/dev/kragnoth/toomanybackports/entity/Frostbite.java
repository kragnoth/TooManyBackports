package dev.kragnoth.toomanybackports.entity;

import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.IceContent;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** A zombie of the cold. Its touch freezes, and with an ice ball in hand it throws them from a distance without running out. */
public class Frostbite extends Zombie implements RangedAttackMob {
    private static final double THROW_RANGE = 16.0;
    private static final double STARTS_THROWING_AT = 5.0;
    private static final double STOPS_THROWING_AT = 3.0;
    private static final float THROW_SPEED = 1.6F;
    private static final float ICE_BALL_CHANCE = 0.25F;
    private static final int TICKS_BETWEEN_HITS = 30;
    private static final int FREEZING_TICKS = 60;

    private boolean throwing;

    public Frostbite(EntityType<? extends Frostbite> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.POWDER_SNOW, 0.0F);
        setPathfindingMalus(PathType.ON_TOP_OF_POWDER_SNOW, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Zombie.createAttributes().add(Attributes.MAX_HEALTH, 24.0).add(Attributes.MOVEMENT_SPEED, 0.21F);
    }

    /** Under the open sky or below powder snow, or in the biomes where the cold reaches underground. */
    public static boolean canSpawn(EntityType<? extends Monster> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (!Feature.FROSTBITE.isEnabled() || !Monster.checkMonsterSpawnRules(type, level, reason, pos, random)) {
            return false;
        }
        if (EntitySpawnReason.isSpawner(reason) || level.getBiome(pos).is(IceContent.SPAWNS_COLD_VARIANTS_UNDERGROUND)) {
            return true;
        }
        BlockPos sky = pos;
        while (level.getBlockState(sky.above()).is(Blocks.POWDER_SNOW)) {
            sky = sky.above();
        }
        return level.canSeeSky(sky);
    }

    @Override
    protected void addBehaviourGoals() {
        goalSelector.addGoal(1, new ThrowGoal());
        goalSelector.addGoal(2, new HitGoal());
        goalSelector.addGoal(3, new RandomStrollGoal(this, 1.0));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers(ZombifiedPiglin.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true, false));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, false));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
        targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Turtle.class, 10, true, false, Turtle.BABY_ON_LAND_SELECTOR));
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        if (random.nextFloat() < ICE_BALL_CHANCE) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(IceContent.ICE_BALL_ITEM.get()));
        }
    }

    @Override
    public TagKey<Item> getPreferredWeaponType() {
        return IceContent.FROSTBITE_PREFERRED_WEAPONS;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hurt = super.doHurtTarget(level, target);
        if (hurt && target instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(IceContent.FREEZING, FREEZING_TICKS), this);
        }
        return hurt;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = getMainHandItem().is(IceContent.ICE_BALL_ITEM) ? getMainHandItem() : new ItemStack(IceContent.ICE_BALL_ITEM.get());
        IceBall ball = new IceBall(level, this, stack);
        double x = target.getX() - getX();
        double z = target.getZ() - getZ();
        double drop = Math.sqrt(x * x + z * z) * ball.getGravity() * 4.0;
        double y = target.getY(1.0 / 3.0) - ball.getY() + drop;
        Projectile.spawnProjectileUsingShoot(ball, level, stack, x, y, z, THROW_SPEED, 14 - level.getDifficulty().getId() * 4);
        playSound(IceContent.FROSTBITE_THROW.get(), 1.0F, IceContent.throwPitch(random));
        swing(InteractionHand.MAIN_HAND);
    }

    /** Throws from afar, and up close only at someone it can't walk to. */
    private boolean wantsToThrow() {
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || !getMainHandItem().is(IceContent.ICE_BALL_ITEM)) {
            return false;
        }
        double distance = distanceTo(target);
        if (distance > THROW_RANGE) {
            return false;
        }
        if (distance >= (throwing ? STOPS_THROWING_AT : STARTS_THROWING_AT)) {
            return true;
        }
        if (isWithinMeleeAttackRange(target)) {
            return false;
        }
        Path path = getNavigation().getPath() != null ? getNavigation().getPath() : getNavigation().createPath(target, 0);
        return path != null && path.getTarget().equals(target.blockPosition()) && !path.canReach();
    }

    /** Slower the farther away the target is. */
    private int ticksBetweenThrows(double distance) {
        Difficulty difficulty = level().getDifficulty();
        int shortest = difficulty == Difficulty.EASY ? 60 : difficulty == Difficulty.HARD ? 15 : 20;
        int longest = difficulty == Difficulty.EASY ? 60 : difficulty == Difficulty.HARD ? 30 : 40;
        return Mth.floor(Mth.lerp(distance / THROW_RANGE, shortest, longest));
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 slowdown) {
        if (!state.is(Blocks.POWDER_SNOW)) {
            super.makeStuckInBlock(state, slowdown);
        }
    }

    /** Water turns it into a zombie, see ZombieConversion. A Drowned would skip that step. */
    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return IceContent.FROSTBITE_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return IceContent.FROSTBITE_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return IceContent.FROSTBITE_DEATH.get();
    }

    @Override
    protected SoundEvent getStepSound() {
        return IceContent.FROSTBITE_STEP.get();
    }

    /** Keeps walking towards the target while it throws, unlike vanilla's RangedAttackGoal. */
    private class ThrowGoal extends Goal {
        private int ticksUntilThrow;

        ThrowGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return wantsToThrow();
        }

        @Override
        public void start() {
            throwing = true;
            ticksUntilThrow = -1;
            setAggressive(true);
        }

        @Override
        public void stop() {
            throwing = false;
            setAggressive(false);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getNavigation().moveTo(target, 1.0);
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distance = distanceTo(target);
            ticksUntilThrow--;
            if (ticksUntilThrow < 0) {
                ticksUntilThrow = ticksBetweenThrows(distance);
            } else if (ticksUntilThrow == 0 && getSensing().hasLineOfSight(target)) {
                performRangedAttack(target, 1.0F);
                ticksUntilThrow = ticksBetweenThrows(distance);
            }
        }
    }

    /** Hits less often than a zombie. The vanilla goal's pause is fixed. */
    private class HitGoal extends ZombieAttackGoal {
        private int ticksUntilHit;

        HitGoal() {
            super(Frostbite.this, 1.0, false);
        }

        @Override
        public void start() {
            super.start();
            ticksUntilHit = 0;
        }

        @Override
        public void tick() {
            ticksUntilHit = Math.max(ticksUntilHit - 1, 0);
            super.tick();
        }

        @Override
        protected void resetAttackCooldown() {
            ticksUntilHit = TICKS_BETWEEN_HITS;
        }

        @Override
        protected boolean isTimeToAttack() {
            return ticksUntilHit <= 0;
        }

        @Override
        protected int getTicksUntilNextAttack() {
            return ticksUntilHit;
        }

        @Override
        protected int getAttackInterval() {
            return TICKS_BETWEEN_HITS;
        }
    }
}
