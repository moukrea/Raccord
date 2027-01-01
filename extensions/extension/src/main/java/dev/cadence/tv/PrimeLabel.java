package dev.cadence.tv;

import static dev.cadence.tv.PrimeGrid.W;

/**
 * Match whole words against locally rendered labels. A blue check alone can mean
 * that a title was bought or comes with a channel. Do not recognise arbitrary text.
 */
final class PrimeLabel {
    private static final String[][] LABELS = {
        {"Included", "with", "Prime", "Amazon"},
        {"Inclus", "avec", "Prime", "Amazon"}
    };
    private static final String[][] OFFERS = {
        {"Regarder", "sans", "publicité"}, {"Watch", "without", "ads"},
        {"Watch", "ad-free"}, {"Go", "ad-free"}
    };
    static final int COLS = 144, ROWS = 32;
    private static final int LEVEL = 112;
    private final Word[][][] labels, offers;

    interface Render {
        /** Black background, white type, one word at a time. */
        void paint(String word, int[] pixels, int width, int height, int sample);
    }

    PrimeLabel(Render render, int samples) {
        labels = templates(render, samples, LABELS);
        offers = templates(render, samples, OFFERS);
    }

    private static Word[][][] templates(Render render, int samples, String[][] phrases) {
        Word[][][] result = new Word[phrases.length][samples][];
        int[] pixels = new int[COLS * ROWS];
        for (int language = 0; language < phrases.length; language++) {
            for (int s = 0; s < samples; s++) {
                result[language][s] = new Word[phrases[language].length];
                for (int w = 0; w < phrases[language].length; w++) {
                    render.paint(phrases[language][w], pixels, COLS, ROWS, s);
                    result[language][s][w] = read(pixels, COLS, 0, COLS, 0, ROWS);
                }
            }
        }
        return result;
    }

    private static int intensity(int c) {
        if (c >>> 24 < 175) return 0;
        return Math.min(c >>> 16 & 255, Math.min(c >>> 8 & 255, c & 255));
    }

    /** Normalise each tightly cropped word to a fixed grid to tolerate font size and hinting. */
    private static final class Word {
        final int left, width, height, bottom;
        private static final int C = 24, R = 8;
        final float[] grid = new float[C * R];
        final float norm;

        Word(int[] p, int stride, int left, int top, int end, int last) {
            this.left = left;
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

    // The first two words can be identical for other channels. Demand the P's straight
    // stem and upper bowl, a separate dot above the i, and no other ascender. A global
    // similarity score alone also accepts words of the same length such as "Crime".
    private static boolean primeGlyphs(int[] p, Word word) {
        if (primeGlyphs(p, word, LEVEL)) return true;
        // A 9 px capital can gain a row of faint pixels on a downsampled TV menu.
        // Re-trim that exact word at adjacent levels. Keep every glyph requirement.
        int top = word.bottom - word.height, right = word.left + word.width;
        for (int threshold : new int[]{132, 94}) {
            Word edge = read(p, W, word.left - 1, right + 1, top - 1, word.bottom + 1, threshold);
            if (edge != null && Math.abs(edge.width - word.width) <= 1
                    && Math.abs(edge.height - word.height) <= 1 && primeGlyphs(p, edge, threshold)) return true;
        }
        return false;
    }

    private static boolean primeGlyphs(int[] p, Word word, int threshold) {
        int w = word.width, h = word.height;
        if (w < 26 || w > 52 || h < 8 || w * 10 < h * 29 || w * 10 > h * 41) return false;
        int top = (word.bottom - h) * W + word.left;
        int cap = 0, dot = 0, stem = 0, bowl = 0, leg = 0;
        for (int j = 0; j < h; j++) {
            int row = top + j * W;
            boolean vertical = false, edge = false, centre = false;
            for (int i = 0; i < w; i++) {
                if (intensity(p[row + i]) < threshold) continue;
                int x = (100 * i + 50) / w;
                if (j < h / 4) {
                    if (x < 22) cap++;
                    else if (x >= 33 && x <= 47) dot++;
                    else return false;
                }
                if (x < 8) vertical = true;
                if (x >= 13 && x < 22) edge = true;
                if (x >= 9 && x <= 13) centre = true;
            }
            if (vertical) stem++;
            if (j * 5 >= h && j * 2 < h && edge && !centre) bowl++;
            if (j * 10 >= h * 7 && (edge || centre)) leg++;
        }
        return cap >= 3 && dot >= 1 && stem >= h - 2 && bowl >= 1 && leg == 0;
    }

    private static Word read(int[] p, int stride, int start, int end, int top, int bottom) {
        return read(p, stride, start, end, top, bottom, LEVEL);
    }

    private static Word read(int[] p, int stride, int start, int end, int top, int bottom, int threshold) {
        int l = end, t = bottom, r = start, b = top;
        for (int y = top; y < bottom; y++) {
            for (int x = start; x < end; x++) {
                if (intensity(p[y * stride + x]) < threshold) continue;
                l = Math.min(l,x);
                t = Math.min(t,y);
                r = Math.max(r,x+1);
                b = Math.max(b,y+1);
            }
        }
        return l < r && t < b ? new Word(p,stride,l,t,r,b) : null;
    }

    // Both supported phrases start with a narrow capital I. Check the tall strokes of
    // "Inclus" or "Included" independently, before comparing any rendered templates.
    private static boolean prefix(int[] p, Word first, Word second, boolean english) {
        int h = first.height, w = first.width;
        if (h < 8 || second.height > h + 1) return false;
        if (english ? second.height < h - 1 : second.height >= h) return false;
        int top = (first.bottom - h) * W + first.left;
        int ascenders = 0, stem = 0;
        // A capital I can have horizontal end strokes. It takes more of the shorter French word.
        int initialWidth = english ? 7 : 12;
        for (int j = 0; j < h; j++) {
            boolean initial = false;
            for (int i = 0; i < w; i++) {
                int x = (100 * i + 50) / w;
                int level = intensity(p[top + j * W + i]);
                if (x < initialWidth && level >= 76) initial = true;
                if (x < initialWidth || level < LEVEL || j >= h / 4) continue;
                if (english ? x >= 31 && x <= 42 : x >= 49 && x <= 64) ascenders |= 1;
                else if (english && x >= 62 && x <= 74) ascenders |= 2;
                else if (english && x >= 93) ascenders |= 4;
                else return false;
            }
            if (initial) stem++;
        }
        if (stem < h - 3 || ascenders != (english ? 7 : 1)) return false;
        if (!english) {
            // The final c of "avec" is open. Do not accept "sans" or "hors".
            for (int y = (second.height - 1) / 2; y <= second.height / 2; y++) {
                int row = (second.bottom - second.height + y) * W + second.left;
                for (int x = second.width - 3; x < second.width; x++) {
                    if (intensity(p[row + x]) >= LEVEL) return false;
                }
            }
        }
        return true;
    }

    private boolean matches(int[] p, Word[] words, int count) {
        for (int index = 0; index < labels.length; index++) {
            boolean english = index == 0;
            if (!prefix(p, words[0], words[1], english)) continue;
            // Hinting can change independently for each word. Require the size
            // ratios to fit one font and compare "avec" at both ink boundaries.
            Word alternate = null;
            if (!english) {
                Word w = words[1];
                alternate = read(p, W, w.left, w.left + w.width, w.bottom - w.height, w.bottom, 140);
                if (alternate != null && (alternate.width < w.width - 1
                        || alternate.height < w.height - 1)) alternate = null;
            }
            Word[][] language = labels[index];
            for (Word[] model : language) {
                double sum = 0;
                for (int w = 0; w < count; w++) {
                    if (model[w] == null || model[2] == null) break;
                    double expected = (double) words[2].width * model[w].width / model[2].width;
                    if (Math.abs(words[w].width - expected) > 2 + expected * .10) break;
                    double score = words[w].score(model[w]);
                    if (w == 1 && alternate != null) score = Math.max(score, alternate.score(model[w]));
                    double minimum = w == 3 ? .90 : (english || w == 1 && count == 4) ? .80 : .87;
                    if (score < minimum) break;
                    sum += score;
                }
                if (sum >= (count == 4 ? (english ? 3.45 : 3.54) : (english ? 2.55 : 2.72))) return true;
            }
        }
        return false;
    }

    // The ad-free subscription is a separate button below Resume. This check can
    // only add a mask. It has no role in approving a second selection.
    boolean adFree(int[] p, boolean focused) {
        int[] line = new int[250 * 24];
        for (int j = 0; j < 24; j++) {
            for (int i = 0; i < 250; i++) {
                int c = p[(593 + j) * W + 116 + i];
                int v = intensity(c);
                if (focused) v = 255 - v;
                if (v >= 143) line[j * 250 + i] = 0xff000000 | v * 0x010101;
            }
        }
        int prev = -1, start = -1, count = 0;
        Word[] words = new Word[3];
        for (int x = 0; x < 250; x++) {
            boolean lit = false;
            for (int j = 0; j < 24; j++) {
                if (line[j * 250 + x] != 0) { lit = true; break; }
            }
            if (!lit) continue;
            if (start < 0) start = x;
            else if (x - prev >= 5) {
                if (count >= 2 || x - prev > 11) return false;
                words[count++] = read(line,250,start,prev + 1,0,24);
                start = x;
            }
            prev = x;
        }
        if (count == 0) return false;
        words[count++] = read(line,250,start,prev + 1,0,24);
        int width = prev + 1 - words[0].left;
        if (Math.abs(words[0].left + prev - 249) > 10 || width < 70 || width > 220) return false;
        for (Word[][] phrase : offers) {
            for (Word[] model : phrase) {
                if (model.length != count || model[0] == null) continue;
                double sum = 0;
                for (int w = 0; w < count; w++) {
                    double score = words[w].score(model[w]);
                    if (score < .78 || words[w].height < 8 || words[w].height > 18) break;
                    double expected = (double) words[0].width * model[w].width / model[0].width;
                    if (Math.abs(words[w].width - expected) > 2 + expected * .10) break;
                    sum += score;
                }
                if (sum >= .85 * count) return true;
            }
        }
        return false;
    }

    boolean included(int[] p, int start, int cy) {
        int top = cy - 10, bottom = cy + 10;
        int n = 0, from = -1, prev = -1;
        boolean narrowSpace = false;
        Word[] words = new Word[4];
        for (int x = start; x < start + 229; x++) {
            boolean lit = false;
            for (int y = top; y < bottom; y++) {
                if (intensity(p[y * W + x]) >= LEVEL) { lit = true; break; }
            }
            if (!lit) continue;
            if (from < 0) {
                if (x < start + 2 || x > start + 16) return false;
                from = x;
            } else if (x - prev >= 5 || n == 1 && x - prev == 4 && prev - from >= 17) {
                // At 14 px Roboto leaves only three blank columns between
                // "avec" and "Amazon". Still require all four complete words.
                if (x - prev == 4) narrowSpace = true;
                if (x - prev > 12 || n == 3) return false;
                words[n++] = read(p,W,from,prev+1,top,bottom);
                from = x;
            }
            prev = x;
        }
        if (n < 2 || narrowSpace && n != 3 || prev > start + 201) return false;
        // The last word must always be Prime. Only the optional Amazon can precede it.
        if (n == 3) words[3] = words[2];
        words[2] = read(p,W,from,prev+1,top,bottom);
        for (int i = 0; i <= n; i++) {
            Word word = words[i];
            if (word == null || word.width < 18 || word.width > 78 || word.height < 6
                    || word.height > 16 || Math.abs(word.bottom - words[2].bottom) > 2
                    || Math.abs(word.bottom - word.height / 2 - cy) > 3) return false;
        }
        return primeGlyphs(p, words[2]) && matches(p, words, n + 1);
    }
}
