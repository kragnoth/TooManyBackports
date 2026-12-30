package dev.kragnoth.toomanybackports;

/** Something that ticks and can tell whether its next tick would do nothing at all. Added to sculk and what ticks it by the mixins. */
public interface IdleTicker {
    boolean toomanybackports$isIdle();
}
