package me.bluejay.regraded;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class ModTabs {

    public static final RegistryKey<ItemGroup> REGRADED_TAB_KEY =
            RegistryKey.of(RegistryKeys.ITEM_GROUP, Identifier.of(ReGraded.MOD_ID, "main"));

    public static final ItemGroup REGRADED_TAB = FabricItemGroup.builder()
            .icon(() -> new ItemStack(ModItems.HUB))
            .displayName(Text.literal("ReGraded"))
            .entries((displayContext, entries) -> {
                entries.add(ModItems.HUB);
                entries.add(ModItems.REGRADE_TOOL);
                entries.add(ModItems.REGRADE_TOOL_3X3);
                entries.add(ModItems.REGRADE_CHUNK);
                entries.add(ModItems.REGRADE_AREA);
                entries.add(ModItems.REGRADE_SURFACE);
                entries.add(ModItems.REGRADE_CHUNK_SURFACES);
                entries.add(ModItems.REMOVE_TOOL);
                entries.add(ModItems.REMOVE_CHUNK);
                entries.add(ModItems.ADD_NODE);
                entries.add(ModItems.ADD_NODE_PLAYER);
                entries.add(ModItems.DELETE_NODE);
            })
            .build();

    public static void register() {
        Registry.register(Registries.ITEM_GROUP, REGRADED_TAB_KEY, REGRADED_TAB);
        ReGraded.LOGGER.info("ReGraded creative tab registered");
    }
}
