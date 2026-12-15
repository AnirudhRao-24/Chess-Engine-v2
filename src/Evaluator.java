public class Evaluator {
    public static final int PAWN = 100;
    public static final int KNIGHT = 320;
    public static final int BISHOP = 330;
    public static final int ROOK = 500;
    public static final int QUEEN = 900;

    private static final int MAX_PHASE = 24;
    private static final int[] PHASE_WEIGHT = {0, 0, 1, 1, 2, 4, 0};

    private static final int[] MG_VALUE = {0, 82, 337, 365, 477, 1025, 0};
    private static final int[] EG_VALUE = {0, 94, 281, 297, 512, 936, 0};

    private static final int BISHOP_PAIR_MG = 28;
    private static final int BISHOP_PAIR_EG = 42;
    private static final int DOUBLED_PAWN_MG = -10;
    private static final int DOUBLED_PAWN_EG = -16;
    private static final int ISOLATED_PAWN_MG = -12;
    private static final int ISOLATED_PAWN_EG = -16;

    private static final int[] PASSED_MG = {0, 5, 10, 18, 32, 55, 95, 0};
    private static final int[] PASSED_EG = {0, 10, 20, 35, 60, 100, 160, 0};

    private static final int ROOK_OPEN_MG = 20;
    private static final int ROOK_OPEN_EG = 10;
    private static final int ROOK_SEMIOPEN_MG = 10;
    private static final int ROOK_SEMIOPEN_EG = 5;
    private static final int ROOK_7TH_MG = 16;
    private static final int ROOK_7TH_EG = 22;

    private static final int SHIELD_CLOSE_MG = 12;
    private static final int SHIELD_FAR_MG = 6;
    private static final int KING_OPEN_FILE_MG = -14;

    // Row 0 = rank 8, row 7 = rank 1 (White perspective). Black mirrors via [7 - r][c].
    private static final int[][] MG_PAWN = {
        {  0,   0,   0,   0,   0,   0,   0,   0},
        { 98, 134,  61,  95,  68, 126,  34, -11},
        { -6,   7,  26,  31,  65,  56,  25, -20},
        {-14,  13,   6,  21,  23,  12,  17, -23},
        {-27,  -2,  -5,  12,  17,   6,  10, -25},
        {-26,  -4,  -4, -10,   3,   3,  33, -12},
        {-35,  -1, -20, -23, -15,  24,  38, -22},
        {  0,   0,   0,   0,   0,   0,   0,   0}
    };

    private static final int[][] EG_PAWN = {
        {  0,   0,   0,   0,   0,   0,   0,   0},
        {178, 173, 158, 134, 147, 132, 165, 187},
        { 94, 100,  85,  67,  56,  53,  82,  84},
        { 32,  24,  13,   5,  -2,   4,  17,  17},
        { 13,   9,  -3,  -7,  -7,  -8,   3,  -1},
        {  4,   7,  -6,   1,   0,  -5,  -1,  -8},
        { 13,   8,   8,  10,  13,   0,   2,  -7},
        {  0,   0,   0,   0,   0,   0,   0,   0}
    };

    private static final int[][] MG_KNIGHT = {
        {-167, -89, -34, -49,  61, -97, -15, -107},
        { -73, -41,  72,  36,  23,  62,   7,  -17},
        { -47,  60,  37,  65,  84, 129,  73,   44},
        {  -9,  17,  19,  53,  37,  69,  18,   22},
        { -13,   4,  16,  13,  28,  19,  21,   -8},
        { -23,  -9,  12,  10,  19,  17,  25,  -16},
        { -29, -53, -12,  -3,  -1,  18, -14,  -19},
        {-105, -21, -58, -33, -17, -28, -19,  -23}
    };

    private static final int[][] EG_KNIGHT = {
        {-58, -38, -13, -28, -31, -27, -63, -99},
        {-25,  -8, -25,  -2,  -9, -25, -24, -52},
        {-24, -20,  10,   9,  -1,  -9, -19, -41},
        {-17,   3,  22,  22,  22,  11,   8, -18},
        {-18,  -6,  16,  25,  16,  17,   4, -18},
        {-23,  -3,  -1,  15,  10,  -3, -20, -22},
        {-42, -20, -10,  -5,  -2, -20, -23, -44},
        {-29, -51, -23, -15, -22, -18, -50, -64}
    };

    private static final int[][] MG_BISHOP = {
        {-29,   4, -82, -37, -25, -42,   7,  -8},
        {-26,  16, -18, -13,  30,  59,  18, -47},
        {-16,  37,  43,  40,  35,  50,  37,  -2},
        { -4,   5,  19,  50,  37,  37,   7,  -2},
        { -6,  13,  13,  26,  34,  12,  10,   4},
        {  0,  15,  15,  15,  14,  27,  18,  10},
        {  4,  15,  16,   0,   7,  21,  33,   1},
        {-33,  -3, -14, -21, -13, -12, -39, -21}
    };

    private static final int[][] EG_BISHOP = {
        {-14, -21, -11,  -8, -7,  -9, -17, -24},
        { -8,  -4,   7, -12, -3, -13,  -4, -14},
        {  2,  -8,   0,  -1, -2,   6,   0,   4},
        { -3,   9,  12,   9, 14,  10,   3,   2},
        { -6,   3,  13,  19,  7,  10,  -3,  -9},
        {-12,  -3,   8,  10, 13,   3,  -7, -15},
        {-14, -18,  -7,  -1,  4,  -9, -15, -27},
        {-23,  -9, -23,  -5, -9, -16,  -5, -17}
    };

    private static final int[][] MG_ROOK = {
        { 32,  42,  32,  51, 63,  9,  31,  43},
        { 27,  32,  58,  62, 80, 67,  26,  44},
        { -5,  19,  26,  36, 17, 45,  61,  16},
        {-24, -11,   7,  26, 24, 35,  -8, -20},
        {-36, -26, -12,  -1,  9, -7,   6, -23},
        {-45, -25, -16, -17,  3,  0,  -5, -33},
        {-44, -16, -20,  -9, -1, 11,  -6, -71},
        {-19, -13,   1,  17, 16,  7, -37, -26}
    };

    private static final int[][] EG_ROOK = {
        {13, 10, 18, 15, 12,  12,   8,   5},
        {11, 13, 13, 11, -3,   3,   8,   3},
        { 7,  7,  7,  5,  4,  -3,  -5,  -3},
        { 4,  3, 13,  1,  2,   1,  -1,   2},
        { 3,  5,  8,  4, -5,  -6,  -8, -11},
        {-4,  0, -5, -1, -7, -12,  -8, -16},
        {-6, -6,  0,  2, -9,  -9, -11,  -3},
        {-9,  2,  3, -1, -5, -13,   4, -20}
    };

    private static final int[][] MG_QUEEN = {
        {-28,   0,  29,  12,  59,  44,  43,  45},
        {-24, -39,  -5,   1, -16,  57,  28,  54},
        {-13, -17,   7,   8,  29,  56,  47,  57},
        {-27, -27, -16, -16,  -1,  17,  -2,   1},
        { -9, -26,  -9, -10,  -2,  -4,   3,  -3},
        {-14,   2, -11,  -2,  -5,   2,  14,   5},
        {-35,  -8,  11,   2,   8,  15,  -3,   1},
        { -1, -18,  -9,  10, -15, -25, -31, -50}
    };

    private static final int[][] EG_QUEEN = {
        { -9,  22,  22,  27,  27,  19,  10,  20},
        {-17,  20,  32,  41,  58,  25,  30,   0},
        {-20,   6,   9,  49,  47,  35,  19,   9},
        {  3,  22,  24,  45,  57,  40,  57,  36},
        {-18,  28,  19,  47,  31,  34,  39,  23},
        {-16, -27,  15,   6,   9,  17,  10,   5},
        {-22, -23, -30, -16, -16, -23, -36, -32},
        {-33, -28, -22, -43,  -5, -32, -20, -41}
    };

    private static final int[][] MG_KING = {
        {-65,  23,  16, -15, -56, -34,   2,  13},
        { 29,  -1, -20,  -7,  -8,  -4, -38, -29},
        { -9,  24,   2, -16, -20,   6,  22, -22},
        {-17, -20, -12, -27, -30, -25, -14, -36},
        {-49,  -1, -27, -39, -46, -44, -33, -51},
        {-14, -14, -22, -46, -44, -30, -15, -27},
        {  1,   7,  -8, -64, -43, -16,   9,   8},
        {-15,  36,  12, -54,   8, -28,  24,  14}
    };

    private static final int[][] EG_KING = {
        {-74, -35, -18, -18, -11,  15,   4, -17},
        {-12,  17,  14,  17,  17,  38,  23,  11},
        { 10,  17,  23,  15,  20,  45,  44,  13},
        { -8,  22,  24,  27,  26,  33,  26,   3},
        {-18,  -4,  21,  24,  27,  23,   9, -11},
        {-19,  -3,  11,  21,  23,  16,   7,  -9},
        {-27, -11,   4,  13,  14,   4,  -5, -17},
        {-53, -33, -12,  -1, -11, -14, -39, -58}
    };

    private static final int[][][] MG_TABLES = {
        null, MG_PAWN, MG_KNIGHT, MG_BISHOP, MG_ROOK, MG_QUEEN, MG_KING
    };

    private static final int[][][] EG_TABLES = {
        null, EG_PAWN, EG_KNIGHT, EG_BISHOP, EG_ROOK, EG_QUEEN, EG_KING
    };

    public static int pieceValue(int piece) {
        return switch (Math.abs(piece)) {
            case Board.WP -> PAWN;
            case Board.WN -> KNIGHT;
            case Board.WB -> BISHOP;
            case Board.WR -> ROOK;
            case Board.WQ -> QUEEN;
            default -> 0;
        };
    }

    public static int evaluate(Board board) {
        int mgWhite = 0;
        int egWhite = 0;
        int phase = 0;

        int whiteBishops = 0;
        int blackBishops = 0;

        int[] wpCount = new int[8];
        int[] bpCount = new int[8];
        int[] wpMaxRow = {-1, -1, -1, -1, -1, -1, -1, -1};
        int[] bpMinRow = {8, 8, 8, 8, 8, 8, 8, 8};

        for (int sq = 0; sq < 64; sq++) {
            int piece = board.squares[sq];
            if (piece == Board.EMPTY) continue;

            int r = sq >>> 3;
            int c = sq & 7;
            int type = Math.abs(piece);
            phase += PHASE_WEIGHT[type];

            int tableRow = (piece > 0) ? r : (7 - r);
            int mg = MG_VALUE[type] + MG_TABLES[type][tableRow][c];
            int eg = EG_VALUE[type] + EG_TABLES[type][tableRow][c];

            if (piece > 0) {
                mgWhite += mg;
                egWhite += eg;
                if (type == Board.WP) {
                    wpCount[c]++;
                    if (r > wpMaxRow[c]) wpMaxRow[c] = r;
                } else if (type == Board.WB) {
                    whiteBishops++;
                }
            } else {
                mgWhite -= mg;
                egWhite -= eg;
                if (type == Board.WP) {
                    bpCount[c]++;
                    if (r < bpMinRow[c]) bpMinRow[c] = r;
                } else if (type == Board.WB) {
                    blackBishops++;
                }
            }
        }

        if (whiteBishops >= 2) {
            mgWhite += BISHOP_PAIR_MG;
            egWhite += BISHOP_PAIR_EG;
        }
        if (blackBishops >= 2) {
            mgWhite -= BISHOP_PAIR_MG;
            egWhite -= BISHOP_PAIR_EG;
        }

        // Doubled and isolated pawns
        for (int c = 0; c < 8; c++) {
            if (wpCount[c] > 1) {
                mgWhite += (wpCount[c] - 1) * DOUBLED_PAWN_MG;
                egWhite += (wpCount[c] - 1) * DOUBLED_PAWN_EG;
            }
            if (bpCount[c] > 1) {
                mgWhite -= (bpCount[c] - 1) * DOUBLED_PAWN_MG;
                egWhite -= (bpCount[c] - 1) * DOUBLED_PAWN_EG;
            }

            if (wpCount[c] > 0 && (c == 0 || wpCount[c - 1] == 0) && (c == 7 || wpCount[c + 1] == 0)) {
                mgWhite += wpCount[c] * ISOLATED_PAWN_MG;
                egWhite += wpCount[c] * ISOLATED_PAWN_EG;
            }
            if (bpCount[c] > 0 && (c == 0 || bpCount[c - 1] == 0) && (c == 7 || bpCount[c + 1] == 0)) {
                mgWhite -= bpCount[c] * ISOLATED_PAWN_MG;
                egWhite -= bpCount[c] * ISOLATED_PAWN_EG;
            }
        }

        // Passed pawns and rook file/7th-rank bonuses
        for (int sq = 0; sq < 64; sq++) {
            int piece = board.squares[sq];
            if (piece == Board.EMPTY) continue;

            int r = sq >>> 3;
            int c = sq & 7;
            if (piece == Board.WP) {
                if (isPassedWhite(r, c, bpMinRow)) {
                    int rank = 7 - r;
                    mgWhite += PASSED_MG[rank];
                    egWhite += PASSED_EG[rank];
                }
            } else if (piece == Board.BP) {
                if (isPassedBlack(r, c, wpMaxRow)) {
                    int rank = r;
                    mgWhite -= PASSED_MG[rank];
                    egWhite -= PASSED_EG[rank];
                }
            } else if (piece == Board.WR) {
                if (wpCount[c] == 0) {
                    if (bpCount[c] == 0) {
                        mgWhite += ROOK_OPEN_MG;
                        egWhite += ROOK_OPEN_EG;
                    } else {
                        mgWhite += ROOK_SEMIOPEN_MG;
                        egWhite += ROOK_SEMIOPEN_EG;
                    }
                }
                if (r == 1) {
                    mgWhite += ROOK_7TH_MG;
                    egWhite += ROOK_7TH_EG;
                }
            } else if (piece == Board.BR) {
                if (bpCount[c] == 0) {
                    if (wpCount[c] == 0) {
                        mgWhite -= ROOK_OPEN_MG;
                        egWhite -= ROOK_OPEN_EG;
                    } else {
                        mgWhite -= ROOK_SEMIOPEN_MG;
                        egWhite -= ROOK_SEMIOPEN_EG;
                    }
                }
                if (r == 6) {
                    mgWhite -= ROOK_7TH_MG;
                    egWhite -= ROOK_7TH_EG;
                }
            }
        }

        // King pawn-shield & open file safety (middlegame)
        mgWhite += evalKingSafety(board, board.kingSq[1], true, wpCount);
        mgWhite -= evalKingSafety(board, board.kingSq[0], false, bpCount);

        int mgPhase = Math.min(phase, MAX_PHASE);
        int egPhase = MAX_PHASE - mgPhase;
        int whiteScore = (mgWhite * mgPhase + egWhite * egPhase) / MAX_PHASE;

        return board.whiteToMove ? whiteScore : -whiteScore;
    }

    private static boolean isPassedWhite(int r, int c, int[] bpMinRow) {
        int left = Math.max(0, c - 1);
        int right = Math.min(7, c + 1);
        for (int f = left; f <= right; f++) {
            if (bpMinRow[f] < r) {
                return false;
            }
        }
        return true;
    }

    private static boolean isPassedBlack(int r, int c, int[] wpMaxRow) {
        int left = Math.max(0, c - 1);
        int right = Math.min(7, c + 1);
        for (int f = left; f <= right; f++) {
            if (wpMaxRow[f] > r) {
                return false;
            }
        }
        return true;
    }

    private static int evalKingSafety(Board board, int kingSq, boolean white, int[] ownPawnCount) {
        if (kingSq < 0) return 0;
        int kr = kingSq >>> 3;
        int kc = kingSq & 7;
        int score = 0;

        if (ownPawnCount[kc] == 0) {
            score += KING_OPEN_FILE_MG;
        }

        if (white ? (kr >= 6) : (kr <= 1)) {
            int dir = white ? -1 : 1;
            int ownPawn = white ? Board.WP : Board.BP;
            int r1 = kr + dir;
            int r2 = kr + 2 * dir;
            int left = Math.max(0, kc - 1);
            int right = Math.min(7, kc + 1);
            for (int f = left; f <= right; f++) {
                if (Board.inBounds(r1, f) && board.squares[(r1 << 3) | f] == ownPawn) {
                    score += SHIELD_CLOSE_MG;
                } else if (Board.inBounds(r2, f) && board.squares[(r2 << 3) | f] == ownPawn) {
                    score += SHIELD_FAR_MG;
                }
            }
        }
        return score;
    }
}
