public class MoveGenerator {
    private static final int[][] KNIGHT_OFFSETS = {
        {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
        {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };

    private static final int[][] KING_OFFSETS = {
        {-1, -1}, {-1, 0}, {-1, 1},
        {0, -1},           {0, 1},
        {1, -1},  {1, 0},  {1, 1}
    };

    private static final int[][] BISHOP_DIRS = {
        {-1, -1}, {-1, 1}, {1, -1}, {1, 1}
    };

    private static final int[][] ROOK_DIRS = {
        {-1, 0}, {1, 0}, {0, -1}, {0, 1}
    };

    private static final int[] CASTLING_MASK = new int[64];

    static {
        for (int i = 0; i < 64; i++) {
            CASTLING_MASK[i] = 0xF;
        }
        CASTLING_MASK[0] = 0xF ^ Board.BQ_CASTLE;
        CASTLING_MASK[4] = 0xF ^ (Board.BK_CASTLE | Board.BQ_CASTLE);
        CASTLING_MASK[7] = 0xF ^ Board.BK_CASTLE;
        CASTLING_MASK[56] = 0xF ^ Board.WQ_CASTLE;
        CASTLING_MASK[60] = 0xF ^ (Board.WK_CASTLE | Board.WQ_CASTLE);
        CASTLING_MASK[63] = 0xF ^ Board.WK_CASTLE;
    }

    public static int generatePseudoLegalMoves(Board board, int[] outMoves, int offset) {
        return generateMoves(board, outMoves, offset, false);
    }

    public static int generatePseudoLegalCaptures(Board board, int[] outMoves, int offset) {
        return generateMoves(board, outMoves, offset, true);
    }

    public static int generateLegalMoves(Board board, int[] outMoves, int offset) {
        int[] tmp = new int[256];
        int pseudoCount = generateMoves(board, tmp, 0, false);
        int count = 0;
        boolean side = board.whiteToMove;

        for (int i = 0; i < pseudoCount; i++) {
            int m = tmp[i];
            makeMove(board, m);
            if (!isKingInCheck(board, side)) {
                outMoves[offset + count++] = m;
            }
            unmakeMove(board, m);
        }
        return count;
    }

    private static int generateMoves(Board board, int[] moves, int startOffset, boolean capturesOnly) {
        int idx = startOffset;
        boolean white = board.whiteToMove;

        for (int sq = 0; sq < 64; sq++) {
            int piece = board.squares[sq];
            if (piece == Board.EMPTY) continue;
            if (white && piece < 0) continue;
            if (!white && piece > 0) continue;

            int r = sq >>> 3;
            int c = sq & 7;

            switch (Math.abs(piece)) {
                case 1 -> idx = generatePawnMoves(board, sq, r, c, white, capturesOnly, moves, idx);
                case 2 -> idx = generateKnightMoves(board, sq, r, c, white, capturesOnly, moves, idx);
                case 3 -> idx = generateSlidingMoves(board, sq, r, c, white, BISHOP_DIRS, capturesOnly, moves, idx);
                case 4 -> idx = generateSlidingMoves(board, sq, r, c, white, ROOK_DIRS, capturesOnly, moves, idx);
                case 5 -> {
                    idx = generateSlidingMoves(board, sq, r, c, white, BISHOP_DIRS, capturesOnly, moves, idx);
                    idx = generateSlidingMoves(board, sq, r, c, white, ROOK_DIRS, capturesOnly, moves, idx);
                }
                case 6 -> idx = generateKingMoves(board, sq, r, c, white, capturesOnly, moves, idx);
            }
        }
        return idx - startOffset;
    }

    private static int generatePawnMoves(Board board, int sq, int r, int c, boolean white, boolean capturesOnly, int[] moves, int idx) {
        int dir = white ? -1 : 1;
        int startRow = white ? 6 : 1;
        int promoRow = white ? 0 : 7;

        int oneStep = r + dir;
        if (Board.inBounds(oneStep, c)) {
            int to = (oneStep << 3) | c;
            if (board.squares[to] == Board.EMPTY) {
                if (oneStep == promoRow) {
                    idx = addPromotions(sq, to, 0, moves, idx);
                } else if (!capturesOnly) {
                    moves[idx++] = Move.pack(sq, to);
                }

                if (!capturesOnly && r == startRow) {
                    int twoTo = ((r + 2 * dir) << 3) | c;
                    if (board.squares[twoTo] == Board.EMPTY) {
                        moves[idx++] = Move.pack(sq, twoTo);
                    }
                }
            }
        }

        int[] captureCols = {c - 1, c + 1};
        for (int nc : captureCols) {
            if (!Board.inBounds(oneStep, nc)) continue;
            int to = (oneStep << 3) | nc;
            int target = board.squares[to];
            boolean isEnemy = white ? target < 0 : target > 0;

            if (isEnemy) {
                if (oneStep == promoRow) {
                    idx = addPromotions(sq, to, Move.FLAG_CAPTURE, moves, idx);
                } else {
                    moves[idx++] = Move.pack(sq, to, 0, Move.FLAG_CAPTURE);
                }
            } else if (to == board.epSquare) {
                moves[idx++] = Move.pack(sq, to, 0, Move.FLAG_EP | Move.FLAG_CAPTURE);
            }
        }
        return idx;
    }

    private static int addPromotions(int from, int to, int flags, int[] moves, int idx) {
        moves[idx++] = Move.pack(from, to, Board.WQ, flags);
        moves[idx++] = Move.pack(from, to, Board.WR, flags);
        moves[idx++] = Move.pack(from, to, Board.WB, flags);
        moves[idx++] = Move.pack(from, to, Board.WN, flags);
        return idx;
    }

    private static int generateKnightMoves(Board board, int sq, int r, int c, boolean white, boolean capturesOnly, int[] moves, int idx) {
        for (int[] d : KNIGHT_OFFSETS) {
            int nr = r + d[0];
            int nc = c + d[1];
            if (!Board.inBounds(nr, nc)) continue;

            int to = (nr << 3) | nc;
            int target = board.squares[to];
            if (target != Board.EMPTY) {
                if (white ? target < 0 : target > 0) {
                    moves[idx++] = Move.pack(sq, to, 0, Move.FLAG_CAPTURE);
                }
            } else if (!capturesOnly) {
                moves[idx++] = Move.pack(sq, to);
            }
        }
        return idx;
    }

    private static int generateSlidingMoves(Board board, int sq, int r, int c, boolean white, int[][] dirs, boolean capturesOnly, int[] moves, int idx) {
        for (int[] d : dirs) {
            int nr = r + d[0];
            int nc = c + d[1];
            while (Board.inBounds(nr, nc)) {
                int to = (nr << 3) | nc;
                int target = board.squares[to];
                if (target == Board.EMPTY) {
                    if (!capturesOnly) {
                        moves[idx++] = Move.pack(sq, to);
                    }
                } else {
                    if (white ? target < 0 : target > 0) {
                        moves[idx++] = Move.pack(sq, to, 0, Move.FLAG_CAPTURE);
                    }
                    break;
                }
                nr += d[0];
                nc += d[1];
            }
        }
        return idx;
    }

    private static int generateKingMoves(Board board, int sq, int r, int c, boolean white, boolean capturesOnly, int[] moves, int idx) {
        for (int[] d : KING_OFFSETS) {
            int nr = r + d[0];
            int nc = c + d[1];
            if (!Board.inBounds(nr, nc)) continue;

            int to = (nr << 3) | nc;
            int target = board.squares[to];
            if (target != Board.EMPTY) {
                if (white ? target < 0 : target > 0) {
                    moves[idx++] = Move.pack(sq, to, 0, Move.FLAG_CAPTURE);
                }
            } else if (!capturesOnly) {
                moves[idx++] = Move.pack(sq, to);
            }
        }

        if (capturesOnly) {
            return idx;
        }

        if (white && sq == 60) {
            if ((board.castlingRights & Board.WK_CASTLE) != 0
                    && board.squares[61] == Board.EMPTY
                    && board.squares[62] == Board.EMPTY
                    && board.squares[63] == Board.WR
                    && !isSquareAttacked(board, 60, false)
                    && !isSquareAttacked(board, 61, false)
                    && !isSquareAttacked(board, 62, false)) {
                moves[idx++] = Move.pack(60, 62, 0, Move.FLAG_CASTLE);
            }
            if ((board.castlingRights & Board.WQ_CASTLE) != 0
                    && board.squares[59] == Board.EMPTY
                    && board.squares[58] == Board.EMPTY
                    && board.squares[57] == Board.EMPTY
                    && board.squares[56] == Board.WR
                    && !isSquareAttacked(board, 60, false)
                    && !isSquareAttacked(board, 59, false)
                    && !isSquareAttacked(board, 58, false)) {
                moves[idx++] = Move.pack(60, 58, 0, Move.FLAG_CASTLE);
            }
        } else if (!white && sq == 4) {
            if ((board.castlingRights & Board.BK_CASTLE) != 0
                    && board.squares[5] == Board.EMPTY
                    && board.squares[6] == Board.EMPTY
                    && board.squares[7] == Board.BR
                    && !isSquareAttacked(board, 4, true)
                    && !isSquareAttacked(board, 5, true)
                    && !isSquareAttacked(board, 6, true)) {
                moves[idx++] = Move.pack(4, 6, 0, Move.FLAG_CASTLE);
            }
            if ((board.castlingRights & Board.BQ_CASTLE) != 0
                    && board.squares[3] == Board.EMPTY
                    && board.squares[2] == Board.EMPTY
                    && board.squares[1] == Board.EMPTY
                    && board.squares[0] == Board.BR
                    && !isSquareAttacked(board, 4, true)
                    && !isSquareAttacked(board, 3, true)
                    && !isSquareAttacked(board, 2, true)) {
                moves[idx++] = Move.pack(4, 2, 0, Move.FLAG_CASTLE);
            }
        }
        return idx;
    }

    public static void makeMove(Board board, int move) {
        int ply = board.historyPly++;
        board.histKey[ply] = board.zobristKey;
        board.histCastling[ply] = board.castlingRights;
        board.histEp[ply] = board.epSquare;
        board.histHalfMove[ply] = board.halfMoveClock;

        int from = Move.from(move);
        int to = Move.to(move);
        int promo = Move.promo(move);
        boolean isEp = Move.isEnPassant(move);
        boolean isCastle = Move.isCastling(move);

        int piece = board.squares[from];
        int captured = board.squares[to];
        board.histCaptured[ply] = captured;

        long h = board.zobristKey;

        // Clear old ep and castling from hash
        if (board.epSquare != -1) {
            h ^= Zobrist.EP_FILE_KEYS[board.epSquare & 7];
        }
        h ^= Zobrist.CASTLING_KEYS[board.castlingRights];

        // Remove moving piece from 'from'
        h ^= Zobrist.PIECE_KEYS[piece + 6][from];
        board.squares[from] = Board.EMPTY;

        // Remove captured piece from 'to' (if non-EP capture)
        if (captured != Board.EMPTY) {
            h ^= Zobrist.PIECE_KEYS[captured + 6][to];
            int capType = Math.abs(captured);
            if (capType >= Board.WN && capType <= Board.WQ) {
                board.nonPawnCount[captured > 0 ? 1 : 0]--;
            }
        }

        // Place moved or promoted piece on 'to'
        int placedPiece = piece;
        if (promo != 0) {
            placedPiece = board.whiteToMove ? promo : -promo;
            board.nonPawnCount[board.whiteToMove ? 1 : 0]++;
        }
        board.squares[to] = placedPiece;
        h ^= Zobrist.PIECE_KEYS[placedPiece + 6][to];

        // Track king position
        if (piece == Board.WK) {
            board.kingSq[1] = to;
        } else if (piece == Board.BK) {
            board.kingSq[0] = to;
        }

        // Handle en passant capture
        if (isEp) {
            int capSq = board.whiteToMove ? (to + 8) : (to - 8);
            int epPawn = board.squares[capSq];
            h ^= Zobrist.PIECE_KEYS[epPawn + 6][capSq];
            board.squares[capSq] = Board.EMPTY;
        }

        // Handle castling rook move
        if (isCastle) {
            int rookFrom;
            int rookTo;
            if ((to & 7) == 6) {
                rookFrom = to + 1;
                rookTo = to - 1;
            } else {
                rookFrom = to - 2;
                rookTo = to + 1;
            }
            int rook = board.squares[rookFrom];
            h ^= Zobrist.PIECE_KEYS[rook + 6][rookFrom];
            h ^= Zobrist.PIECE_KEYS[rook + 6][rookTo];
            board.squares[rookFrom] = Board.EMPTY;
            board.squares[rookTo] = rook;
        }

        // Update en passant square on double pawn push
        board.epSquare = -1;
        if (Math.abs(piece) == 1 && Math.abs(to - from) == 16) {
            board.epSquare = (from + to) >>> 1;
            h ^= Zobrist.EP_FILE_KEYS[board.epSquare & 7];
        }

        // Update castling rights
        board.castlingRights &= CASTLING_MASK[from] & CASTLING_MASK[to];
        h ^= Zobrist.CASTLING_KEYS[board.castlingRights];

        // Update clocks
        if (Math.abs(piece) == 1 || captured != Board.EMPTY || isEp) {
            board.halfMoveClock = 0;
        } else {
            board.halfMoveClock++;
        }

        if (!board.whiteToMove) {
            board.fullMoveNumber++;
        }

        board.whiteToMove = !board.whiteToMove;
        h ^= Zobrist.SIDE_KEY;
        board.zobristKey = h;
    }

    public static void unmakeMove(Board board, int move) {
        int ply = --board.historyPly;
        board.whiteToMove = !board.whiteToMove;
        if (!board.whiteToMove) {
            board.fullMoveNumber--;
        }

        int from = Move.from(move);
        int to = Move.to(move);
        int promo = Move.promo(move);
        boolean isEp = Move.isEnPassant(move);
        boolean isCastle = Move.isCastling(move);

        int movedPiece = board.squares[to];
        if (promo != 0) {
            board.nonPawnCount[board.whiteToMove ? 1 : 0]--;
            movedPiece = board.whiteToMove ? Board.WP : Board.BP;
        }

        board.squares[from] = movedPiece;
        int captured = board.histCaptured[ply];
        board.squares[to] = captured;

        if (captured != Board.EMPTY) {
            int capType = Math.abs(captured);
            if (capType >= Board.WN && capType <= Board.WQ) {
                board.nonPawnCount[captured > 0 ? 1 : 0]++;
            }
        }

        if (movedPiece == Board.WK) {
            board.kingSq[1] = from;
        } else if (movedPiece == Board.BK) {
            board.kingSq[0] = from;
        }

        if (isEp) {
            int capSq = board.whiteToMove ? (to + 8) : (to - 8);
            board.squares[capSq] = board.whiteToMove ? Board.BP : Board.WP;
        }

        if (isCastle) {
            int rookFrom;
            int rookTo;
            if ((to & 7) == 6) {
                rookFrom = to + 1;
                rookTo = to - 1;
            } else {
                rookFrom = to - 2;
                rookTo = to + 1;
            }
            int rook = board.squares[rookTo];
            board.squares[rookTo] = Board.EMPTY;
            board.squares[rookFrom] = rook;
        }

        board.castlingRights = board.histCastling[ply];
        board.epSquare = board.histEp[ply];
        board.halfMoveClock = board.histHalfMove[ply];
        board.zobristKey = board.histKey[ply];
    }

    public static void makeNullMove(Board board) {
        int ply = board.historyPly++;
        board.histKey[ply] = board.zobristKey;
        board.histCastling[ply] = board.castlingRights;
        board.histEp[ply] = board.epSquare;
        board.histHalfMove[ply] = board.halfMoveClock;
        board.histCaptured[ply] = Board.EMPTY;

        if (board.epSquare != -1) {
            board.zobristKey ^= Zobrist.EP_FILE_KEYS[board.epSquare & 7];
            board.epSquare = -1;
        }
        board.halfMoveClock = 0;
        board.whiteToMove = !board.whiteToMove;
        board.zobristKey ^= Zobrist.SIDE_KEY;
    }

    public static void unmakeNullMove(Board board) {
        int ply = --board.historyPly;
        board.whiteToMove = !board.whiteToMove;
        board.epSquare = board.histEp[ply];
        board.halfMoveClock = board.histHalfMove[ply];
        board.zobristKey = board.histKey[ply];
    }

    public static boolean isKingInCheck(Board board, boolean whiteKing) {
        int kSq = board.kingSq[whiteKing ? 1 : 0];
        if (kSq < 0) {
            return false;
        }
        return isSquareAttacked(board, kSq, !whiteKing);
    }

    public static boolean isSquareAttacked(Board board, int sq, boolean byWhite) {
        int row = sq >>> 3;
        int col = sq & 7;

        int pawnRow = byWhite ? row + 1 : row - 1;
        int enemyPawn = byWhite ? Board.WP : Board.BP;
        if (Board.inBounds(pawnRow, col - 1) && board.squares[(pawnRow << 3) | (col - 1)] == enemyPawn) return true;
        if (Board.inBounds(pawnRow, col + 1) && board.squares[(pawnRow << 3) | (col + 1)] == enemyPawn) return true;

        int enemyKnight = byWhite ? Board.WN : Board.BN;
        for (int[] d : KNIGHT_OFFSETS) {
            int nr = row + d[0];
            int nc = col + d[1];
            if (Board.inBounds(nr, nc) && board.squares[(nr << 3) | nc] == enemyKnight) return true;
        }

        int enemyKing = byWhite ? Board.WK : Board.BK;
        for (int[] d : KING_OFFSETS) {
            int nr = row + d[0];
            int nc = col + d[1];
            if (Board.inBounds(nr, nc) && board.squares[(nr << 3) | nc] == enemyKing) return true;
        }

        int enemyBishop = byWhite ? Board.WB : Board.BB;
        int enemyQueen = byWhite ? Board.WQ : Board.BQ;
        for (int[] d : BISHOP_DIRS) {
            int nr = row + d[0];
            int nc = col + d[1];
            while (Board.inBounds(nr, nc)) {
                int p = board.squares[(nr << 3) | nc];
                if (p != Board.EMPTY) {
                    if (p == enemyBishop || p == enemyQueen) return true;
                    break;
                }
                nr += d[0];
                nc += d[1];
            }
        }

        int enemyRook = byWhite ? Board.WR : Board.BR;
        for (int[] d : ROOK_DIRS) {
            int nr = row + d[0];
            int nc = col + d[1];
            while (Board.inBounds(nr, nc)) {
                int p = board.squares[(nr << 3) | nc];
                if (p != Board.EMPTY) {
                    if (p == enemyRook || p == enemyQueen) return true;
                    break;
                }
                nr += d[0];
                nc += d[1];
            }
        }

        return false;
    }
}
