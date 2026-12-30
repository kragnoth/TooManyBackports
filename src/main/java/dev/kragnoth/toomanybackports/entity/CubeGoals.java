package dev.kragnoth.toomanybackports.entity;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.function.Predicate;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** How a cube gets around: it hops in the direction it looks, and its goals only choose that direction. */
final class CubeGoals {
    private CubeGoals() {
    }

    static class Move extends MoveControl {
        private final SulfurCube cube;
        private float direction;
        private int jumpDelay;
        private boolean hurried;

        Move(SulfurCube cube) {
            super(cube);
            this.cube = cube;
            direction = cube.getYRot() * Mth.RAD_TO_DEG;
        }

        void face(float direction, boolean hurried) {
            this.direction = direction;
            this.hurried = hurried;
        }

        void go(double speed) {
            speedModifier = speed;
            operation = Operation.MOVE_TO;
        }

        @Override
        public void tick() {
            if (cube.hasBlock()) {
                return;
            }
            cube.setYRot(rotlerp(cube.getYRot(), direction, 90.0F));
            cube.yHeadRot = cube.getYRot();
            cube.yBodyRot = cube.getYRot();
            if (operation != Operation.MOVE_TO) {
                cube.setZza(0.0F);
                return;
            }
            operation = Operation.WAIT;
            cube.setSpeed((float) (speedModifier * cube.getAttributeValue(Attributes.MOVEMENT_SPEED)));
            if (!cube.onGround()) {
                return;
            }
            if (jumpDelay-- > 0) {
                cube.xxa = 0.0F;
                cube.zza = 0.0F;
                cube.setSpeed(0.0F);
                return;
            }
            jumpDelay = (10 + cube.getRandom().nextInt(20)) / (hurried ? 3 : 1);
            cube.getJumpControl().jump();
            cube.playJumpSound();
        }
    }

    /** With a block inside, a cube lines up with the block grid. */
    static class Look extends LookControl {
        private final SulfurCube cube;

        Look(SulfurCube cube) {
            super(cube);
            this.cube = cube;
        }

        @Override
        public void tick() {
            if (cube.hasBlock()) {
                cube.setYRot(Math.round(cube.getYRot() / 90.0F) * 90.0F);
                cube.setYHeadRot(cube.getYRot());
            } else {
                super.tick();
            }
        }
    }

    static class Swim extends Goal {
        private final SulfurCube cube;

        Swim(SulfurCube cube) {
            this.cube = cube;
            setFlags(EnumSet.of(Flag.JUMP, Flag.MOVE));
            cube.getNavigation().setCanFloat(true);
        }

        @Override
        public boolean canUse() {
            return cube.isInLiquid();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (cube.getRandom().nextFloat() < 0.8F) {
                cube.getJumpControl().jump();
            }
            cube.move().go(1.2);
        }
    }

    static class KeepHopping extends Goal {
        private final SulfurCube cube;

        KeepHopping(SulfurCube cube) {
            this.cube = cube;
            setFlags(EnumSet.of(Flag.JUMP, Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return !cube.isPassenger();
        }

        @Override
        public void tick() {
            cube.move().go(1.0);
        }
    }

    static class Wander extends Goal {
        private final SulfurCube cube;
        private float direction;
        private int timeLeft;

        Wander(SulfurCube cube) {
            this.cube = cube;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return cube.getTarget() == null && (cube.onGround() || cube.isInLiquid() || cube.hasEffect(MobEffects.LEVITATION));
        }

        @Override
        public void tick() {
            if (--timeLeft <= 0) {
                timeLeft = adjustedTickDelay(40 + cube.getRandom().nextInt(60));
                direction = cube.getRandom().nextInt(360);
            }
            cube.move().face(direction, false);
        }
    }

    static class Tempt extends TemptGoal {
        private final SulfurCube cube;

        Tempt(SulfurCube cube, Predicate<ItemStack> items) {
            super(cube, 1.0, items, false, 1.0);
            this.cube = cube;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        protected void stopNavigation() {
            cube.move().go(0.0);
        }

        @Override
        protected void navigateTowards(Player player) {
            cube.lookAt(player, 10.0F, 10.0F);
            cube.move().face(cube.getYRot(), true);
        }
    }

    static class FindBlock extends Goal {
        private static final double RANGE = 8.0;

        private final SulfurCube cube;
        private @Nullable ItemEntity item;

        FindBlock(SulfurCube cube) {
            this.cube = cube;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (cube.isBaby() || !cube.canPickUpBlocks()) {
                return false;
            }
            item = cube.level().getEntitiesOfClass(ItemEntity.class, cube.getBoundingBox().inflate(RANGE),
                    found -> found.isAlive() && !found.hasPickUpDelay() && SulfurCube.canSwallow(found.getItem()))
                .stream().min(Comparator.comparingDouble(cube::distanceToSqr)).orElse(null);
            return item != null;
        }

        @Override
        public void tick() {
            if (item != null) {
                cube.lookAt(item, 10.0F, 10.0F);
                cube.move().face(cube.getYRot(), true);
            }
        }
    }
}
