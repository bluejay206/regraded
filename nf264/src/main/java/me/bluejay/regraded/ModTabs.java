package me.bluejay.regraded;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ReGradedMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> REGRADED_TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModItems.HUB.get()))
                    .title(Component.literal("ReGraded"))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.HUB.get());
                        output.accept(ModItems.REGRADE_TOOL.get());
                        output.accept(ModItems.REGRADE_TOOL_3X3.get());
                        output.accept(ModItems.REGRADE_CHUNK.get());
                        output.accept(ModItems.REGRADE_AREA.get());
                        output.accept(ModItems.REGRADE_SURFACE.get());
                        output.accept(ModItems.REGRADE_CHUNK_SURFACES.get());
                        output.accept(ModItems.REMOVE_TOOL.get());
                        output.accept(ModItems.REMOVE_CHUNK.get());
                        output.accept(ModItems.ADD_NODE.get());
                        output.accept(ModItems.ADD_NODE_PLAYER.get());
                        output.accept(ModItems.DELETE_NODE.get());
                    })
                    .build());

    private ModTabs() {}
}
