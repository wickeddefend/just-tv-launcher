package com.gathin.tvhome;

import java.nio.FloatBuffer;

/** A pair of continuous curtains, projected from an atmosphere on a sphere. */
final class ClockAuroraMesh {
    static final int CURTAINS = 2;
    static final int SECTIONS = 80;
    static final int VERTICES = (SECTIONS + 1) * 2;
    static final int COMPONENTS = 5;
    private static final double BASE_RADIUS = 1.046;
    private static final double LENS = 1.52;
    private static final double TILT_COS = 0.965925826;
    private static final double TILT_SIN = 0.258819045;

    private ClockAuroraMesh() {}

    static void write(FloatBuffer target, float phase) {
        target.clear();
        for (int curtain = 0; curtain < CURTAINS; curtain++) {
            for (int i = 0; i <= SECTIONS; i++) {
                double u = (double) i / SECTIONS;
                // More vertices near the viewer, where the ultra-wide image stretches the folds.
                double z = 0.019 + 0.49 * u * u;
                double x = -0.052 + 0.043 * Math.sin(22.0 * z + 0.2)
                        + 0.011 * Math.sin(49.0 * z - phase)
                        + 0.004 * Math.sin(90.0 * z + 2.0 * phase);
                if (curtain == 1) x += 0.085 + 0.026 * Math.sin(14.0 * z + 0.9);
                double baseline = energy(z, phase, curtain);
                double fade = smooth(0.0, 0.065, u) * (1.0 - smooth(0.70, 1.0, u));
                double lift = 0.060 + 0.027 * smooth(0.45, 0.9, baseline);
                double lower = BASE_RADIUS + 0.0014 * Math.sin(17.0 * z + phase);
                float brightness = (float) (baseline * fade * (curtain == 0 ? 1.0 : 0.70));
                project(target, x, z, lower, 0.0f, brightness, curtain);
                project(target, x + 0.011 * Math.sin(12.0 * z + phase), z + 0.010,
                        lower + lift, 1.0f, brightness, curtain);
            }
        }
        target.flip();
    }

    private static double energy(double z, float phase, int curtain) {
        double moving = z * 38.0 + 0.36 * Math.sin(phase + curtain);
        double cell = Math.floor(moving);
        double t = moving - cell;
        double seed = Math.sin((cell + 3.2 * curtain) * 12.9898 + 34.0) * 437.29;
        seed -= Math.floor(seed);
        double onset = 0.12 + 0.22 * seed;
        double peak = seed > 0.56 ? smooth(onset, onset + 0.17, t)
                * (1.0 - smooth(onset + 0.17, onset + 0.58, t)) : 0.0;
        double shade = seed < 0.29 ? smooth(onset, onset + 0.07, t)
                * (1.0 - smooth(onset + 0.10, onset + 0.35, t)) : 0.0;
        return 0.65 + 0.065 * Math.sin(137.0 * z + phase)
                + 0.035 * Math.sin(239.0 * z - phase) + 0.33 * peak - 0.27 * shade;
    }

    private static void project(FloatBuffer target, double x, double z, double radius,
                                float height, float brightness, int curtain) {
        double scale = radius / Math.sqrt(1.0 + x * x + z * z);
        double worldX = x * scale;
        double worldY = scale - 1.0;
        double worldZ = z * scale;
        double cameraY = TILT_COS * worldY - TILT_SIN * worldZ;
        double cameraZ = TILT_SIN * worldY + TILT_COS * worldZ;
        double planar = Math.sqrt(worldX * worldX + cameraY * cameraY);
        double lensScale = Math.atan2(planar, cameraZ) / (LENS * Math.max(planar, 1e-6));
        target.put((float) (worldX * lensScale * 1.125))
                .put((float) (cameraY * lensScale * 2.0))
                .put(height).put(brightness).put(curtain);
    }

    private static double smooth(double low, double high, double value) {
        double x = Math.max(0.0, Math.min(1.0, (value - low) / (high - low)));
        return x * x * (3.0 - 2.0 * x);
    }
}
