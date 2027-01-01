package me.bluejay.regraded.block;

import me.bluejay.regraded.ReGradedMod;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class ModBlocks {
    public static final Block BIT_BLOCK = Registry.register(
            BuiltInRegistries.BLOCK,
            ReGradedMod.id("bit_block"),
            new BitBlock(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, ReGradedMod.id("bit_block")))
                    .mapColor(MapColor.STONE)
                    .strength(1.5f)
                    .noOcclusion()));

    public static final BlockEntityType<BitBlockEntity> BIT_BLOCK_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            ReGradedMod.id("bit_block"),
            FabricBlockEntityTypeBuilder.create(BitBlockEntity::new, BIT_BLOCK).build());

    private ModBlocks() {}

    public static void register() {
        // force class load
    }
}
