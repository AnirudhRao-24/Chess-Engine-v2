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

    private static final int CONNECTED_PAWN_MG = 8;
    private static final int CONNECTED_PAWN_EG = 10;
    private static final int BACKWARD_PAWN_MG = -8;
    private static final int BACKWARD_PAWN_EG = -10;
    private static final int OUTPOST_KNIGHT_MG = 22;
    private static final int OUTPOST_KNIGHT_EG = 14;
    private static final int OUTPOST_BISHOP_MG = 14;
    private static final int OUTPOST_BISHOP_EG = 8;
    private static final int BAD_BISHOP_MG = -3;
    private static final int BAD_BISHOP_EG = -4;
    private static final int TEMPO_BONUS = 14;

    private static final int MOB_KNIGHT_MG = 4, MOB_KNIGHT_EG = 4;
    private static final int MOB_BISHOP_MG = 5, MOB_BISHOP_EG = 5;
    private static final int MOB_ROOK_MG = 2, MOB_ROOK_EG = 4;
    private static final int MOB_QUEEN_MG = 1, MOB_QUEEN_EG = 2;

    private static final int[] KNIGHT_DR = {-2, -2, -1, -1, 1, 1, 2, 2};
    private static final int[] KNIGHT_DC = {-1, 1, -2, 2, -2, 2, -1, 1};
    private static final int[] DIAG_DR = {-1, -1, 1, 1};
    private static final int[] DIAG_DC = {-1, 1, -1, 1};
    private static final int[] ORTHO_DR = {-1, 1, 0, 0};
    private static final int[] ORTHO_DC = {0, 0, -1, 1};

    private static final long FILE_A = 0x0101010101010101L;
    private static final long FILE_H = 0x8080808080808080L;

    private static final int[] wpCountBuf = new int[8];
    private static final int[] bpCountBuf = new int[8];
    private static final int[] wpMaxRowBuf = new int[8];
    private static final int[] bpMinRowBuf = new int[8];
    private static final int[] wpMinRowBuf = new int[8];
    private static final int[] bpMaxRowBuf = new int[8];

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
        int wBishopLight = 0, wBishopDark = 0;
        int bBishopLight = 0, bBishopDark = 0;
        int wLightPawns = 0, wDarkPawns = 0;
        int bLightPawns = 0, bDarkPawns = 0;

        int[] wpCount = wpCountBuf;
        int[] bpCount = bpCountBuf;
        int[] wpMaxRow = wpMaxRowBuf;
        int[] bpMinRow = bpMinRowBuf;
        int[] wpMinRow = wpMinRowBuf;
        int[] bpMaxRow = bpMaxRowBuf;
        for (int i = 0; i < 8; i++) {
            wpCount[i] = 0;
            bpCount[i] = 0;
            wpMaxRow[i] = -1;
            bpMinRow[i] = 8;
            wpMinRow[i] = 8;
            bpMaxRow[i] = -1;
        }

        long wpBB = 0L;
        long bpBB = 0L;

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
            boolean lightSq = ((r + c) & 1) == 0;

            if (piece > 0) {
                mgWhite += mg;
                egWhite += eg;
                if (type == Board.WP) {
                    wpBB |= (1L << sq);
                    wpCount[c]++;
                    if (r > wpMaxRow[c]) wpMaxRow[c] = r;
                    if (r < wpMinRow[c]) wpMinRow[c] = r;
                    if (lightSq) wLightPawns++; else wDarkPawns++;
                } else if (type == Board.WB) {
                    whiteBishops++;
                    if (lightSq) wBishopLight++; else wBishopDark++;
                }
            } else {
                mgWhite -= mg;
                egWhite -= eg;
                if (type == Board.WP) {
                    bpBB |= (1L << sq);
                    bpCount[c]++;
                    if (r < bpMinRow[c]) bpMinRow[c] = r;
                    if (r > bpMaxRow[c]) bpMaxRow[c] = r;
                    if (lightSq) bLightPawns++; else bDarkPawns++;
                } else if (type == Board.WB) {
                    blackBishops++;
                    if (lightSq) bBishopLight++; else bBishopDark++;
                }
            }
        }

        long wpAtkBB = ((wpBB & ~FILE_A) >>> 9) | ((wpBB & ~FILE_H) >>> 7);
        long bpAtkBB = ((bpBB & ~FILE_A) << 7) | ((bpBB & ~FILE_H) << 9);

        if (whiteBishops >= 2) {
            mgWhite += BISHOP_PAIR_MG;
            egWhite += BISHOP_PAIR_EG;
        }
        if (blackBishops >= 2) {
            mgWhite -= BISHOP_PAIR_MG;
            egWhite -= BISHOP_PAIR_EG;
        }
        mgWhite += wBishopLight * wLightPawns * BAD_BISHOP_MG + wBishopDark * wDarkPawns * BAD_BISHOP_MG;
        egWhite += wBishopLight * wLightPawns * BAD_BISHOP_EG + wBishopDark * wDarkPawns * BAD_BISHOP_EG;
        mgWhite -= bBishopLight * bLightPawns * BAD_BISHOP_MG + bBishopDark * bDarkPawns * BAD_BISHOP_MG;
        egWhite -= bBishopLight * bLightPawns * BAD_BISHOP_EG + bBishopDark * bDarkPawns * BAD_BISHOP_EG;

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

        int wkSq = board.kingSq[1];
        int bkSq = board.kingSq[0];
        int wkR = wkSq >>> 3, wkC = wkSq & 7;
        int bkR = bkSq >>> 3, bkC = bkSq & 7;

        int wAttackers = 0, wAttackWeight = 0;
        int bAttackers = 0, bAttackWeight = 0;

        // Positional terms: pawn structure, outposts, mobility, rook files, king zone pressure
        for (int sq = 0; sq < 64; sq++) {
            int piece = board.squares[sq];
            if (piece == Board.EMPTY) continue;

            int r = sq >>> 3;
            int c = sq & 7;
            long sqBit = 1L << sq;

            if (piece == Board.WP) {
                boolean phalanx = (c > 0 && board.squares[sq - 1] == Board.WP) || (c < 7 && board.squares[sq + 1] == Board.WP);
                boolean defended = (wpAtkBB & sqBit) != 0L;
                if (phalanx || defended) {
                    mgWhite += CONNECTED_PAWN_MG;
                    egWhite += CONNECTED_PAWN_EG;
                } else {
                    boolean isolated = (c == 0 || wpCount[c - 1] == 0) && (c == 7 || wpCount[c + 1] == 0);
                    if (!isolated) {
                        boolean adjBehind = (c > 0 && wpMaxRow[c - 1] >= r) || (c < 7 && wpMaxRow[c + 1] >= r);
                        if (!adjBehind && r > 0 && ((bpAtkBB & (1L << (sq - 8))) != 0L)) {
                            mgWhite += BACKWARD_PAWN_MG;
                            egWhite += BACKWARD_PAWN_EG;
                        }
                    }
                }
                if (isPassedWhite(r, c, bpMinRow)) {
                    int rank = 7 - r;
                    mgWhite += PASSED_MG[rank];
                    egWhite += PASSED_EG[rank];
                    if (rank >= 4) {
                        int stopSq = sq - 8;
                        if (board.squares[stopSq] == Board.EMPTY) {
                            egWhite += rank * 3;
                        }
                        if (wkSq >= 0 && bkSq >= 0) {
                            int stopR = r - 1;
                            int wDist = Math.max(Math.abs(wkR - stopR), Math.abs(wkC - c));
                            int bDist = Math.max(Math.abs(bkR - stopR), Math.abs(bkC - c));
                            egWhite += bDist * 5 - wDist * 4;
                        }
                    }
                }
            } else if (piece == Board.BP) {
                boolean phalanx = (c > 0 && board.squares[sq - 1] == Board.BP) || (c < 7 && board.squares[sq + 1] == Board.BP);
                boolean defended = (bpAtkBB & sqBit) != 0L;
                if (phalanx || defended) {
                    mgWhite -= CONNECTED_PAWN_MG;
                    egWhite -= CONNECTED_PAWN_EG;
                } else {
                    boolean isolated = (c == 0 || bpCount[c - 1] == 0) && (c == 7 || bpCount[c + 1] == 0);
                    if (!isolated) {
                        boolean adjBehind = (c > 0 && bpMinRow[c - 1] <= r) || (c < 7 && bpMinRow[c + 1] <= r);
                        if (!adjBehind && r < 7 && ((wpAtkBB & (1L << (sq + 8))) != 0L)) {
                            mgWhite -= BACKWARD_PAWN_MG;
                            egWhite -= BACKWARD_PAWN_EG;
                        }
                    }
                }
                if (isPassedBlack(r, c, wpMaxRow)) {
                    int rank = r;
                    mgWhite -= PASSED_MG[rank];
                    egWhite -= PASSED_EG[rank];
                    if (rank >= 4) {
                        int stopSq = sq + 8;
                        if (board.squares[stopSq] == Board.EMPTY) {
                            egWhite -= rank * 3;
                        }
                        if (wkSq >= 0 && bkSq >= 0) {
                            int stopR = r + 1;
                            int bDist = Math.max(Math.abs(bkR - stopR), Math.abs(bkC - c));
                            int wDist = Math.max(Math.abs(wkR - stopR), Math.abs(wkC - c));
                            egWhite -= wDist * 5 - bDist * 4;
                        }
                    }
                }
            } else if (piece == Board.WN) {
                if (r >= 2 && r <= 4 && (wpAtkBB & sqBit) != 0L && isWhiteOutpostSafe(r, c, bpMinRow)) {
                    mgWhite += OUTPOST_KNIGHT_MG;
                    egWhite += OUTPOST_KNIGHT_EG;
                }
                int mob = 0;
                boolean kingHit = false;
                for (int k = 0; k < 8; k++) {
                    int nr = r + KNIGHT_DR[k], nc = c + KNIGHT_DC[k];
                    if ((nr & ~7) == 0 && (nc & ~7) == 0) {
                        int dst = (nr << 3) | nc;
                        if (board.squares[dst] <= 0 && (bpAtkBB & (1L << dst)) == 0L) {
                            mob++;
                        }
                        if (bkSq >= 0 && Math.abs(nr - bkR) <= 1 && Math.abs(nc - bkC) <= 1) {
                            kingHit = true;
                        }
                    }
                }
                mgWhite += (mob - 4) * MOB_KNIGHT_MG;
                egWhite += (mob - 4) * MOB_KNIGHT_EG;
                if (kingHit) { wAttackers++; wAttackWeight += 2; }
            } else if (piece == Board.BN) {
                if (r >= 3 && r <= 5 && (bpAtkBB & sqBit) != 0L && isBlackOutpostSafe(r, c, wpMaxRow)) {
                    mgWhite -= OUTPOST_KNIGHT_MG;
                    egWhite -= OUTPOST_KNIGHT_EG;
                }
                int mob = 0;
                boolean kingHit = false;
                for (int k = 0; k < 8; k++) {
                    int nr = r + KNIGHT_DR[k], nc = c + KNIGHT_DC[k];
                    if ((nr & ~7) == 0 && (nc & ~7) == 0) {
                        int dst = (nr << 3) | nc;
                        if (board.squares[dst] >= 0 && (wpAtkBB & (1L << dst)) == 0L) {
                            mob++;
                        }
                        if (wkSq >= 0 && Math.abs(nr - wkR) <= 1 && Math.abs(nc - wkC) <= 1) {
                            kingHit = true;
                        }
                    }
                }
                mgWhite -= (mob - 4) * MOB_KNIGHT_MG;
                egWhite -= (mob - 4) * MOB_KNIGHT_EG;
                if (kingHit) { bAttackers++; bAttackWeight += 2; }
            } else if (piece == Board.WB || piece == Board.WR || piece == Board.WQ) {
                if (piece == Board.WB && r >= 2 && r <= 4 && (wpAtkBB & sqBit) != 0L && isWhiteOutpostSafe(r, c, bpMinRow)) {
                    mgWhite += OUTPOST_BISHOP_MG;
                    egWhite += OUTPOST_BISHOP_EG;
                }
                if (piece == Board.WR) {
                    if (wpCount[c] == 0) {
                        if (bpCount[c] == 0) { mgWhite += ROOK_OPEN_MG; egWhite += ROOK_OPEN_EG; }
                        else { mgWhite += ROOK_SEMIOPEN_MG; egWhite += ROOK_SEMIOPEN_EG; }
                    }
                    if (r == 1) { mgWhite += ROOK_7TH_MG; egWhite += ROOK_7TH_EG; }
                }
                int mob = 0;
                int kHits = 0;
                if (piece != Board.WR) {
                    for (int dir = 0; dir < 4; dir++) {
                        int dr = DIAG_DR[dir], dc = DIAG_DC[dir];
                        int cr = r + dr, cc = c + dc;
                        while ((cr & ~7) == 0 && (cc & ~7) == 0) {
                            int dst = (cr << 3) | cc;
                            int p = board.squares[dst];
                            if (p <= 0 && (bpAtkBB & (1L << dst)) == 0L) mob++;
                            if (bkSq >= 0 && Math.abs(cr - bkR) <= 1 && Math.abs(cc - bkC) <= 1) kHits++;
                            if (p != Board.EMPTY) break;
                            cr += dr; cc += dc;
                        }
                    }
                }
                if (piece != Board.WB) {
                    for (int dir = 0; dir < 4; dir++) {
                        int dr = ORTHO_DR[dir], dc = ORTHO_DC[dir];
                        int cr = r + dr, cc = c + dc;
                        while ((cr & ~7) == 0 && (cc & ~7) == 0) {
                            int dst = (cr << 3) | cc;
                            int p = board.squares[dst];
                            if (p <= 0 && (bpAtkBB & (1L << dst)) == 0L) mob++;
                            if (bkSq >= 0 && Math.abs(cr - bkR) <= 1 && Math.abs(cc - bkC) <= 1) kHits++;
                            if (p != Board.EMPTY) break;
                            cr += dr; cc += dc;
                        }
                    }
                }
                if (piece == Board.WB) {
                    mgWhite += (mob - 6) * MOB_BISHOP_MG; egWhite += (mob - 6) * MOB_BISHOP_EG;
                    if (kHits > 0) { wAttackers++; wAttackWeight += 2; }
                } else if (piece == Board.WR) {
                    mgWhite += (mob - 7) * MOB_ROOK_MG; egWhite += (mob - 7) * MOB_ROOK_EG;
                    if (kHits > 0) { wAttackers++; wAttackWeight += 3; }
                } else {
                    mgWhite += (mob - 14) * MOB_QUEEN_MG; egWhite += (mob - 14) * MOB_QUEEN_EG;
                    if (kHits > 0) { wAttackers++; wAttackWeight += 5; }
                }
            } else if (piece == Board.BB || piece == Board.BR || piece == Board.BQ) {
                if (piece == Board.BB && r >= 3 && r <= 5 && (bpAtkBB & sqBit) != 0L && isBlackOutpostSafe(r, c, wpMaxRow)) {
                    mgWhite -= OUTPOST_BISHOP_MG;
                    egWhite -= OUTPOST_BISHOP_EG;
                }
                if (piece == Board.BR) {
                    if (bpCount[c] == 0) {
                        if (wpCount[c] == 0) { mgWhite -= ROOK_OPEN_MG; egWhite -= ROOK_OPEN_EG; }
                        else { mgWhite -= ROOK_SEMIOPEN_MG; egWhite -= ROOK_SEMIOPEN_EG; }
                    }
                    if (r == 6) { mgWhite -= ROOK_7TH_MG; egWhite -= ROOK_7TH_EG; }
                }
                int mob = 0;
                int kHits = 0;
                if (piece != Board.BR) {
                    for (int dir = 0; dir < 4; dir++) {
                        int dr = DIAG_DR[dir], dc = DIAG_DC[dir];
                        int cr = r + dr, cc = c + dc;
                        while ((cr & ~7) == 0 && (cc & ~7) == 0) {
                            int dst = (cr << 3) | cc;
                            int p = board.squares[dst];
                            if (p >= 0 && (wpAtkBB & (1L << dst)) == 0L) mob++;
                            if (wkSq >= 0 && Math.abs(cr - wkR) <= 1 && Math.abs(cc - wkC) <= 1) kHits++;
                            if (p != Board.EMPTY) break;
                            cr += dr; cc += dc;
                        }
                    }
                }
                if (piece != Board.BB) {
                    for (int dir = 0; dir < 4; dir++) {
                        int dr = ORTHO_DR[dir], dc = ORTHO_DC[dir];
                        int cr = r + dr, cc = c + dc;
                        while ((cr & ~7) == 0 && (cc & ~7) == 0) {
                            int dst = (cr << 3) | cc;
                            int p = board.squares[dst];
                            if (p >= 0 && (wpAtkBB & (1L << dst)) == 0L) mob++;
                            if (wkSq >= 0 && Math.abs(cr - wkR) <= 1 && Math.abs(cc - wkC) <= 1) kHits++;
                            if (p != Board.EMPTY) break;
                            cr += dr; cc += dc;
                        }
                    }
                }
                if (piece == Board.BB) {
                    mgWhite -= (mob - 6) * MOB_BISHOP_MG; egWhite -= (mob - 6) * MOB_BISHOP_EG;
                    if (kHits > 0) { bAttackers++; bAttackWeight += 2; }
                } else if (piece == Board.BR) {
                    mgWhite -= (mob - 7) * MOB_ROOK_MG; egWhite -= (mob - 7) * MOB_ROOK_EG;
                    if (kHits > 0) { bAttackers++; bAttackWeight += 3; }
                } else {
                    mgWhite -= (mob - 14) * MOB_QUEEN_MG; egWhite -= (mob - 14) * MOB_QUEEN_EG;
                    if (kHits > 0) { bAttackers++; bAttackWeight += 5; }
                }
            }
        }

        // King pawn-shield, open file, and attacker danger (middlegame)
        mgWhite += evalKingSafety(board, wkSq, true, wpCount);
        mgWhite -= evalKingSafety(board, bkSq, false, bpCount);
        if (wAttackers >= 2) {
            mgWhite += Math.min(250, (wAttackWeight * wAttackWeight) * 2);
        }
        if (bAttackers >= 2) {
            mgWhite -= Math.min(250, (bAttackWeight * bAttackWeight) * 2);
        }

        int mgPhase = Math.min(phase, MAX_PHASE);
        int egPhase = MAX_PHASE - mgPhase;
        int whiteScore = (mgWhite * mgPhase + egWhite * egPhase) / MAX_PHASE;

        return (board.whiteToMove ? whiteScore : -whiteScore) + TEMPO_BONUS;
    }

    private static boolean isWhiteOutpostSafe(int r, int c, int[] bpMinRow) {
        if (c > 0 && bpMinRow[c - 1] < r) return false;
        if (c < 7 && bpMinRow[c + 1] < r) return false;
        return true;
    }

    private static boolean isBlackOutpostSafe(int r, int c, int[] wpMaxRow) {
        if (c > 0 && wpMaxRow[c - 1] > r) return false;
        if (c < 7 && wpMaxRow[c + 1] > r) return false;
        return true;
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
