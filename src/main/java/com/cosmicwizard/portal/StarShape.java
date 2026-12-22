package com.cosmicwizard.portal;

import net.minecraft.util.RandomSource;

/**
 * The five-pointed star used by every star portal: the renderer draws it, the particles follow its edge.
 * Sizes are in blocks for a portal of size 1: the star is 3.1 blocks wide and 3 blocks high. The middle of the star is {@link #CENTER_Y} above the portal's feet.
 */
public final class StarShape {
    private StarShape() {}

    public static final float OUTER = 1.65F;     // tip
    public static final float INNER = 0.81F;     // inner corner
    public static final float CENTER_Y = 1.5F;
    /** 10 corners, tip, inner corner, tip... starting at the top, going counter-clockwise: x0, y0, x1, y1... */
    private static final float[] CORNERS = new float[20];

    static {
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI / 2.0 + i * Math.PI / 5.0;
            double r = i % 2 == 0 ? OUTER : INNER;
            CORNERS[i * 2] = (float) (Math.cos(angle) * r);
            CORNERS[i * 2 + 1] = (float) (Math.sin(angle) * r);
        }
    }

    public static float x(int corner) { return CORNERS[Math.floorMod(corner, 10) * 2]; }

    public static float y(int corner) { return CORNERS[Math.floorMod(corner, 10) * 2 + 1]; }

    /** A random point on the edge of the star: {x, y}. */
    public static float[] randomEdgePoint(RandomSource random) {
        int side = random.nextInt(10);
        float t = random.nextFloat();
        return new float[] {
                x(side) + (x(side + 1) - x(side)) * t,
                y(side) + (y(side + 1) - y(side)) * t
        };
    }
}
