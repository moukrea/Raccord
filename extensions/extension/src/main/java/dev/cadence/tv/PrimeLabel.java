package dev.cadence.tv;

import static dev.cadence.tv.PrimeGrid.W;

/**
 * Match three whole words against locally rendered labels. A blue check alone can mean
 * that a title was bought or comes with a channel. Do not recognise arbitrary text.
 */
final class PrimeLabel {
    private static final String[][] LABELS = {
        {"Included", "with", "Prime"},
        {"Inclus", "avec", "Prime"}
    };
    static final int COLS = 144, ROWS = 32;
    private static final int LEVEL = 112;
    private final Word[][][] labels;

    interface Render {
        /** Black background, white type, one word at a time. */
        void paint(String word, int[] pixels, int width, int height, int sample);
    }

    PrimeLabel(Render render, int samples) {
        labels = new Word[LABELS.length][samples][3];
        int[] pixels = new int[COLS * ROWS];
        for (int language = 0; language < LABELS.length; language++) {
            for (int s = 0; s < samples; s++) {
                for (int w = 0; w < 3; w++) {
                    render.paint(LABELS[language][w], pixels, COLS, ROWS, s);
                    labels[language][s][w] = read(pixels, COLS, 0, COLS, 0, ROWS);
                }
            }
        }
    }

    private static int intensity(int c) {
        if (c >>> 24 < 175) return 0;
        return Math.min(c >>> 16 & 255, Math.min(c >>> 8 & 255, c & 255));
    }

    /** Normalise each tightly cropped word to a fixed grid to tolerate font size and hinting. */
    private static final class Word {
        final int width, height, bottom;
        private static final int C = 24, R = 8;
        final float[] grid = new float[C * R];
        final float norm;

        Word(int[] p, int stride, int left, int top, int end, int last) {
            width = end - left;
            height = last - top;
            bottom = last;
            for (int y = 0; y < height; y++) {
                int row = ((top + y) * stride) + left;
                float r = (y + .5f) * R / height - .5f;
                for (int x = 0; x < width; x++) {
                    int light = intensity(p[row + x]) - 76;
                    if (light <= 0) continue;
                    float c = (x + .5f) * C / width - .5f;
                    int i = Math.max(0, (int) c), j = Math.max(0, (int) r);
                    float dx = Math.max(0, c - i), dy = Math.max(0, r - j);
                    int k = j * C + i;
                    grid[k] += light * (1 - dx) * (1 - dy);
                    if (i + 1 < C) grid[k + 1] += light * dx * (1 - dy);
                    if (j + 1 < R) {
                        grid[k + C] += light * (1 - dx) * dy;
                        if (i + 1 < C) grid[k + C + 1] += light * dx * dy;
                    }
                }
            }
            float sum = 0;
            for (float v : grid) sum += v * v;
            norm = (float) Math.sqrt(sum);
        }

        double score(Word ref) {
            if (ref == null || ref.norm == 0 || norm == 0) return 0;
            float dot = 0;
            for (int i = 0; i < grid.length; i++) dot += grid[i] * ref.grid[i];
            return dot / (norm * ref.norm);
        }
    }

    private static Word read(int[] p, int stride, int start, int end, int top, int bottom) {
        int l = end, t = bottom, r = start, b = top;
        for (int y = top; y < bottom; y++) {
            for (int x = start; x < end; x++) {
                if (intensity(p[y * stride + x]) < LEVEL) continue;
                l = Math.min(l,x);
                t = Math.min(t,y);
                r = Math.max(r,x+1);
                b = Math.max(b,y+1);
            }
        }
        return l < r && t < b ? new Word(p,stride,l,t,r,b) : null;
    }

    private boolean matches(Word[] words) {
        for (Word[][] language : labels) {
            for (Word[] model : language) {
                double sum = 0;
                for (int w = 0; w < 3; w++) {
                    if (model[w] == null || model[2] == null) break;
                    double expected = (double) words[2].width * model[w].width / model[2].width;
                    if (Math.abs(words[w].width - expected) > 2 + expected * .10) break;
                    double score = words[w].score(model[w]);
                    if (score < .78) break;
                    sum += score;
                }
                if (sum >= 2.55) return true;
            }
        }
        return false;
    }

    boolean included(int[] p, int start, int cy) {
        int top = cy - 10, bottom = cy + 10;
        int n = 0, from = -1, prev = -1;
        Word[] words = new Word[3];
        for (int x = start; x < start + 229; x++) {
            boolean lit = false;
            for (int y = top; y < bottom; y++) {
                if (intensity(p[y * W + x]) >= LEVEL) { lit = true; break; }
            }
            if (!lit) continue;
            if (from < 0) {
                if (x < start + 2 || x > start + 16) return false;
                from = x;
            } else if (x - prev >= 5) {
                if (x - prev > 12 || n == 2) return false;
                words[n++] = read(p,W,from,prev+1,top,bottom);
                from = x;
            }
            prev = x;
        }
        if (n != 2 || prev > start + 201) return false;
        words[2] = read(p,W,from,prev+1,top,bottom);
        for (Word word : words) {
            if (word == null || word.width < 18 || word.width > 78 || word.height < 6
                    || word.height > 16 || Math.abs(word.bottom - words[2].bottom) > 2
                    || Math.abs(word.bottom - word.height / 2 - cy) > 3) return false;
        }
        return words[2].width >= 26 && words[2].width <= 52 && matches(words);
    }
}
