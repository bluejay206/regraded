package me.bluejay.regraded.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Item that always renders the enchantment glint (shimmer). */
public final class ShimmerItem extends Item {
    public ShimmerItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
