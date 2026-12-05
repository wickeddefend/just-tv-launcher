package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

public final class SettingsAuroraMeshTest {
    @Test public void cycleReturnsToTheSameShape() {
        SettingsAuroraMesh mesh = new SettingsAuroraMesh();
        float[] start = pointsAt(mesh, 0);
        float[] end = pointsAt(mesh, 2 * Math.PI);
        assertArrayEquals(start, end, .01f);
    }

    @Test public void bandsDeformDifferentlyWithoutFolding() {
        SettingsAuroraMesh mesh = new SettingsAuroraMesh();
        float[] a = pointsAt(mesh, 0);
        float[] b = pointsAt(mesh, Math.PI / 2);
        int rowStride = (SettingsAuroraMesh.COLUMNS + 1) * 2;
        float topDelta = (b[1] - a[1]) - (b[7] - a[7]);
        int bottom = rowStride * SettingsAuroraMesh.ROWS;
        float bottomDelta = (b[bottom + 1] - a[bottom + 1]) - (b[bottom + 7] - a[bottom + 7]);
        assertTrue(Math.abs(topDelta) > 1f);
        assertTrue(Math.abs(topDelta - bottomDelta) > 1f);
        for (int p = rowStride; p < b.length; p += 2) assertTrue(b[p + 1] > b[p - rowStride + 1]);
    }

    private static float[] pointsAt(SettingsAuroraMesh mesh, double phase) {
        float[] points = new float[SettingsAuroraMesh.COORDINATES];
        mesh.fill(points, -50, -30, 2000, 1150, phase);
        return points;
    }
}
