public class Search {
    public static final int MATE_SCORE = 30000;
    public static final int MAX_DEPTH = 64;
    public static final int MATE_THRESHOLD = MATE_SCORE - MAX_DEPTH;
    private static final int INF = 50000;

    private static final int TT_MOVE_SCORE = 10_000_000;
    private static final int PV_MOVE_SCORE = 5_000_000;
    private static final int PROMO_BASE_SCORE = 1_000_000;
    private static final int CAPTURE_BASE_SCORE = 100_000;
    private static final int KILLER_1_SCORE = 80_000;
    private static final int KILLER_2_SCORE = 70_000;
    private static final int MAX_HISTORY = 50_000;

    public static long nodesSearched;
    public static int lastScore;
    public static int lastDepth;

    private static final TranspositionTable tt = new TranspositionTable(64);
    private static final int[][] moveBuffers = new int[MAX_DEPTH + 4][256];
    private static final int[][] scoreBuffers = new int[MAX_DEPTH + 4][256];
    private static final int[][] killers = new int[MAX_DEPTH + 4][2];
    private static final int[][][] history = new int[2][64][64];

    private static final int[][] pvTable = new int[MAX_DEPTH + 4][MAX_DEPTH + 4];
    private static final int[] pvLength = new int[MAX_DEPTH + 4];
    private static final int[] prevPv = new int[MAX_DEPTH + 4];
    private static int prevPvLength = 0;

    private static volatile boolean stopRequested;
    private static volatile boolean aborted;
    private static long hardDeadlineNanos;
    private static long nodeLimit;
    private static boolean allowAbort;

    public interface SearchListener {
        void onDepthCompleted(int depth, int score, long nodes, long elapsedMs, int hashfull, String pvLine);
    }

    public static void requestStop() {
        stopRequested = true;
    }

    public static void resizeHash(int sizeMb) {
        tt.resize(sizeMb);
    }

    public static void clearHash() {
        tt.clear();
        clearHeuristics();
    }

    private static void clearHeuristics() {
        for (int p = 0; p < killers.length; p++) {
            killers[p][0] = Move.NONE;
            killers[p][1] = Move.NONE;
        }
        for (int s = 0; s < 2; s++) {
            for (int f = 0; f < 64; f++) {
                for (int t = 0; t < 64; t++) {
                    history[s][f][t] = 0;
                }
            }
        }
    }

    private static void ageHistory() {
        for (int s = 0; s < 2; s++) {
            for (int f = 0; f < 64; f++) {
                for (int t = 0; t < 64; t++) {
                    history[s][f][t] >>= 1;
                }
            }
        }
    }

    public static int findBestMove(Board board, int depth) {
        return findBestMove(board, depth, Long.MAX_VALUE / 4, Long.MAX_VALUE / 4, Long.MAX_VALUE / 4, false, null);
    }

    public static int findBestMove(
            Board board,
            int maxDepth,
            long softLimitMs,
            long hardLimitMs,
            long maxNodes,
            boolean infinite,
            SearchListener listener) {

        nodesSearched = 0;
        lastScore = 0;
        lastDepth = 0;
        prevPvLength = 0;
        stopRequested = false;
        aborted = false;

        ageHistory();
        for (int p = 0; p < killers.length; p++) {
            killers[p][0] = Move.NONE;
            killers[p][1] = Move.NONE;
        }

        long startNanos = System.nanoTime();
        hardDeadlineNanos = (hardLimitMs >= Long.MAX_VALUE / 8)
                ? Long.MAX_VALUE
                : startNanos + hardLimitMs * 1_000_000L;
        nodeLimit = (maxNodes > 0 && maxNodes < Long.MAX_VALUE / 8) ? maxNodes : Long.MAX_VALUE;

        int rootCount = MoveGenerator.generateLegalMoves(board, moveBuffers[0], 0);
        if (rootCount == 0) {
            return Move.NONE;
        }

        int completedBestMove = moveBuffers[0][0];
        int completedBestScore = 0;
        int clampedMaxDepth = Math.min(Math.max(1, maxDepth), MAX_DEPTH);

        for (int depth = 1; depth <= clampedMaxDepth; depth++) {
            if (depth > 1) {
                long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
                if (stopRequested || aborted || elapsedMs >= softLimitMs || nodesSearched >= nodeLimit) {
                    break;
                }
            }

            allowAbort = (depth > 1);

            int score;
            if (depth < 4) {
                score = searchRoot(board, depth, rootCount, -INF, INF, completedBestMove);
            } else {
                int delta = 35;
                int alpha = Math.max(-INF, completedBestScore - delta);
                int beta = Math.min(INF, completedBestScore + delta);

                while (true) {
                    score = searchRoot(board, depth, rootCount, alpha, beta, completedBestMove);
                    if (allowAbort && (stopRequested || aborted)) {
                        break;
                    }
                    if (score <= alpha) {
                        alpha = Math.max(-INF, alpha - delta);
                    } else if (score >= beta) {
                        beta = Math.min(INF, beta + delta);
                    } else {
                        break;
                    }
                    delta *= 2;
                    if (delta >= 450) {
                        alpha = -INF;
                        beta = INF;
                    }
                }
            }

            if (allowAbort && (stopRequested || aborted)) {
                break;
            }

            if (pvLength[0] > 0) {
                completedBestMove = pvTable[0][0];
                prevPvLength = pvLength[0];
                System.arraycopy(pvTable[0], 0, prevPv, 0, prevPvLength);
            } else {
                prevPv[0] = completedBestMove;
                prevPvLength = 1;
            }

            completedBestScore = score;
            lastScore = completedBestScore;
            lastDepth = depth;

            if (listener != null) {
                long elapsedMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
                listener.onDepthCompleted(depth, completedBestScore, nodesSearched, elapsedMs, tt.hashfullPermill(), formatPv());
            }

            if (!infinite && Math.abs(completedBestScore) >= MATE_THRESHOLD) {
                break;
            }
        }

        if (infinite && !stopRequested) {
            while (!stopRequested) {
                try {
                    Thread.sleep(5L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        lastScore = completedBestScore;
        return completedBestMove;
    }

    private static int searchRoot(Board board, int depth, int rootCount, int alpha, int beta, int bestHint) {
        int[] moves = moveBuffers[0];
        int[] scores = scoreBuffers[0];

        int ttIdx = tt.probeIndex(board.zobristKey);
        int ttMove = (ttIdx >= 0) ? tt.getMove(ttIdx) : Move.NONE;
        int pvHint = (prevPvLength > 0) ? prevPv[0] : bestHint;

        scoreMoves(board, moves, scores, rootCount, 0, ttMove, pvHint);

        pvLength[0] = 0;
        int bestScore = -INF;
        int bestMove = moves[0];
        int origAlpha = alpha;

        for (int i = 0; i < rootCount; i++) {
            pickBestMove(moves, scores, i, rootCount);
            int move = moves[i];

            MoveGenerator.makeMove(board, move);
            int score;
            if (i == 0) {
                score = -negamax(board, depth - 1, -beta, -alpha, 1, true);
            } else {
                score = -negamax(board, depth - 1, -alpha - 1, -alpha, 1, false);
                if (!aborted && !stopRequested && score > alpha && score < beta) {
                    score = -negamax(board, depth - 1, -beta, -alpha, 1, true);
                }
            }
            MoveGenerator.unmakeMove(board, move);

            if (allowAbort && (stopRequested || aborted)) {
                return 0;
            }

            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
                if (score > alpha) {
                    alpha = score;
                    updatePv(0, move);
                    if (alpha >= beta) {
                        break;
                    }
                }
            }
        }

        int bound = (bestScore >= beta) ? TranspositionTable.BOUND_LOWER
                : (bestScore > origAlpha ? TranspositionTable.BOUND_EXACT : TranspositionTable.BOUND_UPPER);
        tt.store(board.zobristKey, bestMove, bestScore, depth, bound, 0);
        return bestScore;
    }

    private static int negamax(Board board, int depth, int alpha, int beta, int ply, boolean isPv) {
        if (ply < MAX_DEPTH) {
            pvLength[ply] = ply;
        }
        nodesSearched++;
        if (shouldStop()) {
            return 0;
        }

        if (ply >= MAX_DEPTH) {
            return Evaluator.evaluate(board);
        }

        if (board.isRepetition()) {
            return 0;
        }

        boolean inCheck = MoveGenerator.isKingInCheck(board, board.whiteToMove);
        if (depth <= 0 && !inCheck) {
            if (board.halfMoveClock >= 100) {
                return 0;
            }
            return quiescence(board, alpha, beta, ply);
        }

        int effectiveDepth = depth + (inCheck ? 1 : 0);
        if (effectiveDepth <= 0) {
            effectiveDepth = 1;
        }

        int origAlpha = alpha;
        int ttMove = Move.NONE;
        int ttIdx = tt.probeIndex(board.zobristKey);
        if (ttIdx >= 0) {
            ttMove = tt.getMove(ttIdx);
            if (!isPv && tt.getDepth(ttIdx) >= effectiveDepth) {
                int ttScore = tt.getScore(ttIdx, ply);
                int bound = tt.getBound(ttIdx);
                if (bound == TranspositionTable.BOUND_EXACT) {
                    return ttScore;
                }
                if (bound == TranspositionTable.BOUND_LOWER && ttScore >= beta) {
                    return ttScore;
                }
                if (bound == TranspositionTable.BOUND_UPPER && ttScore <= alpha) {
                    return ttScore;
                }
            }
        }

        // Null-Move Pruning
        int sideIdx = board.whiteToMove ? 1 : 0;
        if (!isPv && !inCheck && effectiveDepth >= 3 && board.nonPawnCount[sideIdx] > 0) {
            int R = 2 + effectiveDepth / 6;
            MoveGenerator.makeNullMove(board);
            int nullScore = -negamax(board, Math.max(0, effectiveDepth - 1 - R), -beta, -beta + 1, ply + 1, false);
            MoveGenerator.unmakeNullMove(board);
            if (allowAbort && (stopRequested || aborted)) {
                return 0;
            }
            if (nullScore >= beta) {
                return (nullScore >= MATE_THRESHOLD) ? beta : nullScore;
            }
        }

        int[] moves = moveBuffers[ply];
        int[] scores = scoreBuffers[ply];
        int pseudoCount = MoveGenerator.generatePseudoLegalMoves(board, moves, 0);

        int pvHint = (isPv && ply < prevPvLength) ? prevPv[ply] : Move.NONE;
        scoreMoves(board, moves, scores, pseudoCount, ply, ttMove, pvHint);

        int legalMoves = 0;
        int bestScore = -INF;
        int bestMove = Move.NONE;
        boolean side = board.whiteToMove;

        for (int i = 0; i < pseudoCount; i++) {
            pickBestMove(moves, scores, i, pseudoCount);
            int move = moves[i];

            MoveGenerator.makeMove(board, move);
            if (MoveGenerator.isKingInCheck(board, side)) {
                MoveGenerator.unmakeMove(board, move);
                continue;
            }
            legalMoves++;

            int score;
            boolean givesCheck = MoveGenerator.isKingInCheck(board, !side);

            if (legalMoves == 1) {
                score = -negamax(board, effectiveDepth - 1, -beta, -alpha, ply + 1, isPv);
            } else {
                int newDepth = effectiveDepth - 1;
                boolean canReduce = effectiveDepth >= 3 && legalMoves >= 4 && !inCheck && !givesCheck && !Move.isTactical(move);
                if (canReduce) {
                    int reduction = (legalMoves >= 8 && effectiveDepth >= 5) ? 2 : 1;
                    int reducedDepth = Math.max(0, newDepth - reduction);
                    score = -negamax(board, reducedDepth, -alpha - 1, -alpha, ply + 1, false);
                    if (!aborted && !stopRequested && score > alpha && reducedDepth < newDepth) {
                        score = -negamax(board, newDepth, -alpha - 1, -alpha, ply + 1, false);
                    }
                } else {
                    score = -negamax(board, newDepth, -alpha - 1, -alpha, ply + 1, false);
                }

                if (isPv && !aborted && !stopRequested && score > alpha && score < beta) {
                    score = -negamax(board, newDepth, -beta, -alpha, ply + 1, true);
                }
            }

            MoveGenerator.unmakeMove(board, move);

            if (allowAbort && (stopRequested || aborted)) {
                return 0;
            }

            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
                if (score > alpha) {
                    alpha = score;
                    if (isPv) {
                        updatePv(ply, move);
                    }
                    if (alpha >= beta) {
                        if (!Move.isTactical(move)) {
                            updateQuietHeuristics(sideIdx, ply, move, effectiveDepth);
                        }
                        break;
                    }
                }
            }
        }

        if (legalMoves == 0) {
            if (inCheck) {
                return -MATE_SCORE + ply;
            }
            return 0;
        }

        if (board.halfMoveClock >= 100) {
            return 0;
        }

        int bound = (bestScore >= beta) ? TranspositionTable.BOUND_LOWER
                : (bestScore > origAlpha ? TranspositionTable.BOUND_EXACT : TranspositionTable.BOUND_UPPER);
        tt.store(board.zobristKey, bestMove, bestScore, effectiveDepth, bound, ply);
        return bestScore;
    }

    private static int quiescence(Board board, int alpha, int beta, int ply) {
        nodesSearched++;
        if (shouldStop()) {
            return 0;
        }

        if (ply >= MAX_DEPTH) {
            return Evaluator.evaluate(board);
        }

        boolean inCheck = MoveGenerator.isKingInCheck(board, board.whiteToMove);
        int standPat = 0;
        int bestScore;

        if (inCheck) {
            bestScore = -INF;
        } else {
            standPat = Evaluator.evaluate(board);
            if (standPat >= beta) {
                return standPat;
            }
            if (standPat > alpha) {
                alpha = standPat;
            }
            bestScore = standPat;
        }

        int[] moves = moveBuffers[ply];
        int[] scores = scoreBuffers[ply];
        int count = inCheck
                ? MoveGenerator.generatePseudoLegalMoves(board, moves, 0)
                : MoveGenerator.generatePseudoLegalCaptures(board, moves, 0);

        scoreMoves(board, moves, scores, count, ply, Move.NONE, Move.NONE);

        boolean side = board.whiteToMove;
        int legalMoves = 0;

        for (int i = 0; i < count; i++) {
            pickBestMove(moves, scores, i, count);
            int move = moves[i];

            if (!inCheck && Move.promo(move) == 0) {
                int victim = board.squares[Move.to(move)];
                int gain = (victim != Board.EMPTY) ? Evaluator.pieceValue(victim) : Evaluator.PAWN;
                if (standPat + gain + 200 < alpha) {
                    continue;
                }
            }

            MoveGenerator.makeMove(board, move);
            if (MoveGenerator.isKingInCheck(board, side)) {
                MoveGenerator.unmakeMove(board, move);
                continue;
            }
            legalMoves++;

            int score = -quiescence(board, -beta, -alpha, ply + 1);
            MoveGenerator.unmakeMove(board, move);

            if (allowAbort && (stopRequested || aborted)) {
                return 0;
            }

            if (score > bestScore) {
                bestScore = score;
                if (score > alpha) {
                    alpha = score;
                    if (alpha >= beta) {
                        break;
                    }
                }
            }
        }

        if (inCheck && legalMoves == 0) {
            return -MATE_SCORE + ply;
        }
        return bestScore;
    }

    private static void scoreMoves(Board board, int[] moves, int[] scores, int count, int ply, int ttMove, int pvHint) {
        int side = board.whiteToMove ? 1 : 0;
        int k1 = killers[ply][0];
        int k2 = killers[ply][1];

        for (int i = 0; i < count; i++) {
            int m = moves[i];
            if (m == ttMove) {
                scores[i] = TT_MOVE_SCORE;
            } else if (m == pvHint) {
                scores[i] = PV_MOVE_SCORE;
            } else if (Move.isCapture(m)) {
                int attacker = board.squares[Move.from(m)];
                int victim = board.squares[Move.to(m)];
                int victimVal = (victim != Board.EMPTY) ? Evaluator.pieceValue(victim) : Evaluator.PAWN;
                int s = CAPTURE_BASE_SCORE + 10 * victimVal - Evaluator.pieceValue(attacker);
                if (Move.promo(m) != 0) {
                    s += PROMO_BASE_SCORE + Evaluator.pieceValue(Move.promo(m));
                }
                scores[i] = s;
            } else if (Move.promo(m) != 0) {
                scores[i] = PROMO_BASE_SCORE + Evaluator.pieceValue(Move.promo(m));
            } else if (m == k1) {
                scores[i] = KILLER_1_SCORE;
            } else if (m == k2) {
                scores[i] = KILLER_2_SCORE;
            } else {
                scores[i] = history[side][Move.from(m)][Move.to(m)];
            }
        }
    }

    private static void pickBestMove(int[] moves, int[] scores, int index, int count) {
        int bestIdx = index;
        int bestScore = scores[index];
        for (int j = index + 1; j < count; j++) {
            if (scores[j] > bestScore) {
                bestScore = scores[j];
                bestIdx = j;
            }
        }
        if (bestIdx != index) {
            int tmpMove = moves[index];
            moves[index] = moves[bestIdx];
            moves[bestIdx] = tmpMove;

            int tmpScore = scores[index];
            scores[index] = scores[bestIdx];
            scores[bestIdx] = tmpScore;
        }
    }

    private static void updateQuietHeuristics(int side, int ply, int move, int depth) {
        if (killers[ply][0] != move) {
            killers[ply][1] = killers[ply][0];
            killers[ply][0] = move;
        }
        int from = Move.from(move);
        int to = Move.to(move);
        int bonus = Math.min(depth * depth, 400);
        int h = history[side][from][to] + bonus;
        if (h > MAX_HISTORY) {
            ageHistory();
            h = history[side][from][to] + bonus;
        }
        history[side][from][to] = Math.min(h, MAX_HISTORY);
    }

    private static void updatePv(int ply, int bestMove) {
        pvTable[ply][ply] = bestMove;
        int childLen = (ply + 1 < MAX_DEPTH) ? pvLength[ply + 1] : ply + 1;
        for (int nextPly = ply + 1; nextPly < childLen; nextPly++) {
            pvTable[ply][nextPly] = pvTable[ply + 1][nextPly];
        }
        pvLength[ply] = Math.max(ply + 1, childLen);
    }

    private static String formatPv() {
        int len = Math.max(1, prevPvLength);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) {
            if (i > 0) sb.append(' ');
            sb.append(Move.toUci(prevPv[i]));
        }
        return sb.toString();
    }

    private static boolean shouldStop() {
        if (!allowAbort) {
            return false;
        }
        if (stopRequested) {
            return true;
        }
        if ((nodesSearched & 1023L) == 0L) {
            if (nodesSearched >= nodeLimit || System.nanoTime() >= hardDeadlineNanos) {
                aborted = true;
                return true;
            }
        }
        return false;
    }
}
