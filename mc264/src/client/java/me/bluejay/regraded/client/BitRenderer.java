package me.bluejay.regraded.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.bluejay.regraded.core.BitColumns;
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

        collector.submitCustomGeometry(pose, RenderTypes.debugFilledBox(), (p, quads) -> {
            for (Map.Entry<Long, BitGrid> e : BitColumns.entries()) {
                long key = e.getKey();
                int bx = BitColumns.unpackX(key);
                int by = BitColumns.unpackY(key);
                int bz = BitColumns.unpackZ(key);
                if (cam.distanceToSqr(bx + 0.5, by + 0.5, bz + 0.5) > 128 * 128) continue;
                for (BitGrid.Face f : e.getValue().faces()) {
                    float wx0 = bx + f.x0();
                    float wy0 = by + f.y0();
                    float wz0 = bz + f.z0();
                    float wx1 = bx + f.x1();
                    float wy1 = by + f.y1();
                    float wz1 = bz + f.z1();
                    // Material color for now. Later this samples the block texture.
                    float r = ((f.material() >> 16) & 0xFF) / 255f;
                    float g = ((f.material() >> 8) & 0xFF) / 255f;
                    float b = (f.material() & 0xFF) / 255f;
                    if (f.material() < 0x100) { r = 0.6f; g = 0.6f; b = 0.6f; }
                    quad(p, quads, cam, wx0, wy0, wz0, wx1, wy1, wz1, f.face(), r, g, b);
                }
            }
        });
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
        quads.addVertex(pose, x0 - cx, y0 - cy, z0 - cz).setColor(r, g, b, 1f).setNormal(pose, 0, 1, 0);
        quads.addVertex(pose, x1 - cx, y1 - cy, z1 - cz).setColor(r, g, b, 1f).setNormal(pose, 0, 1, 0);
        quads.addVertex(pose, x2 - cx, y2 - cy, z2 - cz).setColor(r, g, b, 1f).setNormal(pose, 0, 1, 0);
    }
}
