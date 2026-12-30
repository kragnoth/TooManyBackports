package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Turns the item into a map to a structure. Like 26.4's exploration_map it keeps the item it gets, while 26.1.2's only
 * takes empty maps. An item without a map_id afterwards means that nothing was found.
 */
public class ExplorerMapFunction extends LootItemConditionalFunction {
    private static final int RADIUS = 50;
    private static final byte ZOOM = 2;

    public static final MapCodec<ExplorerMapFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
        TagKey.codec(Registries.STRUCTURE).fieldOf("destination").forGetter(f -> f.destination),
        MapDecorationType.CODEC.fieldOf("decoration").forGetter(f -> f.decoration))).apply(i, ExplorerMapFunction::new));

    private final TagKey<Structure> destination;
    private final Holder<MapDecorationType> decoration;

    private ExplorerMapFunction(List<LootItemCondition> conditions, TagKey<Structure> destination, Holder<MapDecorationType> decoration) {
        super(conditions);
        this.destination = destination;
        this.decoration = decoration;
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        var level = context.getLevel();
        BlockPos target = StructureSearch.findUnmapped(level, destination, BlockPos.containing(context.getParameter(LootContextParams.ORIGIN)), RADIUS);
        if (target != null) {
            stack.set(DataComponents.MAP_ID, MapItem.create(level, target.getX(), target.getZ(), ZOOM, true, true).get(DataComponents.MAP_ID));
            MapItem.renderBiomePreviewMap(level, stack);
            MapItemSavedData.addTargetDecoration(stack, target, "+", decoration);
        }
        return stack;
    }

    @Override
    public Set<ContextKey<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN);
    }

    @Override
    public MapCodec<ExplorerMapFunction> codec() {
        return CODEC;
    }
}
