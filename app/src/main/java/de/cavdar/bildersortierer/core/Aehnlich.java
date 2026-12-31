package de.cavdar.bildersortierer.core;

/**
 * Vergleicht, wie Bilder aussehen: Helligkeitsverlauf (256 Bit) und grobe Farbverteilung. Verkleinerte oder neu
 * gespeicherte Fassungen liegen nahe 100 %, verschiedene Fotos meist weit darunter.
 */
public final class Aehnlich {
    public static final class Abdruck {
        private final long[] bits = new long[4];
        private final int[] colors = new int[8 * 8 * 3];
        /** Größe des Originals in Bildpunkten, die größte Fassung steht in einem Satz vorn */
        public final long pixels;

        /** @param argb verkleinerte Fassung des Bildes, zeilenweise */
        public Abdruck(int[] argb, int width, int height, long pixels) {
            this.pixels = pixels;
            int[] rgb = new int[3];
            int[] line = new int[17];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 17; x++) {
                    average(argb, width, height, x, y, 17, 16, rgb);
                    line[x] = (rgb[0] * 299 + rgb[1] * 587 + rgb[2] * 114) / 1000;
                }
                for (int x = 0; x < 16; x++) {
                    // Schwelle 2: in einfarbigen Flächen soll Rauschen nichts ausmachen
                    if (line[x + 1] - line[x] > 2) bits[(y * 16 + x) / 64] |= 1L << ((y * 16 + x) % 64);
                }
            }
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    average(argb, width, height, x, y, 8, 8, rgb);
                    System.arraycopy(rgb, 0, colors, (y * 8 + x) * 3, 3);
                }
            }
        }

        private static void average(int[] argb, int w, int h, int x, int y, int cols, int rows, int[] out) {
            int left = Math.min(w - 1, x * w / cols), right = Math.max(left + 1, (x + 1) * w / cols);
            int top = Math.min(h - 1, y * h / rows), bottom = Math.max(top + 1, (y + 1) * h / rows);
            long r = 0, g = 0, b = 0;
            for (int j = top; j < bottom; j++) {
                for (int i = left; i < right; i++) {
                    int p = argb[j * w + i];
                    r += (p >> 16) & 255;
                    g += (p >> 8) & 255;
                    b += p & 255;
                }
            }
            int n = (right - left) * (bottom - top);
            out[0] = (int) (r / n);
            out[1] = (int) (g / n);
            out[2] = (int) (b / n);
        }
    }

    /** 0 bis 100 */
    public static int percent(Abdruck a, Abdruck b) {
        int different = 0;
        for (int i = 0; i < 4; i++) different += Long.bitCount(a.bits[i] ^ b.bits[i]);
        long off = 0;
        for (int i = 0; i < a.colors.length; i++) off += Math.abs(a.colors[i] - b.colors[i]);
        int shape = 100 - Math.round(different * 100f / 256);
        int color = 100 - Math.round(off * 100f / (a.colors.length * 255));
        return Math.min(shape, color);
    }

    private Aehnlich() {}
}
