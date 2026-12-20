package io.github.rebehzat.fossblast;

import java.util.zip.CRC32;
import java.nio.charset.StandardCharsets;

/** All game decisions are made here. No clock, Android callbacks or graphics. */
final class Game {
    static final int SIZE = 8, COLORS = 7;
    final int[] cells = new int[64]; // Zero means vacant. Positive values are palette indices.
    final long seed;
    final boolean hyper;
    private long legacySquares; // Historical 1.1 combo validation only.
    private int[] tray; // All three Hyper IDs, including the used slots.
    boolean grace; // A Hyper streak has already used its one quiet move.
    private long first;
    private int used;
    private final Pieces.Shape[] hand = new Pieces.Shape[3];
    long score, best, lines;
    int combo;
    boolean paused, sound = true, haptics = true;

    Game(long seed) { this(seed,false); }

    Game(long seed,boolean hyper) {
        this(seed,hyper,false);
    }

    private Game(long seed,boolean hyper,boolean restoring) {
        this.seed=seed;
        this.hyper=hyper;
        if (hyper && !restoring) tray=HyperDealer.deal(seed,first,cells);
    }

    Game restart(long newSeed) {
        Game next = new Game(newSeed,hyper);
        next.best = best;
        next.sound = sound;
        next.haptics = haptics;
        return next;
    }

    long dealt() { return first + 3; }

    Pieces.Shape piece(int slot) {
        if (slot < 0 || slot >= 3 || (used & (1 << slot)) != 0) return null;
        if (hyper) return Pieces.ALL[tray[slot]];
        if (hand[slot] != null) return hand[slot];
        long index = first + slot;
        int size = Pieces.ALL.length;
        long period = (Integer.MAX_VALUE / size) * (long) size;
        long sequence = seed + index / period;
        int offset = (int) (index % period);
        int id = Pieces.at(sequence,offset);
        return hand[slot] = Pieces.ALL[id];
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

    /** Count crossing lines separately but remove their union once. */
    static final class Clears {
        final int mask;
        Clears(int mask) { this.mask=mask; }
        boolean contains(int i) { return cleared(mask,i); }
        int count() { return Integer.bitCount(mask); }
    }

    private Clears scan() { return new Clears(fullLines()); }

    Clears previewClears(int slot,int x,int y) {
        Pieces.Shape s = piece(slot);
        if (!fits(s, x, y)) return new Clears(0);
        stamp(s, x, y, 1);
        Clears clears=scan();
        stamp(s, x, y, 0);
        return clears;
    }

    int preview(int slot,int x,int y) { return previewClears(slot,x,y).mask; }

    static final class Move {
        final int[] beforeClear;
        final Clears clears;
        final int mask;
        final long points;
        Move(int[] beforeClear, Clears clears, long points) {
            this.beforeClear = beforeClear;
            this.clears=clears;
            this.mask = clears.mask;
            this.points = points;
        }
    }

    Move place(int slot, int x, int y) {
        Pieces.Shape s = piece(slot);
        if (paused || !fits(s, x, y)) return null;
        stamp(s, x, y, color(slot));
        Clears clears=scan();
        int n=Integer.bitCount(clears.mask);
        if (clears.count()>0) {
            combo++;
            grace=false;
        } else if (hyper && combo>0 && !grace) {
            grace=true;
        } else {
            combo=0;
            grace=false;
        }
        lines += n;
        long points = s.x.length + 10L * n * n * combo;
        score += points;
        best = Math.max(best, score);
        Move result = new Move(cells.clone(), clears, points);
        for (int i = 0; i < 64; i++) if (clears.contains(i)) cells[i] = 0;
        used |= 1 << slot;
        if (used == 7) {
            first += 3;
            if (hyper) tray=HyperDealer.deal(seed,first,cells);
            else java.util.Arrays.fill(hand, null);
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
        // Keep Classic byte-compatible with 1.0. Hyper uses a separate preference and format.
        if (hyper) data = "H2" + data.substring(1) + ":" + legacySquares + ":" + (grace ? 1 : 0)
                + ":" + tray[0] + ":" + tray[1] + ":" + tray[2];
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
        boolean legacy=f.length==13 && f[0].equals("H");
        boolean hyper=legacy || (f.length==16 && f[0].equals("H2"));
        if ((!hyper && (f.length!=11 || !f[0].equals("1"))) || f[9].length()!=64) return null;
        try {
            if (checksum(saved.substring(0, saved.lastIndexOf(':'))) != Long.parseLong(f[f.length-1])) return null;
            Game g = new Game(Long.parseLong(f[1]),hyper,true);
            if (hyper) {
                g.legacySquares=Long.parseLong(f[10]);
                if (g.legacySquares<0 || !(f[11].equals("0") || f[11].equals("1"))) return null;
                g.grace=f[11].equals("1");
            }
            g.first = Long.parseLong(f[2]);
            g.used = Integer.parseInt(f[3]);
            g.score = Long.parseLong(f[4]);
            g.best = Long.parseLong(f[5]);
            g.lines = Long.parseLong(f[6]);
            g.combo = Integer.parseInt(f[7]);
            int flags = Integer.parseInt(f[8]);
            if (g.first < 0 || g.first > Long.MAX_VALUE-3 || g.first % 3 != 0 || g.used < 0 || g.used > 6 ||
                g.score < 0 || g.best < g.score || g.lines < 0 || g.combo < 0 ||
                g.combo > g.lines+g.legacySquares || (g.grace && g.combo==0) || flags < 0 || flags > 7) return null;
            if (hyper) {
                g.tray=new int[3];
                for (int i=0;i<3;i++) {
                    int id=legacy ? Pieces.legacyHyperAt(g.seed,g.first+i) : Integer.parseInt(f[12+i]);
                    if (id<0 || id>=Pieces.ALL.length) return null;
                    g.tray[i]=id;
                }
            }
            g.paused = (flags & 1) != 0;
            g.sound = (flags & 2) != 0;
            g.haptics = (flags & 4) != 0;
            for (int i = 0; i < 64; i++) {
                int v = f[9].charAt(i) - '0';
                if (v < 0 || v > COLORS) return null;
                g.cells[i] = v;
            }
            return g.scan().count()==0 ? g : null;
        } catch (NumberFormatException badData) {
            return null;
        }
    }
}
