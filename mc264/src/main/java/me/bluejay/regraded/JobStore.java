package me.bluejay.regraded;

import me.bluejay.regraded.core.ElevationGrid;
import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.TinSurface;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Point list persistence, one folder per world, matching LevelHeaded.
 * Files live under <gameDir>/regraded/worlds/<worldId>/points.csv.
 * The elevation grid is the sibling .elev.bin of the CSV that was imported,
 * recorded in grid.txt so the same grid is used on rejoin.
 */
public final class JobStore {
    private static String worldId = "none";

    private JobStore() {}

    public static void setWorld(String id) {
        worldId = sanitize(id);
    }

    public static void enter(String id) {
        worldId = sanitize(id);
        Points.clear();
        load();
        loadGrid();
    }

    public static void leave() {
        save();
        Points.clear();
        TinSurface.setGrid(null);
        worldId = "none";
    }

    public static String worldId() {
        return worldId;
    }

    private static String sanitize(String id) {
        if (id == null || id.isBlank()) return "unknown";
        return id.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static Path dir() {
        return FabricLoader.getInstance().getGameDir()
                .resolve("regraded").resolve("worlds").resolve(worldId);
    }

    private static Path pointsFile() {
        return dir().resolve("points.csv");
    }

    private static Path bitsFile() {
        return dir().resolve("bits.bin");
    }

    private static Path gridRecord() {
        return dir().resolve("grid.txt");
    }

    public static void load() {
        try { BitColumns.load(bitsFile()); } catch (Exception ignored) {}
        if ("none".equals(worldId)) return;
        try {
            Path points = pointsFile();
            if (Files.exists(points)) {
                Points.list().importCsv(Files.readString(points, StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // start empty
        }
    }

    /**
     * Called after a CSV import. Looks for a sibling .elev.bin with the
     * same base name and records it for this world.
     */
    public static void useGridFor(Path csv) {
        if (csv == null || "none".equals(worldId)) return;
        String name = csv.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        Path source = csv.resolveSibling(base + ".elev.bin");
        try {
            Files.createDirectories(dir());
            if (Files.isRegularFile(source)) {
                // Copy the bin into the world folder so each world owns its own copy.
                Path local = dir().resolve(base + ".elev.bin");
                Files.copy(source, local, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                try { BitColumns.save(bitsFile()); } catch (Exception ignored) {}
                Files.writeString(gridRecord(), local.getFileName().toString(), StandardCharsets.UTF_8);
                TinSurface.setGrid(ElevationGrid.load(local));
            } else {
                Files.deleteIfExists(gridRecord());
                TinSurface.setGrid(null);
            }
        } catch (IOException ignored) {
            TinSurface.setGrid(null);
        }
    }

    /** Load the grid recorded for this world, if any. Looks only inside the world folder. */
    private static void loadGrid() {
        TinSurface.setGrid(null);
        if ("none".equals(worldId)) return;
        Path record = gridRecord();
        if (!Files.isRegularFile(record)) return;
        try {
            String text = Files.readString(record, StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) return;
            // Prefer the world-local copy. Fall back to an absolute path from older records.
            Path bin = dir().resolve(text);
            if (!Files.isRegularFile(bin)) {
                bin = Path.of(text);
            }
            if (Files.isRegularFile(bin)) {
                TinSurface.setGrid(ElevationGrid.load(bin));
            }
        } catch (IOException ignored) {
            // no grid
        }
    }

    public static void save() {
        try { BitColumns.save(bitsFile()); } catch (Exception ignored) {}
        if ("none".equals(worldId)) return;
        try {
            Files.createDirectories(dir());
            Files.writeString(pointsFile(), Points.list().toCsv(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // keep the in-memory state
        }
    }
}
