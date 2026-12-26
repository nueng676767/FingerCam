package com.example.fingercam;

import android.graphics.Bitmap;
import android.graphics.Matrix;

/** Experimental image-correlation matcher. Not secure. */
class Matcher {
    static final int N = 160;

    /** Returns a contrast-normalized image, or null if too blurry/flat. */
    static float[] process(Bitmap src, float angle) {
        int side = src.getWidth() * 6 / 10;
        Matrix m = new Matrix();
        m.postRotate(angle);
        Bitmap c = Bitmap.createBitmap(src, (src.getWidth() - side) / 2,
                (src.getHeight() - side) / 2, side, side, m, true);
        // rotation grows the canvas: crop the middle back to the original size
        c = Bitmap.createBitmap(c, (c.getWidth() - side) / 2, (c.getHeight() - side) / 2, side, side);
        c = Bitmap.createScaledBitmap(c, N, N, true);
        int[] px = new int[N * N];
        c.getPixels(px, 0, N, 0, 0, N, N);
        float[] g = new float[N * N], out = new float[N * N];
        for (int i = 0; i < px.length; i++) g[i] = (px[i] >> 8) & 255;
        double detail = 0;
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
            float s = 0, s2 = 0;
            int n = 0;
            for (int j = Math.max(0, y - 5); j <= Math.min(N - 1, y + 5); j++)
                for (int i = Math.max(0, x - 5); i <= Math.min(N - 1, x + 5); i++) {
                    float v = g[j * N + i];
                    s += v; s2 += v * v; n++;
                }
            float mean = s / n;
            float sd = (float) Math.sqrt(Math.max(0, s2 / n - mean * mean));
            out[y * N + x] = (g[y * N + x] - mean) / (sd + 4);
            detail += Math.abs(g[y * N + x] - mean);
        }
        return detail / (N * N) < 2.5 ? null : out;
    }

    static float score(float[] t, float[] p) {
        float best = 0;
        for (int dy = -24; dy <= 24; dy += 3)
            for (int dx = -24; dx <= 24; dx += 3) {
                float ab = 0, aa = 0, bb = 0;
                for (int y = 24; y < N - 24; y += 2)
                    for (int x = 24; x < N - 24; x += 2) {
                        float a = t[y * N + x], b = p[(y + dy) * N + x + dx];
                        ab += a * b; aa += a * a; bb += b * b;
                    }
                best = Math.max(best, (float) (ab / Math.sqrt(aa * bb + 1e-6)));
            }
        return best;
    }
}
