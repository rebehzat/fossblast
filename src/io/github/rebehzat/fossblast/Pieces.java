package io.github.rebehzat.fossblast;

/**
 * Fixed-orientation shape catalog and deterministic shuffled-bag draw for the
 * 8x8 puzzle. Shapes contain no color information; callers choose their own
 * styling from the shape index.
 */
public final class Pieces {

    /** All puzzle shapes. In Classic, each consecutive block of ALL.length draws is a bag. */
    public static final Shape[] ALL = buildCatalog();

    // Frozen 1.1 index mapping, used only to recover an already dealt tray.
    private static final int[] LEGACY = {0,0,0, 1,1,1,2,2,2, 3,3,3,4,4,4, 5,6,7,8, 11,11,11, 9,10};

    static int legacyHyperAt(long seed,long index) {
        long period=(Integer.MAX_VALUE/LEGACY.length)*(long)LEGACY.length;
        return LEGACY[shuffle(seed+index/period,(int)(index%period),LEGACY.length)];
    }

    static int[] candidates(long seed,long first) {
        return shuffled(seed ^ mix64(first + GAMMA),ALL.length);
    }

    private static final long GAMMA = 0x9E3779B97F4A7C15L;

    /** One fixed-orientation polyomino in its normalized, top-left bounding box. */
    public static final class Shape {
        public final String name;
        public final int w;
        public final int h;
        public final int[] x;
        public final int[] y;

        private Shape(String name, int w, int h, int[] x, int[] y) {
            this.name = name;
            this.w = w;
            this.h = h;
            this.x = x;
            this.y = y;
        }
    }

    private Pieces() {
        // Utility class.
    }

    /**
     * Returns the shape index for a draw. Draws are grouped into bags of
     * {@code ALL.length}; every bag is a fresh permutation of all shapes.
     *
     * @param seed      sequence seed
     * @param drawIndex zero-based draw number
     * @return an index into {@link #ALL}
     * @throws IllegalArgumentException if {@code drawIndex} is negative
     */
    public static int at(long seed, int drawIndex) {
        return shuffle(seed,drawIndex,ALL.length);
    }

    private static int shuffle(long seed,int drawIndex,int n) {
        if (drawIndex < 0) {
            throw new IllegalArgumentException("drawIndex must not be negative: " + drawIndex);
        }

        final int bagIndex = drawIndex / n;
        return shuffled(seed ^ mix64((long) bagIndex + GAMMA),n)[drawIndex % n];
    }

    private static int[] shuffled(long stream,int n) {

        final int[] order = new int[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }

        // Each bag gets its own SplitMix64 stream derived only from seed and bagIndex.
        final long[] state = new long[] {
            mix64(stream)
        };

        // Fisher-Yates shuffle: uniform over all permutations of the catalog.
        for (int i = n - 1; i > 0; i--) {
            final int j = nextInt(state, i + 1);
            final int swap = order[i];
            order[i] = order[j];
            order[j] = swap;
        }
        return order;
    }

    private static int nextInt(long[] state, int bound) {
        int bits;
        int value;
        do {
            state[0] += GAMMA;
            bits = (int) (mix64(state[0]) >>> 33);
            value = bits % bound;
        } while (bits - value + (bound - 1) < 0);
        return value;
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static Shape[] buildCatalog() {
        return new Shape[] {
            // Small pieces: 1-3 cells.
            shape("Single", "#"),
            shape("Bar of 2, horizontal", "##"),
            shape("Bar of 2, vertical", "#", "#"),
            shape("Bar of 3, horizontal", "###"),
            shape("Bar of 3, vertical", "#", "#", "#"),
            shape("Small L, arms right and down", "##", "#."),
            shape("Small L, arms left and down", "##", ".#"),
            shape("Small L, arms right and up", "#.", "##"),
            shape("Small L, arms left and up", ".#", "##"),

            // Medium pieces: 4 cells.
            shape("Bar of 4, horizontal", "####"),
            shape("Bar of 4, vertical", "#", "#", "#", "#"),
            shape("Square of 4", "##", "##"),
            shape("T of 4, stem down", "###", ".#."),
            shape("T of 4, stem up", ".#.", "###"),
            shape("T of 4, stem right", "#.", "##", "#."),
            shape("T of 4, stem left", ".#", "##", ".#"),
            shape("Z of 4, horizontal", "##.", ".##"),
            shape("S of 4, horizontal", ".##", "##."),
            shape("Z of 4, vertical", ".#", "##", "#."),
            shape("S of 4, vertical", "#.", "##", ".#"),
            shape("L of 4, long arm down, short foot right", "##", "#.", "#."),
            shape("L of 4, long arm down, short foot left", "##", ".#", ".#"),
            shape("L of 4, long arm up, short foot right", "#.", "#.", "##"),
            shape("L of 4, long arm up, short foot left", ".#", ".#", "##"),
            shape("L of 4, long arm right, short foot down", "###", "#.."),
            shape("L of 4, long arm left, short foot up", "..#", "###"),

            // Large pieces: 5-9 cells, kept to roughly a quarter of the bag.
            shape("Bar of 5, horizontal", "#####"),
            shape("Bar of 5, vertical", "#", "#", "#", "#", "#"),
            shape("Rectangle of 6, wide", "###", "###"),
            shape("Rectangle of 6, tall", "##", "##", "##"),
            shape("Big square of 9", "###", "###", "###"),
            shape("Plus of 5", ".#.", "###", ".#."),
            shape("Big L, long arm up, short foot right", "#..", "#..", "###"),
            shape("Big L, long arm right, short foot down", "###", "#..", "#.."),
            shape("Stairs of 5, stepping down right", "#..", "##.", ".##"),
            shape("Stairs of 5, stepping down left", "..#", ".##", "##.")
        };
    }

    private static Shape shape(String name, String... rows) {
        final int h = rows.length;
        final int w = rows[0].length();
        int cells = 0;
        for (int rowIndex = 0; rowIndex < h; rowIndex++) {
            final String row = rows[rowIndex];
            if (row.length() != w) {
                throw new IllegalArgumentException("Jagged pattern for " + name);
            }
            for (int column = 0; column < w; column++) {
                final char c = row.charAt(column);
                if (c == '#') {
                    cells++;
                } else if (c != '.') {
                    throw new IllegalArgumentException("Invalid pattern character for " + name);
                }
            }
        }

        // Reading rows top-to-bottom, left-to-right keeps coordinates y-then-x sorted.
        final int[] xs = new int[cells];
        final int[] ys = new int[cells];
        int i = 0;
        for (int y = 0; y < h; y++) {
            final String row = rows[y];
            for (int x = 0; x < w; x++) {
                if (row.charAt(x) == '#') {
                    xs[i] = x;
                    ys[i] = y;
                    i++;
                }
            }
        }
        return new Shape(name, w, h, xs, ys);
    }
}
