package me.bluejay.regraded.client.screen;

import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import me.bluejay.regraded.core.TinSurface;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Import and export the ReGraded point list as PNEZD CSV.
 * Path entry is in-game, confined to the regraded/ folder under the game dir.
 * Also copies points from LevelHeaded's PointLists.STORE when that mod is present.
 * On import, a sibling <name>.elev.bin is loaded as the elevation grid.
 */
public final class ImportExportScreen extends Screen {

    private static final long MAX_BYTES = 1_048_576L;

    private final Screen parent;
    private String status = "";

    public ImportExportScreen(Screen parent) {
        super(Text.literal("Import / Export"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (this.width - 200) / 2;
        int y = this.height / 2 - 50;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Import CSV"), b -> askPath(this::doImport))
                .dimensions(x, y, 200, 20)
                .build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Export points.csv"), b -> askPath(this::doExport))
                .dimensions(x, y + 26, 200, 20)
                .build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Import from LevelHeaded"), b -> importFromLevelHeaded())
                .dimensions(x, y + 52, 200, 20)
                .build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Back"), b -> this.client.setScreen(parent))
                .dimensions(x, y + 88, 200, 20)
                .build());
    }

    @Override
    public void render(net.minecraft.client.gui.DrawContext graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!status.isEmpty()) {
            graphics.drawText(this.textRenderer, status, this.width / 2 - 140, this.height - 48, 0xFFA0A0A0, false);
        }
    }

    private static Path root() {
        return MinecraftClient.getInstance().runDirectory.toPath()
                .resolve("regraded").toAbsolutePath().normalize();
    }

    private static Path confine(Path raw) throws IOException {
        Path abs = raw.toAbsolutePath().normalize();
        if (!abs.startsWith(root())) {
            throw new IOException("Path must stay under regraded/");
        }
        return abs;
    }

    private Path defaultPath() {
        return root().resolve("points.csv");
    }

    private void askPath(Consumer<Path> onChosen) {
        this.client.setScreen(new PathScreen(this, onChosen));
    }

    private void doImport(Path path) {
        try {
            Path safe = confine(path);
            if (!Files.isRegularFile(safe)) {
                status = "File not found: " + safe.getFileName();
                return;
            }
            if (Files.size(safe) > MAX_BYTES) {
                status = "File exceeds 1 MB";
                return;
            }
            String csv = Files.readString(safe, StandardCharsets.UTF_8);
            int n = Points.list().importCsv(csv);
            JobStore.save();
            JobStore.useGridFor(safe);
            String grid = TinSurface.grid() != null ? " + grid" : "";
            status = "Imported " + n + " points (total " + Points.size() + ")" + grid;
        } catch (Exception e) {
            status = "Import failed: " + e.getMessage();
        }
    }

    private void doExport(Path path) {
        try {
            Path target = confine(ensureCsv(path));
            Files.createDirectories(target.getParent());
            Files.writeString(target, Points.list().toCsv(), StandardCharsets.UTF_8);
            JobStore.save();
            status = "Exported " + Points.size() + " points to " + target.getFileName();
        } catch (Exception e) {
            status = "Export failed: " + e.getMessage();
        }
    }

    private Path ensureCsv(Path path) {
        String name = path.getFileName().toString();
        if (name.toLowerCase().endsWith(".csv")) return path;
        return path.resolveSibling(name + ".csv");
    }

    /**
     * Soft copy from LevelHeaded.PointLists.STORE. No hard dependency:
     * the class is loaded by name and the point fields are read by record accessors.
     */
    private void importFromLevelHeaded() {
        try {
            Class<?> lists = Class.forName("me.bluejay.levelheaded.PointLists");
            Object store = lists.getField("STORE").get(null);
            Object list = store.getClass().getMethod("list").invoke(store);
            int added = 0;
            for (Object cp : (Iterable<?>) list) {
                String id = (String) cp.getClass().getMethod("id").invoke(cp);
                double easting = (double) cp.getClass().getMethod("easting").invoke(cp);
                double northing = (double) cp.getClass().getMethod("northing").invoke(cp);
                double elevation = (double) cp.getClass().getMethod("elevation").invoke(cp);
                String desc = (String) cp.getClass().getMethod("description").invoke(cp);
                Points.list().add(new SurveyPoint(id, easting, northing, elevation, desc == null ? "" : desc));
                added++;
            }
            JobStore.save();
            status = "Copied " + added + " points from LevelHeaded";
        } catch (Throwable t) {
            status = "LevelHeaded is not loaded";
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** In-game path entry. Paste a full path or edit the default. */
    private static final class PathScreen extends Screen {
        private final ImportExportScreen parent;
        private final Consumer<Path> onChosen;
        private TextFieldWidget field;

        PathScreen(ImportExportScreen parent, Consumer<Path> onChosen) {
            super(Text.literal("CSV Path"));
            this.parent = parent;
            this.onChosen = onChosen;
            parent.status = "";
        }

        @Override
        protected void init() {
            int w = Math.min(360, this.width - 40);
            int x = (this.width - w) / 2;
            int y = this.height / 2 - 10;
            field = new TextFieldWidget(this.textRenderer, x, y, w, 20, Text.literal("Path"));
            field.setMaxLength(512);
            field.setText(parent.defaultPath().toString());
            this.addDrawableChild(field);
            this.setInitialFocus(field);

            this.addDrawableChild(ButtonWidget.builder(Text.literal("OK"), b -> confirm())
                    .dimensions(x, y + 28, 80, 20)
                    .build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Cancel"),
                            b -> this.client.setScreen(parent))
                    .dimensions(x + 86, y + 28, 80, 20)
                    .build());
        }

        private void confirm() {
            String text = field.getText().trim();
            if (text.isEmpty()) return;
            try {
                Path safe = confine(Path.of(text));
                onChosen.accept(safe);
                this.client.setScreen(parent);
            } catch (IOException e) {
                parent.status = e.getMessage();
                this.client.setScreen(parent);
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
