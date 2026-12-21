package me.bluejay.regraded.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Item that always renders the enchantment glint (shimmer). */
public final class ShimmerItem extends Item {
    public ShimmerItem(Settings settings) {
        super(settings);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return true;
    }
}
