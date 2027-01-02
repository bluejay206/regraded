package me.bluejay.regraded.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.bluejay.regraded.core.BitColumns;
import java.util.List;
import me.bluejay.regraded.core.BitGrid;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Renders BitColumns as quads through the 26.4 submit path.
 * The same mesh works for LevelHeaded and Upheaval.
 */
public final class BitRenderer {

    private static boolean registered;

    private BitRenderer() {}

    public static void register() {
        if (registered) return;
        registered = true;
        LevelRenderEvents.BEFORE_GIZMOS.register(BitRenderer::render);
    }

    private static void render(LevelSubmitContext context) {
        if (BitColumns.size() == 0) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        Vec3 cam = client.player.getEyePosition();
        SubmitNodeCollector collector = context.submitNodeCollector();
        PoseStack pose = context.poseStack();

        collector.submitCustomGeometry(pose, RenderTypes.entitySolid(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS), (p, quads) -> {
            for (Map.Entry<Long, BitGrid> e : BitColumns.entries()) {
                long key = e.getKey();
                int bx = BitColumns.unpackX(key);
                int by = BitColumns.unpackY(key);
                int bz = BitColumns.unpackZ(key);
                if (cam.distanceToSqr(bx + 0.5, by + 0.5, bz + 0.5) > 32 * 32) continue;
                if (e.getValue().continuous()) continue;
                int faces = 0;
                for (BitGrid.Face f : e.getValue().faces()) {
                    if (faces++ > 512) break;
                    float wx0 = bx + f.x0();
                    float wy0 = by + f.y0();
                    float wz0 = bz + f.z0();
                    float wx1 = bx + f.x1();
                    float wy1 = by + f.y1();
                    float wz1 = bz + f.z1();
                    // Block id stored. Use the block's map color until texture UVs are wired.
                    var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.byId(f.material());
                    int rgb = block.defaultMapColor().col;
                    float r = ((rgb >> 16) & 0xFF) / 255f;
                    float g = ((rgb >> 8) & 0xFF) / 255f;
                    float b = (rgb & 0xFF) / 255f;
                    quad(p, quads, cam, wx0, wy0, wz0, wx1, wy1, wz1, f.face(), r, g, b);
                }
            }
        });
    }

    private static void drawContinuous(PoseStack.Pose pose, VertexConsumer quads, Vec3 cam,
                                         int bx, int by, int bz, BitGrid g) {
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
        float x0 = bx - cx, z0 = bz - cz;
        float x1 = x0 + 1, z1 = z0 + 1;
        float y00 = by + g.e00() - cy;
        float y10 = by + g.e10() - cy;
        float y01 = by + g.e01() - cy;
        float y11 = by + g.e11() - cy;
        int mat = g.get(0, 0, 0);
        float r = ((mat >> 16) & 0xFF) / 255f;
        float gg = ((mat >> 8) & 0xFF) / 255f;
        float b = (mat & 0xFF) / 255f;
        if (mat < 0x100) { r = 0.8f; gg = 0.8f; b = 0.8f; }
        // Two triangles
        quads.addVertex(pose, x0, y00, z0).setColor(r, gg, b, 1f);
        quads.addVertex(pose, x1, y10, z0).setColor(r, gg, b, 1f);
        quads.addVertex(pose, x1, y11, z1).setColor(r, gg, b, 1f);
        quads.addVertex(pose, x0, y00, z0).setColor(r, gg, b, 1f);
        quads.addVertex(pose, x1, y11, z1).setColor(r, gg, b, 1f);
        quads.addVertex(pose, x0, y01, z1).setColor(r, gg, b, 1f);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer quads, Vec3 cam,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             int face, float r, float g, float b) {
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
        // Two triangles per face. Face id picks the winding.
        switch (face) {
            case 0 -> { // +Y
                tri(pose, quads, cx, cy, cz, x0, y1, z0, x1, y1, z0, x1, y1, z1, r, g, b);
                tri(pose, quads, cx, cy, cz, x0, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b);
            }
            case 1 -> { // -Y
                tri(pose, quads, cx, cy, cz, x0, y0, z0, x1, y0, z1, x1, y0, z0, r, g, b);
                tri(pose, quads, cx, cy, cz, x0, y0, z0, x0, y0, z1, x1, y0, z1, r, g, b);
            }
            case 2 -> { // +X
                tri(pose, quads, cx, cy, cz, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b);
                tri(pose, quads, cx, cy, cz, x1, y0, z0, x1, y1, z1, x1, y0, z1, r, g, b);
            }
            case 3 -> { // -X
                tri(pose, quads, cx, cy, cz, x0, y0, z0, x0, y1, z1, x0, y1, z0, r, g, b);
                tri(pose, quads, cx, cy, cz, x0, y0, z0, x0, y0, z1, x0, y1, z1, r, g, b);
            }
            case 4 -> { // +Z
                tri(pose, quads, cx, cy, cz, x0, y0, z1, x1, y1, z1, x1, y0, z1, r, g, b);
                tri(pose, quads, cx, cy, cz, x0, y0, z1, x0, y1, z1, x1, y1, z1, r, g, b);
            }
            case 5 -> { // -Z
                tri(pose, quads, cx, cy, cz, x0, y0, z0, x1, y0, z0, x1, y1, z0, r, g, b);
                tri(pose, quads, cx, cy, cz, x0, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b);
            }
        }
    }

    private static void tri(PoseStack.Pose pose, VertexConsumer quads,
                            float cx, float cy, float cz,
                            float x0, float y0, float z0,
                            float x1, float y1, float z1,
                            float x2, float y2, float z2,
                            float r, float g, float b) {
        // UV samples a solid region of the block atlas.
        quads.addVertex(pose, x0 - cx, y0 - cy, z0 - cz).setColor(r, g, b, 1f).setUv(0.0f, 0.0f).setOverlay(0).setUv2(0xF0, 0xF0).setNormal(0f, 1f, 0f);
        quads.addVertex(pose, x1 - cx, y1 - cy, z1 - cz).setColor(r, g, b, 1f).setUv(0.0f, 0.0f).setOverlay(0).setUv2(0xF0, 0xF0).setNormal(0f, 1f, 0f);
        quads.addVertex(pose, x2 - cx, y2 - cy, z2 - cz).setColor(r, g, b, 1f).setUv(0.0f, 0.0f).setOverlay(0).setUv2(0xF0, 0xF0).setNormal(0f, 1f, 0f);
    }
}
