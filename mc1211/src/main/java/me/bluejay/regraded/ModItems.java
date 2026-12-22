package me.bluejay.regraded;

import me.bluejay.regraded.item.ShimmerItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * ReGraded tools. Models parent to vanilla items.
 * Right-click behavior is wired in ItemHandlers.
 */
public final class ModItems {

    public static final Item REGRADE_TOOL_3X3 = register("regrade_tool_3x3",
            new Item(new Item.Settings().maxCount(1)));
    public static final Item REGRADE_TOOL = register("regrade_tool",
            new Item(new Item.Settings().maxCount(1)));

    public static final Item REGRADE_CHUNK = register("regrade_chunk",
            new Item(new Item.Settings().maxCount(1)));

    /** Queues the targeted chunk and the eight surrounding chunks. */
    public static final Item REGRADE_AREA = register("regrade_area",
            new Item(new Item.Settings().maxCount(1)));

    /** Queues the TIN triangle under the raycast. Bits outside the edges are skipped. */
    public static final Item REGRADE_SURFACE = register("regrade_surface",
            new Item(new Item.Settings().maxCount(1)));

    /** Queues only the columns in the targeted chunk that intersect the TIN. */
    public static final Item REGRADE_CHUNK_SURFACES = register("regrade_chunk_surfaces",
            new ShimmerItem(new Item.Settings().maxCount(1)));

    public static final Item REMOVE_TOOL = register("remove_tool",
            new Item(new Item.Settings().maxCount(1)));

    public static final Item REMOVE_CHUNK = register("remove_chunk",
            new Item(new Item.Settings().maxCount(1)));

    public static final Item ADD_NODE = register("add_node",
            new Item(new Item.Settings().maxCount(1)));

    /** Adds a node at the player's position, matching LevelHeaded's rod. */
    public static final Item ADD_NODE_PLAYER = register("add_node_player",
            new Item(new Item.Settings().maxCount(1)));

    public static final Item DELETE_NODE = register("delete_node",
            new Item(new Item.Settings().maxCount(1)));

    public static final Item HUB = register("hub",
            new Item(new Item.Settings().maxCount(1)));

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(ReGraded.MOD_ID, name), item);
    }

    public static void register() {
        // Static fields force registration on class load.
        ReGraded.LOGGER.info("ReGraded items registered");
    }
}
