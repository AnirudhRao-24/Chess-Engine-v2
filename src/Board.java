public class Board {
    public static final int EMPTY = 0;
    public static final int WP = 1, WN = 2, WB = 3, WR = 4, WQ = 5, WK = 6;
    public static final int BP = -1, BN = -2, BB = -3, BR = -4, BQ = -5, BK = -6;

    public static final int WK_CASTLE = 1;
    public static final int WQ_CASTLE = 2;
    public static final int BK_CASTLE = 4;
    public static final int BQ_CASTLE = 8;

    public static final int MAX_HISTORY = 2048;

    public static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    public final int[] squares = new int[64];
    public final int[] kingSq = new int[2]; // 0 = Black, 1 = White
    public final int[] nonPawnCount = new int[2]; // 0 = Black, 1 = White (N, B, R, Q)

    public boolean whiteToMove = true;
    public int castlingRights = WK_CASTLE | WQ_CASTLE | BK_CASTLE | BQ_CASTLE;
    public int epSquare = -1;
    public int halfMoveClock = 0;
    public int fullMoveNumber = 1;
    public long zobristKey = 0L;

    public int historyPly = 0;
    public final long[] histKey = new long[MAX_HISTORY];
    public final int[] histCastling = new int[MAX_HISTORY];
    public final int[] histEp = new int[MAX_HISTORY];
    public final int[] histHalfMove = new int[MAX_HISTORY];
    public final int[] histCaptured = new int[MAX_HISTORY];

    public Board() {
        loadFen(START_FEN);
    }

    private Board(boolean empty) {
    }

    public void clear() {
        for (int i = 0; i < 64; i++) {
            squares[i] = EMPTY;
        }
        kingSq[0] = -1;
        kingSq[1] = -1;
        nonPawnCount[0] = 0;
        nonPawnCount[1] = 0;
        whiteToMove = true;
        castlingRights = 0;
        epSquare = -1;
        halfMoveClock = 0;
        fullMoveNumber = 1;
        historyPly = 0;
        zobristKey = 0L;
    }

    public void loadFen(String fen) {
        clear();
        String[] parts = fen.trim().split("\\s+");

        int row = 0;
        int col = 0;
        for (int i = 0; i < parts[0].length(); i++) {
            char ch = parts[0].charAt(i);
            if (ch == '/') {
                row++;
                col = 0;
            } else if (ch >= '1' && ch <= '8') {
                col += ch - '0';
            } else {
                int piece = charToPiece(ch);
                int sq = (row << 3) | col;
                squares[sq] = piece;
                if (piece == WK) {
                    kingSq[1] = sq;
                } else if (piece == BK) {
                    kingSq[0] = sq;
                } else if (piece != EMPTY) {
                    int type = Math.abs(piece);
                    if (type >= WN && type <= WQ) {
                        nonPawnCount[piece > 0 ? 1 : 0]++;
                    }
                }
                col++;
            }
        }

        if (parts.length > 1) {
            whiteToMove = parts[1].equals("w");
        }

        if (parts.length > 2 && !parts[2].equals("-")) {
            if (parts[2].indexOf('K') >= 0) castlingRights |= WK_CASTLE;
            if (parts[2].indexOf('Q') >= 0) castlingRights |= WQ_CASTLE;
            if (parts[2].indexOf('k') >= 0) castlingRights |= BK_CASTLE;
            if (parts[2].indexOf('q') >= 0) castlingRights |= BQ_CASTLE;
        }

        if (parts.length > 3 && !parts[3].equals("-")) {
            int epCol = parts[3].charAt(0) - 'a';
            int epRow = 8 - (parts[3].charAt(1) - '0');
            epSquare = (epRow << 3) | epCol;
        }

        if (parts.length > 4) {
            halfMoveClock = Integer.parseInt(parts[4]);
        }

        if (parts.length > 5) {
            fullMoveNumber = Integer.parseInt(parts[5]);
        }

        zobristKey = Zobrist.computeHash(this);
    }

    public Board copy() {
        Board clone = new Board(true);
        System.arraycopy(this.squares, 0, clone.squares, 0, 64);
        clone.kingSq[0] = this.kingSq[0];
        clone.kingSq[1] = this.kingSq[1];
        clone.nonPawnCount[0] = this.nonPawnCount[0];
        clone.nonPawnCount[1] = this.nonPawnCount[1];
        clone.whiteToMove = this.whiteToMove;
        clone.castlingRights = this.castlingRights;
        clone.epSquare = this.epSquare;
        clone.halfMoveClock = this.halfMoveClock;
        clone.fullMoveNumber = this.fullMoveNumber;
        clone.zobristKey = this.zobristKey;
        clone.historyPly = this.historyPly;
        if (this.historyPly > 0) {
            System.arraycopy(this.histKey, 0, clone.histKey, 0, this.historyPly);
            System.arraycopy(this.histCastling, 0, clone.histCastling, 0, this.historyPly);
            System.arraycopy(this.histEp, 0, clone.histEp, 0, this.historyPly);
            System.arraycopy(this.histHalfMove, 0, clone.histHalfMove, 0, this.historyPly);
            System.arraycopy(this.histCaptured, 0, clone.histCaptured, 0, this.historyPly);
        }
        return clone;
    }

    public boolean isRepetition() {
        int limit = Math.max(0, historyPly - halfMoveClock);
        for (int i = historyPly - 2; i >= limit; i -= 2) {
            if (histKey[i] == zobristKey) {
                return true;
            }
        }
        return false;
    }

    public static boolean inBounds(int row, int col) {
        return (row & ~7) == 0 && (col & ~7) == 0;
    }

    public static int sq(int row, int col) {
        return (row << 3) | col;
    }

    public static int row(int sq) {
        return sq >>> 3;
    }

    public static int col(int sq) {
        return sq & 7;
    }

    public static String squareToString(int sq) {
        return "" + (char) ('a' + (sq & 7)) + (8 - (sq >>> 3));
    }

    public static int charToPiece(char ch) {
        return switch (ch) {
            case 'P' -> WP;
            case 'N' -> WN;
            case 'B' -> WB;
            case 'R' -> WR;
            case 'Q' -> WQ;
            case 'K' -> WK;
            case 'p' -> BP;
            case 'n' -> BN;
            case 'b' -> BB;
            case 'r' -> BR;
            case 'q' -> BQ;
            case 'k' -> BK;
            default -> EMPTY;
        };
    }

    public static char pieceToChar(int piece) {
        return switch (piece) {
            case WP -> 'P';
            case WN -> 'N';
            case WB -> 'B';
            case WR -> 'R';
            case WQ -> 'Q';
            case WK -> 'K';
            case BP -> 'p';
            case BN -> 'n';
            case BB -> 'b';
            case BR -> 'r';
            case BQ -> 'q';
            case BK -> 'k';
            default -> '.';
        };
    }
}
