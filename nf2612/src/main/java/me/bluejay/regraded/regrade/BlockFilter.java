package me.bluejay.regraded.regrade;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.bluejay.regraded.ReGradedMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Block filter for regrade clearing.
 * ground_litter is cleared. tree_parts and tree_canopy are ignored
 * (not removed, not treated as blockers).
 * Tag files live in assets/regraded/filters/.
 */
public final class BlockFilter {
    private static final Set<Identifier> LITTER = new HashSet<>();
    private static final Set<Identifier> IGNORE = new HashSet<>();
    private static boolean loaded;

    private BlockFilter() {}

    public static boolean isLitter(BlockState state) {
        ensureLoaded();
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id != null && LITTER.contains(id);
    }

    public static boolean isIgnored(BlockState state) {
        ensureLoaded();
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id != null && IGNORE.contains(id);
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        load("ground_litter.json", LITTER);
        load("tree_parts.json", IGNORE);
        load("tree_canopy.json", IGNORE);
        ReGradedMod.LOGGER.info("BlockFilter loaded: {} litter, {} ignored", LITTER.size(), IGNORE.size());
    }

    private static void load(String name, Set<Identifier> into) {
        String path = "/assets/regraded/filters/" + name;
        try (InputStream in = BlockFilter.class.getResourceAsStream(path)) {
            if (in == null) {
                ReGradedMod.LOGGER.warn("BlockFilter missing {}", path);
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray values = root.getAsJsonArray("values");
            if (values == null) return;
            for (JsonElement el : values) {
                String id;
                if (el.isJsonPrimitive()) {
                    id = el.getAsString();
                } else if (el.isJsonObject()) {
                    id = el.getAsJsonObject().get("id").getAsString();
                } else {
                    continue;
                }
                into.add(Identifier.parse(id));
            }
        } catch (Exception e) {
            ReGradedMod.LOGGER.warn("BlockFilter failed to load {}: {}", name, e.getMessage());
        }
    }
}
