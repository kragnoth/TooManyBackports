package dev.kragnoth.toomanybackports.item;

import com.mojang.serialization.Codec;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/** On a bucket: the block inside the Sulfur Cube inside the bucket. */
public record SulfurCubeContent(ItemStackTemplate block) implements TooltipProvider {
    public static final Codec<SulfurCubeContent> CODEC = ItemStackTemplate.CODEC.xmap(SulfurCubeContent::new, SulfurCubeContent::block);
    public static final StreamCodec<RegistryFriendlyByteBuf, SulfurCubeContent> STREAM_CODEC =
        ItemStackTemplate.STREAM_CODEC.map(SulfurCubeContent::new, SulfurCubeContent::block);

    @Override
    public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
        lines.accept(Component.translatable("entity.toomanybackports.sulfur_cube.content", block.create().getHoverName())
            .withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
    }
}
