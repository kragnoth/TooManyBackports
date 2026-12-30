package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.Camps;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureEntityInfo;
import org.jspecify.annotations.Nullable;

/** Builds structures without what the config has off: vanilla blocks where one comes close, otherwise nothing. */
public class SwitchedOffPartsProcessor extends StructureProcessor {
    public static final MapCodec<SwitchedOffPartsProcessor> CODEC = MapCodec.unit(SwitchedOffPartsProcessor::new);

    private static final Map<String, Block> REPLACEMENTS = Map.of(
        "white_wool_stairs", Blocks.WHITE_WOOL,
        "poplar_log", Blocks.OAK_LOG,
        "poplar_fence", Blocks.OAK_FENCE,
        "poplar_sapling", Blocks.OAK_SAPLING,
        "red_poplar_leaves", Blocks.OAK_LEAVES,
        "orange_poplar_leaves", Blocks.OAK_LEAVES,
        "yellow_poplar_leaves", Blocks.OAK_LEAVES);

    @Override
    public @Nullable StructureBlockInfo process(LevelReader level, BlockPos position, BlockPos reference, StructureBlockInfo original,
        StructureBlockInfo info, StructurePlaceSettings settings, @Nullable StructureTemplate template) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(info.state().getBlock());
        if (!isOff(id)) {
            return info;
        }
        Block replacement = REPLACEMENTS.get(id.getPath());
        return replacement == null ? null : new StructureBlockInfo(info.pos(), replacement.withPropertiesOf(info.state()), info.nbt());
    }

    @Override
    public @Nullable StructureEntityInfo processEntity(LevelReader level, BlockPos position, StructureEntityInfo original, StructureEntityInfo info,
        StructurePlaceSettings settings, StructureTemplate template) {
        Identifier id = info.nbt.read("id", Identifier.CODEC).orElse(null);
        return id != null && isOff(id) ? null : info;
    }

    private static boolean isOff(Identifier id) {
        return id.getNamespace().equals(TooManyBackports.MOD_ID) && !Feature.of(id).isEnabled();
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Camps.SWITCHED_OFF_PARTS.get();
    }
}
