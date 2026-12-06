package com.gathin.tvhome;

import java.nio.FloatBuffer;
import java.util.Random;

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

    // Two compatible colors per family, from the lower hem to the upper veil.
    private static final float[][] PALETTES = {
            {0.24f, 0.96f, 0.46f, 0.10f, 0.60f, 0.66f}, // jade
            {0.13f, 0.90f, 0.75f, 0.14f, 0.48f, 0.87f}, // turquoise
            {0.28f, 0.66f, 0.98f, 0.43f, 0.33f, 0.88f}, // blue
            {0.59f, 0.46f, 0.99f, 0.75f, 0.27f, 0.76f}, // violet
            {0.86f, 0.43f, 0.77f, 0.67f, 0.27f, 0.72f}  // rose
    };
    private final double bias;
    private final double amplitude;
    private final double frequency;
    private final double bend;
    private final double accent;
    private final double spread;
    private final int palette;
    private final int neighbor;
    private final double palettePhase;

    ClockAuroraMesh(long seed) {
        Random random = new Random(seed);
        bias = sample(random, -0.084, -0.030);
        amplitude = sample(random, 0.040, 0.079);
        frequency = sample(random, 17.0, 29.0);
        bend = sample(random, -0.85, 1.40);
        accent = sample(random, 0.009, 0.025);
        spread = sample(random, 0.065, 0.111);
        palette = random.nextInt(PALETTES.length);
        if (palette == 0) neighbor = 1;
        else if (palette == PALETTES.length - 1) neighbor = palette - 1;
        else neighbor = palette + (random.nextBoolean() ? 1 : -1);
        palettePhase = sample(random, 0.0, 2.0 * Math.PI);
    }

    private static double sample(Random random, double low, double high) {
        return low + (high - low) * random.nextDouble();
    }

    void writePalette(float[] target, float phase) {
        float blend = (float) smooth(0.0, 1.0, 0.5 + 0.5 * Math.sin(phase + palettePhase));
        for (int i = 0; i < 6; i++) {
            target[i] = PALETTES[palette][i]
                    + blend * (PALETTES[neighbor][i] - PALETTES[palette][i]);
        }
    }

    void write(FloatBuffer target, float phase) {
        target.clear();
        for (int curtain = 0; curtain < CURTAINS; curtain++) {
            for (int i = 0; i <= SECTIONS; i++) {
                double u = (double) i / SECTIONS;
                // More vertices near the viewer, where the ultra-wide image stretches the folds.
                double z = 0.019 + 0.49 * u * u;
                double x = bias + amplitude * Math.sin(frequency * z + bend + 0.28 * Math.sin(phase))
                        + accent * Math.sin((frequency * 1.94) * z - phase + bend)
                        + 0.005 * Math.sin(90.0 * z + 2.0 * phase);
                if (curtain == 1) x += spread + 0.027 * Math.sin(14.0 * z + bend - 0.35 * Math.sin(phase));
                double baseline = energy(z, phase, curtain);
                double fade = smooth(0.0, 0.065, u) * (1.0 - smooth(0.70, 1.0, u));
                double lift = 0.240 + 0.108 * smooth(0.45, 0.9, baseline);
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
