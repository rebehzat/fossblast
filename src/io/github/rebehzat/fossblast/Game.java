package io.github.rebehzat.fossblast;

import java.util.zip.CRC32;
import java.nio.charset.StandardCharsets;

/** All game decisions are made here. No clock, Android callbacks or graphics. */
final class Game {
    static final int SIZE = 8, COLORS = 7;
    final int[] cells = new int[64]; // Zero means vacant. Positive values are palette indices.
    final long seed;
    private long first;
    private int used;
    private final Pieces.Shape[] hand = new Pieces.Shape[3];
    long score, best, lines;
    int combo;
    boolean paused, sound = true, haptics = true;

    Game(long seed) { this.seed = seed; }

    Game restart(long newSeed) {
        Game next = new Game(newSeed);
        next.best = best;
        next.sound = sound;
        next.haptics = haptics;
        return next;
    }

    long dealt() { return first + 3; }

    Pieces.Shape piece(int slot) {
        if (slot < 0 || slot >= 3 || (used & (1 << slot)) != 0) return null;
        if (hand[slot] != null) return hand[slot];
        long index = first + slot;
        long period = (Integer.MAX_VALUE / Pieces.ALL.length) * (long) Pieces.ALL.length;
        return hand[slot] = Pieces.ALL[Pieces.at(seed + index / period, (int) (index % period))];
    }

    int color(int slot) {
        // Distinct colors in every hand. Color never affects placement.
        long v = seed + first * 0x9E3779B97F4A7C15L;
        int n = (int) (v ^ (v >>> 32)) & Integer.MAX_VALUE;
        return 1 + ((n % COLORS) + slot * (1 + n / COLORS % (COLORS - 1))) % COLORS;
    }

    boolean fits(int slot, int x, int y) { return fits(piece(slot), x, y); }

    private boolean fits(Pieces.Shape s, int x, int y) {
        if (s == null || x < 0 || y < 0 || x > 8 - s.w || y > 8 - s.h) return false;
        for (int i = 0; i < s.x.length; i++)
            if (cells[(y + s.y[i]) * 8 + x + s.x[i]] != 0) return false;
        return true;
    }

    boolean playable(int slot) {
        Pieces.Shape s = piece(slot);
        if (s == null) return false;
        for (int y = 0; y <= 8 - s.h; y++)
            for (int x = 0; x <= 8 - s.w; x++)
                if (fits(s, x, y)) return true;
        return false;
    }

    boolean over() {
        return !playable(0) && !playable(1) && !playable(2);
    }

    // Bits 0..7 represent rows, 8..15 columns. Evaluate both before any deletion.
    private int fullLines() {
        int mask = 0xffff;
        for (int i = 0; i < 64; i++)
            if (cells[i] == 0) mask &= ~((1 << (i / 8)) | (256 << (i % 8)));
        return mask;
    }

    static boolean cleared(int mask, int index) {
        return (mask & ((1 << (index / 8)) | (256 << (index % 8)))) != 0;
    }

    private void stamp(Pieces.Shape s, int x, int y, int value) {
        for (int i = 0; i < s.x.length; i++)
            cells[(y + s.y[i]) * 8 + x + s.x[i]] = value;
    }

    int preview(int slot, int x, int y) {
        Pieces.Shape s = piece(slot);
        if (!fits(s, x, y)) return 0;
        stamp(s, x, y, 1);
        int mask = fullLines();
        stamp(s, x, y, 0);
        return mask;
    }

    static final class Move {
        final int[] beforeClear;
        final int mask;
        final long points;
        Move(int[] beforeClear, int mask, long points) {
            this.beforeClear = beforeClear;
            this.mask = mask;
            this.points = points;
        }
    }

    Move place(int slot, int x, int y) {
        Pieces.Shape s = piece(slot);
        if (paused || !fits(s, x, y)) return null;
        stamp(s, x, y, color(slot));
        int mask = fullLines();
        int n = Integer.bitCount(mask);
        combo = n == 0 ? 0 : combo + 1;
        lines += n;
        long points = s.x.length + 10L * n * n * combo;
        score += points;
        best = Math.max(best, score);
        Move result = new Move(cells.clone(), mask, points);
        for (int i = 0; i < 64; i++) if (cleared(mask, i)) cells[i] = 0;
        used |= 1 << slot;
        if (used == 7) {
            first += 3;
            java.util.Arrays.fill(hand, null);
            used = 0;
        }
        return result;
    }

    String save() {
        StringBuilder grid = new StringBuilder();
        for (int v : cells) grid.append(v);
        int flags = (paused ? 1 : 0) | (sound ? 2 : 0) | (haptics ? 4 : 0);
        String data = "1:" + seed + ":" + first + ":" + used + ":" + score + ":" + best
            + ":" + lines + ":" + combo + ":" + flags + ":" + grid;
        return data + ":" + checksum(data);
    }

    private static long checksum(String data) {
        CRC32 crc = new CRC32();
        crc.update(data.getBytes(StandardCharsets.US_ASCII));
        return crc.getValue();
    }

    static Game restore(String saved) {
        if (saved == null || saved.length() > 256) return null;
        String[] f = saved.split(":", -1);
        if (f.length != 11 || !f[0].equals("1") || f[9].length() != 64) return null;
        try {
            if (checksum(saved.substring(0, saved.lastIndexOf(':'))) != Long.parseLong(f[10])) return null;
            Game g = new Game(Long.parseLong(f[1]));
            g.first = Long.parseLong(f[2]);
            g.used = Integer.parseInt(f[3]);
            g.score = Long.parseLong(f[4]);
            g.best = Long.parseLong(f[5]);
            g.lines = Long.parseLong(f[6]);
            g.combo = Integer.parseInt(f[7]);
            int flags = Integer.parseInt(f[8]);
            if (g.first < 0 || g.first % 3 != 0 || g.used < 0 || g.used > 6 ||
                g.score < 0 || g.best < g.score || g.lines < 0 || g.combo < 0 ||
                g.combo > g.lines || flags < 0 || flags > 7) return null;
            g.paused = (flags & 1) != 0;
            g.sound = (flags & 2) != 0;
            g.haptics = (flags & 4) != 0;
            for (int i = 0; i < 64; i++) {
                int v = f[9].charAt(i) - '0';
                if (v < 0 || v > COLORS) return null;
                g.cells[i] = v;
            }
            return g.fullLines() == 0 ? g : null;
        } catch (NumberFormatException badData) {
            return null;
        }
    }
}
