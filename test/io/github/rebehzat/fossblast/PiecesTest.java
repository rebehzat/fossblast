package io.github.rebehzat.fossblast;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Dependency-free executable test for {@link Pieces}. Run with:
 * {@code java -cp <classes> io.github.rebehzat.fossblast.PiecesTest}.
 * Any failed check throws {@link AssertionError}.
 */
public final class PiecesTest {

    private static final long[] SEEDS = {
        0L, 1L, -1L, 2L, 3L, 7L, 42L, -42L,
        123456789L, 0x123456789ABCDEFL, 0x5DEECE66DL,
        Long.MIN_VALUE, Long.MAX_VALUE
    };

    private static final String[] COLOR_WORDS = {
        "red", "blue", "green", "yellow", "orange", "purple",
        "pink", "black", "white", "gray", "grey", "brown", "cyan", "magenta"
    };

    private static final String[] DIRECTION_WORDS = {
        " horizontal", " vertical", " up", " down", " left", " right", " wide", " tall"
    };

    private PiecesTest() {
        // Test runner.
    }

    public static void main(String[] args) {
        testCatalog();
        testBagFairness();
        testDeterminismAndRandomAccess();
        testVariation();
        testLargeAndInvalidDrawIndices();
        System.out.println("PiecesTest passed: " + Pieces.ALL.length
            + " shapes; catalog, bag fairness, determinism and variation all OK.");
    }

    private static void testCatalog() {
        final Pieces.Shape[] all = Pieces.ALL;
        check(all != null, "ALL must not be null");
        check(all.length >= 24, "catalog is too small: " + all.length);
        check(all.length <= 64, "catalog is unexpectedly large: " + all.length);

        final Set<String> names = new HashSet<String>();
        final Set<String> geometries = new HashSet<String>();

        int small = 0;
        int medium = 0;
        int large = 0;
        int horizontalBars = 0;
        int verticalBars = 0;
        int smallLs = 0;
        int mediumLs = 0;
        int bigLs = 0;
        int squares = 0;
        int pluses = 0;
        int stairs = 0;
        int oriented = 0;
        int symmetric = 0;
        boolean tDown = false;
        boolean tUp = false;
        boolean tLeft = false;
        boolean tRight = false;
        boolean zHorizontal = false;
        boolean zVertical = false;
        boolean sHorizontal = false;
        boolean sVertical = false;
        boolean reachesFive = false;
        boolean hasNine = false;

        final int[] dx = {1, -1, 0, 0};
        final int[] dy = {0, 0, 1, -1};

        for (int i = 0; i < all.length; i++) {
            final Pieces.Shape shape = all[i];
            final String where = "shape " + i;
            check(shape != null, where + " is null");

            // Label checks: short English, unique, no color data, orientation stated.
            check(shape.name != null, where + " has a null name");
            final String name = shape.name;
            final String lower = name.toLowerCase(Locale.ROOT);
            check(!name.isEmpty() && name.equals(name.trim()),
                where + " has an empty or untrimmed name");
            check(name.length() <= 48, where + " name is too long: " + name);
            check(name.matches("[A-Za-z0-9 ,]+"),
                where + " name has unexpected characters: " + name);
            check(!name.contains("  "), where + " name has repeated spaces: " + name);
            check(names.add(lower), "duplicate shape name: " + name);
            for (int c = 0; c < COLOR_WORDS.length; c++) {
                check(!lower.matches(".*\\b" + COLOR_WORDS[c] + "\\b.*"),
                    where + " name mentions a color: " + name);
            }

            boolean hasDirection = false;
            for (int d = 0; d < DIRECTION_WORDS.length; d++) {
                if (lower.contains(DIRECTION_WORDS[d])) {
                    hasDirection = true;
                    break;
                }
            }
            if (hasDirection) {
                oriented++;
            } else {
                check(lower.equals("single") || lower.equals("square of 4")
                        || lower.equals("big square of 9")
                        || lower.equals("plus of 5"),
                    where + " label must state its orientation: " + name);
                symmetric++;
            }

            // Bounding box and coordinate checks.
            check(shape.w >= 1 && shape.w <= 5, where + " width is outside 1..5: " + shape.w);
            check(shape.h >= 1 && shape.h <= 5, where + " height is outside 1..5: " + shape.h);
            if (shape.w == 5 || shape.h == 5) {
                reachesFive = true;
            }
            check(shape.x != null && shape.y != null, where + " coordinate arrays must not be null");
            check(shape.x.length == shape.y.length, where + " x/y length mismatch");
            final int area = shape.x.length;
            check(area >= 1, where + " should have at least one cell: " + name);
            check(area <= shape.w * shape.h, where + " has too many cells: " + area);

            final boolean[][] cells = new boolean[shape.h][shape.w];
            int minX = Integer.MAX_VALUE;
            int maxX = -1;
            int minY = Integer.MAX_VALUE;
            int maxY = -1;
            for (int c = 0; c < area; c++) {
                final int x = shape.x[c];
                final int y = shape.y[c];
                check(x >= 0 && x < shape.w,
                    where + " x is out of bounds at cell " + c + ": " + x);
                check(y >= 0 && y < shape.h,
                    where + " y is out of bounds at cell " + c + ": " + y);
                check(!cells[y][x],
                    where + " has a duplicate cell (" + x + "," + y + "): " + name);
                cells[y][x] = true;
                if (x < minX) {
                    minX = x;
                }
                if (x > maxX) {
                    maxX = x;
                }
                if (y < minY) {
                    minY = y;
                }
                if (y > maxY) {
                    maxY = y;
                }
            }
            check(minX == 0 && maxX == shape.w - 1,
                where + " is not tightly normalized horizontally: " + name);
            check(minY == 0 && maxY == shape.h - 1,
                where + " is not tightly normalized vertically: " + name);

            // Orthogonal connectivity via breadth-first search from the first cell.
            final boolean[][] reached = new boolean[shape.h][shape.w];
            final int[] queue = new int[area];
            int head = 0;
            int tail = 0;
            reached[shape.y[0]][shape.x[0]] = true;
            queue[tail++] = shape.y[0] * shape.w + shape.x[0];
            while (head < tail) {
                final int cell = queue[head++];
                final int cx = cell % shape.w;
                final int cy = cell / shape.w;
                for (int d = 0; d < 4; d++) {
                    final int nx = cx + dx[d];
                    final int ny = cy + dy[d];
                    if (nx >= 0 && nx < shape.w && ny >= 0 && ny < shape.h
                            && cells[ny][nx] && !reached[ny][nx]) {
                        reached[ny][nx] = true;
                        queue[tail++] = ny * shape.w + nx;
                    }
                }
            }
            check(tail == area, where + " is not orthogonally connected: " + name);

            // Geometry key in the normalized bounding box catches duplicate shapes.
            final StringBuilder key = new StringBuilder();
            key.append(shape.w).append('x').append(shape.h).append(':');
            for (int y = 0; y < shape.h; y++) {
                for (int x = 0; x < shape.w; x++) {
                    if (cells[y][x]) {
                        key.append(y * shape.w + x).append(',');
                    }
                }
            }
            check(geometries.add(key.toString()), where + " duplicates another shape: " + name);

            if (area <= 3) {
                small++;
            } else if (area == 4) {
                medium++;
            } else {
                large++;
            }
            if (area == 9) {
                hasNine = true;
            }

            // Family and orientation coverage.
            if (lower.startsWith("bar of ") && lower.endsWith(", horizontal")) {
                horizontalBars++;
            }
            if (lower.startsWith("bar of ") && lower.endsWith(", vertical")) {
                verticalBars++;
            }
            if (lower.startsWith("small l,")) {
                smallLs++;
            }
            if (lower.startsWith("l of 4,")) {
                mediumLs++;
            }
            if (lower.startsWith("big l,")) {
                bigLs++;
            }
            if (lower.contains("square")) {
                squares++;
            }
            if (lower.startsWith("plus of ")) {
                pluses++;
            }
            if (lower.startsWith("stairs of ")) {
                stairs++;
            }
            if (lower.equals("t of 4, stem down")) {
                tDown = true;
            }
            if (lower.equals("t of 4, stem up")) {
                tUp = true;
            }
            if (lower.equals("t of 4, stem left")) {
                tLeft = true;
            }
            if (lower.equals("t of 4, stem right")) {
                tRight = true;
            }
            if (lower.equals("z of 4, horizontal")) {
                zHorizontal = true;
            }
            if (lower.equals("z of 4, vertical")) {
                zVertical = true;
            }
            if (lower.equals("s of 4, horizontal")) {
                sHorizontal = true;
            }
            if (lower.equals("s of 4, vertical")) {
                sVertical = true;
            }
        }

        check(small >= 6, "need a useful number of small shapes, got " + small);
        check(medium >= 12, "need a useful number of medium shapes, got " + medium);
        check(large >= 6, "need a useful number of large shapes, got " + large);
        check(large * 100 <= all.length * 35,
            "large shapes should be occasional, got " + large + " of " + all.length);
        check(horizontalBars >= 2 && verticalBars >= 2,
            "bars must include both orientations");
        check(smallLs >= 2 && mediumLs >= 4 && bigLs >= 1,
            "L shapes should vary in size and orientation");
        check(tDown && tUp && tLeft && tRight,
            "T shapes must cover all four stem directions");
        check(zHorizontal && zVertical && sHorizontal && sVertical,
            "Z and S shapes must cover both orientations");
        check(squares >= 2 && pluses >= 1 && stairs >= 2,
            "catalog needs squares, plus and stair shapes");
        check(reachesFive, "catalog should use the full maximum dimension of 5");
        check(hasNine, "catalog should include a large 3x3 square");
        check(symmetric <= 4, "only fully symmetric shapes may omit orientation: " + symmetric);
        check(oriented >= all.length - 4, "labels should state orientations: " + oriented);
    }

    private static void testBagFairness() {
        final int n = Pieces.ALL.length;
        final int bagsPerSeed = 10;
        for (int s = 0; s < SEEDS.length; s++) {
            final long seed = SEEDS[s];
            for (int bag = 0; bag < bagsPerSeed; bag++) {
                final boolean[] seen = new boolean[n];
                final int firstDraw = bag * n;
                for (int i = 0; i < n; i++) {
                    final int drawIndex = firstDraw + i;
                    final int shape = Pieces.at(seed, drawIndex);
                    check(shape >= 0 && shape < n,
                        "at(" + seed + ", " + drawIndex + ") returned out-of-range index " + shape);
                    check(!seen[shape],
                        "shape " + shape + " repeated in bag " + bag + " for seed " + seed);
                    seen[shape] = true;
                }
            }
        }
    }

    private static void testDeterminismAndRandomAccess() {
        final int n = Pieces.ALL.length;
        final int span = 5 * n + 7;
        for (int s = 0; s < SEEDS.length; s++) {
            final long seed = SEEDS[s];
            final int[] forward = new int[span];
            for (int i = 0; i < span; i++) {
                forward[i] = Pieces.at(seed, i);
            }
            for (int i = 0; i < span; i++) {
                check(Pieces.at(seed, i) == forward[i],
                    "repeat call changed at(" + seed + ", " + i + ")");
            }
            for (int i = span - 1; i >= 0; i--) {
                Pieces.at(seed ^ Long.MIN_VALUE, 1000 + i);
                check(Pieces.at(seed, i) == forward[i],
                    "unrelated draws changed at(" + seed + ", " + i + ")");
            }
            for (int i = 0; i < span; i += 5) {
                Pieces.at(~seed, 777777 + i);
                check(Pieces.at(seed, i) == forward[i],
                    "interleaved draws changed at(" + seed + ", " + i + ")");
            }
        }
    }

    private static void testVariation() {
        final int n = Pieces.ALL.length;

        // Many seeds should produce different first-bag permutations.
        final int permutationSeeds = 64;
        final Set<String> firstBagPermutations = new HashSet<String>();
        for (int seed = 0; seed < permutationSeeds; seed++) {
            firstBagPermutations.add(bagKey(seed, 0, n));
        }
        check(firstBagPermutations.size() >= 60,
            "first bags barely vary across seeds: " + firstBagPermutations.size()
                + " of " + permutationSeeds);

        // Consecutive bags for one seed should reshuffle, including their opening draw.
        final int bags = 16;
        for (int s = 0; s < SEEDS.length; s++) {
            final long seed = SEEDS[s];
            final String[] keys = new String[bags];
            final boolean[] firstSeen = new boolean[n];
            final Set<String> distinctBags = new HashSet<String>();
            int distinctFirsts = 0;
            for (int bag = 0; bag < bags; bag++) {
                keys[bag] = bagKey(seed, bag, n);
                distinctBags.add(keys[bag]);
                final int first = Pieces.at(seed, bag * n);
                if (!firstSeen[first]) {
                    firstSeen[first] = true;
                    distinctFirsts++;
                }
                if (bag > 0) {
                    check(!keys[bag].equals(keys[bag - 1]),
                        "adjacent bags are identical for seed " + seed + " at bag " + bag);
                }
            }
            check(distinctBags.size() >= 12,
                "bags barely vary for seed " + seed + ": " + distinctBags.size() + " of " + bags);
            check(distinctFirsts >= 8,
                "bag opening shapes barely vary for seed " + seed + ": " + distinctFirsts);
        }

        // Over enough seeds, every catalog shape should appear as an opening draw.
        final int seeds = 512;
        final int[] openings = new int[n];
        for (int seed = 0; seed < seeds; seed++) {
            openings[Pieces.at(seed, 0)]++;
        }
        for (int i = 0; i < n; i++) {
            check(openings[i] > 0,
                "shape " + i + " (" + Pieces.ALL[i].name + ") never opened in " + seeds + " seeds");
        }
    }

    private static void testLargeAndInvalidDrawIndices() {
        final int n = Pieces.ALL.length;
        final int[] draws = {
            560, 1000, 1000000, 123456789, 1000000000, Integer.MAX_VALUE - 1, Integer.MAX_VALUE
        };
        final int topBag = Integer.MAX_VALUE / n - 1;
        final int topBagStart = topBag * n;

        for (int s = 0; s < SEEDS.length; s++) {
            final long seed = SEEDS[s];
            for (int d = 0; d < draws.length; d++) {
                final int index = Pieces.at(seed, draws[d]);
                check(index >= 0 && index < n,
                    "large draw at(" + seed + ", " + draws[d] + ") returned " + index);
                check(Pieces.at(seed, draws[d]) == index,
                    "large draw is not repeatable at(" + seed + ", " + draws[d] + ")");
            }

            // The last complete bag below Integer.MAX_VALUE must still be fair.
            final boolean[] seen = new boolean[n];
            for (int i = 0; i < n; i++) {
                final int drawIndex = topBagStart + i;
                final int shape = Pieces.at(seed, drawIndex);
                check(shape >= 0 && shape < n,
                    "top bag draw at(" + seed + ", " + drawIndex + ") returned " + shape);
                check(!seen[shape],
                    "shape " + shape + " repeated in top bag for seed " + seed);
                seen[shape] = true;
            }

            expectIllegalArgument(seed, -1);
            expectIllegalArgument(seed, -n);
            expectIllegalArgument(seed, Integer.MIN_VALUE);
        }
    }

    private static String bagKey(long seed, int bag, int n) {
        final StringBuilder key = new StringBuilder(n * 3);
        final int start = bag * n;
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                key.append(',');
            }
            key.append(Pieces.at(seed, start + i));
        }
        return key.toString();
    }

    private static void expectIllegalArgument(long seed, int drawIndex) {
        try {
            Pieces.at(seed, drawIndex);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("at(" + seed + ", " + drawIndex
            + ") should reject a negative drawIndex");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
