import java.util.Arrays;

public class TranspositionTable {
    public static final int BOUND_NONE = 0;
    public static final int BOUND_EXACT = 1;
    public static final int BOUND_LOWER = 2;
    public static final int BOUND_UPPER = 3;

    private long[] keys;
    private int[] moves;
    private short[] scores;
    private byte[] depths;
    private byte[] bounds;
    private int mask;
    private int size;

    public TranspositionTable(int sizeMb) {
        resize(sizeMb);
    }

    public void resize(int sizeMb) {
        long clampedMb = Math.max(1L, Math.min(1024L, sizeMb));
        long bytes = clampedMb * 1024L * 1024L;
        // 16 bytes per entry: 8 (key) + 4 (move) + 2 (score) + 1 (depth) + 1 (bound)
        long maxEntries = bytes / 16L;
        int pow2 = 1;
        while ((long) (pow2 << 1) <= maxEntries && (pow2 << 1) > 0) {
            pow2 <<= 1;
        }
        size = pow2;
        mask = size - 1;
        keys = new long[size];
        moves = new int[size];
        scores = new short[size];
        depths = new byte[size];
        bounds = new byte[size];
    }

    public void clear() {
        Arrays.fill(keys, 0L);
        Arrays.fill(moves, 0);
        Arrays.fill(scores, (short) 0);
        Arrays.fill(depths, (byte) 0);
        Arrays.fill(bounds, (byte) BOUND_NONE);
    }

    public int probeIndex(long key) {
        int idx = (int) (key & mask);
        if (keys[idx] == key && bounds[idx] != BOUND_NONE) {
            return idx;
        }
        return -1;
    }

    public int getMove(int idx) {
        return moves[idx];
    }

    public int getScore(int idx, int ply) {
        return scoreFromTT(scores[idx], ply);
    }

    public int getDepth(int idx) {
        return depths[idx] & 0xFF;
    }

    public int getBound(int idx) {
        return bounds[idx];
    }

    public void store(long key, int move, int score, int depth, int bound, int ply) {
        int idx = (int) (key & mask);
        boolean sameKey = (keys[idx] == key);
        if (!sameKey && bounds[idx] != BOUND_NONE && (depths[idx] & 0xFF) > depth) {
            // Keep deeper entry from a different position unless new entry is exact and close
            if (bound != BOUND_EXACT || (depths[idx] & 0xFF) - depth > 2) {
                return;
            }
        }

        int existingMove = sameKey ? moves[idx] : Move.NONE;
        keys[idx] = key;
        moves[idx] = (move != Move.NONE) ? move : existingMove;
        scores[idx] = (short) scoreToTT(score, ply);
        depths[idx] = (byte) Math.min(255, Math.max(0, depth));
        bounds[idx] = (byte) bound;
    }

    public int hashfullPermill() {
        int sample = Math.min(1000, size);
        int used = 0;
        for (int i = 0; i < sample; i++) {
            if (bounds[i] != BOUND_NONE) {
                used++;
            }
        }
        return (used * 1000) / sample;
    }

    private static int scoreToTT(int score, int ply) {
        if (score >= Search.MATE_THRESHOLD) {
            return score + ply;
        }
        if (score <= -Search.MATE_THRESHOLD) {
            return score - ply;
        }
        return score;
    }

    private static int scoreFromTT(int score, int ply) {
        if (score >= Search.MATE_THRESHOLD) {
            return score - ply;
        }
        if (score <= -Search.MATE_THRESHOLD) {
            return score + ply;
        }
        return score;
    }
}
