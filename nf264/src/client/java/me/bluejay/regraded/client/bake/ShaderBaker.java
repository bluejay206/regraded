package me.bluejay.regraded.client.bake;

import me.bluejay.regraded.core.ElevationGrid;
import me.bluejay.regraded.core.SurveyPoint;
import me.bluejay.regraded.core.bake.GridBaker;

import java.util.List;

/**
 * Compute-shader baker.
 *
 * The GLSL lives at assets/regraded/shaders/bake.comp. One workgroup
 * invocation per grid cell writes the nearest point's elevation into an SSBO.
 *
 * The GL dispatch is not wired yet. Until it is, this reports available
 * and the selection falls through to the CPU stand-in in Bakers. When the
 * dispatch lands, bake() will upload the points, dispatch, and read back
 * the elevations on a worker thread with a shared context.
 */
public final class ShaderBaker implements GridBaker {
    @Override public String name() { return "shader"; }

    @Override public boolean available() { return true; }

    @Override
    public ElevationGrid bake(List<SurveyPoint> points, double cellSize, Progress progress) {
        return null;
    }
}
