package dev.kragnoth.toomanybackports.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What a potent sulfur block is doing: nothing, giving off gas, or being a geyser that waits, erupts or never stops. */
public enum GeyserState implements StringRepresentable {
    DRY, WET, DORMANT, ERUPTING, CONTINUOUS;

    public boolean isErupting() {
        return this == ERUPTING || this == CONTINUOUS;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
