package me.bluejay.regraded;

import me.bluejay.regraded.core.ElevationGrid;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.TinSurface;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Point list persistence, one folder per world, matching LevelHeaded.
 * Files live under <gameDir>/regraded/worlds/<worldId>/points.csv.
 * The first .elev.bin found under <gameDir>/regraded/ is loaded as the
 * optional ElevationGrid.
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

    private static Path regradedRoot() {
        return FabricLoader.getInstance().getGameDir().resolve("regraded");
    }

    public static void load() {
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

    /** Load the first .elev.bin under <gameDir>/regraded/ (any depth). */
    private static void loadGrid() {
        TinSurface.setGrid(null);
        Path root = regradedRoot();
        if (!Files.isDirectory(root)) return;
        try {
            Path found = findElev(root);
            if (found != null) {
                TinSurface.setGrid(ElevationGrid.load(found));
            }
        } catch (IOException ignored) {
            // no grid
        }
    }

    private static Path findElev(Path dir) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path p : stream) {
                if (Files.isDirectory(p)) {
                    Path nested = findElev(p);
                    if (nested != null) return nested;
                } else if (p.getFileName().toString().endsWith(".elev.bin")) {
                    return p;
                }
            }
        }
        return null;
    }

    public static void save() {
        if ("none".equals(worldId)) return;
        try {
            Files.createDirectories(dir());
            Files.writeString(pointsFile(), Points.list().toCsv(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // keep the in-memory state
        }
    }
}
