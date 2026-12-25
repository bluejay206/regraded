package me.bluejay.regraded;

import me.bluejay.regraded.item.ShimmerItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ReGraded tools. Models parent to vanilla items.
 * Right-click behavior is wired in ReGradedClient (client) and ItemHandlers (server).
 */
public final class ModItems {

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(ReGradedMod.MOD_ID);

    public static final DeferredItem<Item> REGRADE_TOOL_3X3 = ITEMS.registerItem("regrade_tool_3x3",
            Item::new, props -> props.stacksTo(1));
    public static final DeferredItem<Item> REGRADE_TOOL = ITEMS.registerItem("regrade_tool",
            Item::new, props -> props.stacksTo(1));

    public static final DeferredItem<Item> REGRADE_CHUNK = ITEMS.registerItem("regrade_chunk",
            Item::new, props -> props.stacksTo(1));

    /** Queues the targeted chunk and the eight surrounding chunks. */
    public static final DeferredItem<Item> REGRADE_AREA = ITEMS.registerItem("regrade_area",
            Item::new, props -> props.stacksTo(1));

    /** Queues the TIN triangle under the raycast. Bits outside the edges are skipped. */
    public static final DeferredItem<Item> REGRADE_SURFACE = ITEMS.registerItem("regrade_surface",
            Item::new, props -> props.stacksTo(1));

    /** Queues only the columns in the targeted chunk that intersect the TIN. */
    public static final DeferredItem<ShimmerItem> REGRADE_CHUNK_SURFACES = ITEMS.registerItem("regrade_chunk_surfaces",
            ShimmerItem::new, props -> props.stacksTo(1));

    public static final DeferredItem<Item> REMOVE_TOOL = ITEMS.registerItem("remove_tool",
            Item::new, props -> props.stacksTo(1));

    public static final DeferredItem<Item> REMOVE_CHUNK = ITEMS.registerItem("remove_chunk",
            Item::new, props -> props.stacksTo(1));

    public static final DeferredItem<Item> ADD_NODE = ITEMS.registerItem("add_node",
            Item::new, props -> props.stacksTo(1));

    /** Adds a node at the player's position, matching LevelHeaded's rod. */
    public static final DeferredItem<Item> ADD_NODE_PLAYER = ITEMS.registerItem("add_node_player",
            Item::new, props -> props.stacksTo(1));

    public static final DeferredItem<Item> DELETE_NODE = ITEMS.registerItem("delete_node",
            Item::new, props -> props.stacksTo(1));

    public static final DeferredItem<Item> HUB = ITEMS.registerItem("hub",
            Item::new, props -> props.stacksTo(1));

    private ModItems() {}
}
