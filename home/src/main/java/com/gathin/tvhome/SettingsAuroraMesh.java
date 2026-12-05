package com.gathin.tvhome;

/** Small, periodic deformation of the illuminated aurora texture. No per-frame storage allocations. */
final class SettingsAuroraMesh {
    static final int COLUMNS = 14;
    static final int ROWS = 8;
    static final int COORDINATES = (COLUMNS + 1) * (ROWS + 1) * 2;
    private static final double TAU = Math.PI * 2;
    private final float[] top = new float[COLUMNS + 1];
    private final float[] bottom = new float[COLUMNS + 1];

    void fill(float[] points, float left, float topEdge, float width, float height, double phase) {
        for (int col = 0; col <= COLUMNS; col++) {
            double u = col / (double) COLUMNS;
            top[col] = height * (float) (.029 * Math.sin(TAU * u + phase)
                    + .012 * Math.sin(TAU * 2 * u - 2 * phase));
            bottom[col] = height * (float) (.027 * Math.sin(TAU * u - phase + 1.2)
                    + .014 * Math.sin(TAU * 1.5 * u + 2 * phase));
        }
        int index = 0;
        for (int row = 0; row <= ROWS; row++) {
            float v = row / (float) ROWS;
            float drift = width * (float) (.010 * Math.sin(phase + v * 3)
                    + .005 * Math.sin(2 * phase - v * 2));
            float y = topEdge + height * v;
            for (int col = 0; col <= COLUMNS; col++) {
                points[index++] = left + width * col / COLUMNS + drift;
                points[index++] = y + top[col] * (1f - v) + bottom[col] * v;
            }
        }
    }
}
