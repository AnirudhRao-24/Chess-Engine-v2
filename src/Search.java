public class Search {
    public static final int MATE_SCORE = 30000;
    public static final int MAX_DEPTH = 64;
    public static final int MATE_THRESHOLD = MATE_SCORE - MAX_DEPTH;
    private static final int INF = 50000;

    private static final int TT_MOVE_SCORE = 10_000_000;
    private static final int PV_MOVE_SCORE = 5_000_000;
    private static final int GOOD_CAP_BASE = 2_000_000;
    private static final int PROMO_BASE = 1_500_000;
    private static final int KILLER_1_SCORE = 900_000;
    private static final int KILLER_2_SCORE = 800_000;
    private static final int COUNTERMOVE_SCORE = 700_000;
    private static final int BAD_CAP_BASE = -500_000;
    private static final int MAX_HISTORY = 32_768;

    private static final int[] SEE_VALUES = {0, 100, 320, 330, 500, 900, 20000};
    private static final int[][] LMR_TABLE = new int[64][64];

    private static final int[] KNIGHT_DR = {-2, -2, -1, -1, 1, 1, 2, 2};
    private static final int[] KNIGHT_DC = {-1, 1, -2, 2, -2, 2, -1, 1};
    private static final int[] DIAG_DR = {-1, -1, 1, 1};
    private static final int[] DIAG_DC = {-1, 1, -1, 1};
    private static final int[] ORTHO_DR = {-1, 1, 0, 0};
    private static final int[] ORTHO_DC = {0, 0, -1, 1};

    static {
        for (int d = 1; d < 64; d++) {
            for (int m = 1; m < 64; m++) {
                LMR_TABLE[d][m] = (int) (0.75 + Math.log(d) * Math.log(m) / 2.25);
            }
        }
    }

    public static long nodesSearched;
    public static int lastScore;
    public static int lastDepth;

    private static final TranspositionTable tt = new TranspositionTable(64);
    private static final int[][] moveBuffers = new int[MAX_DEPTH + 6][256];
    private static final int[][] scoreBuffers = new int[MAX_DEPTH + 6][256];
    private static final int[][] quietTriedBuffers = new int[MAX_DEPTH + 6][64];
    private static final int[][] capTriedBuffers = new int[MAX_DEPTH + 6][64];
    private static final int[][] killers = new int[MAX_DEPTH + 6][2];
    private static final int[][][] history = new int[2][64][64];
    private static final int[][][] captureHistory = new int[13][64][7];
    private static final int[][] counterMoves = new int[13][64];

    private static final int[] moveStack = new int[MAX_DEPTH + 6];
    private static final int[] pieceStack = new int[MAX_DEPTH + 6];
    private static final int[] evalStack = new int[MAX_DEPTH + 6];
    private static final int[] excludedStack = new int[MAX_DEPTH + 6];
    private static final long[] rootMoveNodes = new long[256];
    private static final int[] seeGain = new int[32];

    private static final int[][] pvTable = new int[MAX_DEPTH + 6][MAX_DEPTH + 6];
    private static final int[] pvLength = new int[MAX_DEPTH + 6];
    private static final int[] prevPv = new int[MAX_DEPTH + 6];
    private static int prevPvLength = 0;

    private static volatile boolean stopRequested;
    private static volatile boolean aborted;
    private static long hardDeadlineNanos;
    private static long nodeLimit;
    private static boolean allowAbort;

    public interface SearchListener {
        void onDepthCompleted(int depth, int score, long nodes, long elapsedMs, int hashfullPermill, String pvLine);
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
        for (int s = 0; s < 2; s++) {
            for (int f = 0; f < 64; f++) {
                for (int t = 0; t < 64; t++) {
                    history[s][f][t] = 0;
                }
            }
        }
        for (int p = 0; p < 13; p++) {
            for (int t = 0; t < 64; t++) {
                counterMoves[p][t] = Move.NONE;
                for (int v = 0; v < 7; v++) {
                    captureHistory[p][t][v] = 0;
                }
            }
        }
        for (int p = 0; p < killers.length; p++) {
            killers[p][0] = Move.NONE;
            killers[p][1] = Move.NONE;
        }
    }

    private static void ageHistory() {
        for (int s = 0; s < 2; s++) {
            for (int f = 0; f < 64; f++) {
                for (int t = 0; t < 64; t++) {
                    history[s][f][t] /= 2;
                }
            }
        }
        for (int p = 0; p < 13; p++) {
            for (int t = 0; t < 64; t++) {
                for (int v = 0; v < 7; v++) {
                    captureHistory[p][t][v] /= 2;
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
            excludedStack[p] = Move.NONE;
            evalStack[p] = -INF;
            moveStack[p] = Move.NONE;
            pieceStack[p] = 6;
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
        if (rootCount == 1 && !infinite && softLimitMs < Long.MAX_VALUE / 8) {
            maxDepth = Math.min(maxDepth, 4);
        }

        int completedBestMove = moveBuffers[0][0];
        int completedBestScore = 0;
        int clampedMaxDepth = Math.min(Math.max(1, maxDepth), MAX_DEPTH);
        int stability = 0;
        int prevBest = Move.NONE;

        for (int depth = 1; depth <= clampedMaxDepth; depth++) {
            if (depth > 1) {
                long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
                long effSoft = softLimitMs;
                if (softLimitMs < Long.MAX_VALUE / 8 && depth >= 6) {
                    int bestIdx = 0;
                    for (int i = 0; i < rootCount; i++) {
                        if (moveBuffers[0][i] == completedBestMove) {
                            bestIdx = i;
                            break;
                        }
                    }
                    long totalNodes = 0;
                    for (int i = 0; i < rootCount; i++) {
                        totalNodes += rootMoveNodes[i];
                    }
                    double bmFrac = (totalNodes > 0) ? ((double) rootMoveNodes[bestIdx] / totalNodes) : 0.5;
                    double mult = 1.45 - 0.85 * bmFrac;
                    if (stability >= 4) mult *= 0.80;
                    else if (stability == 0) mult *= 1.20;
                    effSoft = Math.min(hardLimitMs, Math.max(10L, (long) (softLimitMs * mult)));
                }
                if (stopRequested || aborted || elapsedMs >= effSoft || nodesSearched >= nodeLimit) {
                    break;
                }
            }

            allowAbort = (depth > 1);

            int score;
            if (depth < 4) {
                score = searchRoot(board, depth, rootCount, -INF, INF, completedBestMove);
            } else {
                int delta = 20;
                int alpha = Math.max(-INF, completedBestScore - delta);
                int beta = Math.min(INF, completedBestScore + delta);

                while (true) {
                    score = searchRoot(board, depth, rootCount, alpha, beta, completedBestMove);
                    if (allowAbort && (stopRequested || aborted)) {
                        break;
                    }
                    if (score <= alpha) {
                        beta = (alpha + beta) / 2;
                        alpha = Math.max(-INF, alpha - delta);
                    } else if (score >= beta) {
                        beta = Math.min(INF, beta + delta);
                    } else {
                        break;
                    }
                    delta += delta / 2;
                    if (delta >= 400) {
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

            if (completedBestMove == prevBest) {
                stability++;
            } else {
                stability = 0;
                prevBest = completedBestMove;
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
        for (int i = 0; i < rootCount; i++) {
            rootMoveNodes[i] = 0L;
        }

        pvLength[0] = 0;
        int bestScore = -INF;
        int bestMove = moves[0];
        int origAlpha = alpha;

        for (int i = 0; i < rootCount; i++) {
            pickBestMove(moves, scores, i, rootCount);
            int move = moves[i];
            int movedIdx = board.squares[Move.from(move)] + 6;
            long startNodes = nodesSearched;

            moveStack[0] = move;
            pieceStack[0] = movedIdx;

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
            rootMoveNodes[i] += (nodesSearched - startNodes);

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
        if (board.halfMoveClock >= 100) {
            return 0;
        }

        boolean inCheck = MoveGenerator.isKingInCheck(board, board.whiteToMove);
        if (depth <= 0 && !inCheck) {
            return quiescence(board, alpha, beta, ply);
        }

        int effectiveDepth = depth + (inCheck ? 1 : 0);
        if (effectiveDepth <= 0) {
            effectiveDepth = 1;
        }

        int origAlpha = alpha;
        int excludedMove = excludedStack[ply];
        int ttMove = Move.NONE;
        int ttScore = 0;
        int ttDepth = -1;
        int ttBound = TranspositionTable.BOUND_NONE;

        if (excludedMove == Move.NONE) {
            int ttIdx = tt.probeIndex(board.zobristKey);
            if (ttIdx >= 0) {
                ttMove = tt.getMove(ttIdx);
                ttDepth = tt.getDepth(ttIdx);
                ttScore = tt.getScore(ttIdx, ply);
                ttBound = tt.getBound(ttIdx);
                if (!isPv && ttDepth >= effectiveDepth) {
                    if (ttBound == TranspositionTable.BOUND_EXACT) {
                        return ttScore;
                    }
                    if (ttBound == TranspositionTable.BOUND_LOWER && ttScore >= beta) {
                        return ttScore;
                    }
                    if (ttBound == TranspositionTable.BOUND_UPPER && ttScore <= alpha) {
                        return ttScore;
                    }
                }
            }
        }

        int sideIdx = board.whiteToMove ? 1 : 0;
        int staticEval = inCheck ? -INF : Evaluator.evaluate(board);
        evalStack[ply] = staticEval;
        boolean improving = !inCheck && ply >= 2 && evalStack[ply - 2] != -INF && staticEval > evalStack[ply - 2];

        // 1. Reverse Futility Pruning (RFP)
        if (!isPv && !inCheck && excludedMove == Move.NONE && effectiveDepth <= 8) {
            int margin = 75 * (effectiveDepth - (improving ? 1 : 0));
            if (staticEval - margin >= beta) {
                return staticEval;
            }
        }

        // 2. Razoring
        if (!isPv && !inCheck && excludedMove == Move.NONE && effectiveDepth <= 2) {
            if (staticEval + 185 * effectiveDepth <= alpha) {
                int qScore = quiescence(board, alpha, beta, ply);
                if (allowAbort && (stopRequested || aborted)) {
                    return 0;
                }
                if (qScore <= alpha) {
                    return qScore;
                }
            }
        }

        // 3. Null-Move Pruning (NMP)
        if (!isPv && !inCheck && excludedMove == Move.NONE
                && effectiveDepth >= 3 && staticEval >= beta && board.nonPawnCount[sideIdx] > 0) {
            int r = 3 + effectiveDepth / 5 + Math.min(3, (staticEval - beta) / 200);
            moveStack[ply] = Move.NONE;
            pieceStack[ply] = 6;
            MoveGenerator.makeNullMove(board);
            int nullScore = -negamax(board, Math.max(0, effectiveDepth - 1 - r), -beta, -beta + 1, ply + 1, false);
            MoveGenerator.unmakeNullMove(board);
            if (allowAbort && (stopRequested || aborted)) {
                return 0;
            }
            if (nullScore >= beta) {
                return (nullScore >= MATE_THRESHOLD) ? beta : nullScore;
            }
        }

        // 4. ProbCut
        if (!isPv && !inCheck && excludedMove == Move.NONE
                && effectiveDepth >= 5 && Math.abs(beta) < MATE_THRESHOLD - 100) {
            int probBeta = beta + 180 - 45 * (improving ? 1 : 0);
            boolean skipProbCut = (ttBound != TranspositionTable.BOUND_NONE && ttDepth >= effectiveDepth - 3 && ttScore < probBeta
                    && (ttBound == TranspositionTable.BOUND_UPPER || ttBound == TranspositionTable.BOUND_EXACT));
            if (!skipProbCut) {
                int[] pcMoves = moveBuffers[ply];
                int[] pcScores = scoreBuffers[ply];
                int pcCount = MoveGenerator.generatePseudoLegalCaptures(board, pcMoves, 0);
                for (int i = 0; i < pcCount; i++) {
                    int m = pcMoves[i];
                    int victim = board.squares[Move.to(m)];
                    int vVal = (victim != Board.EMPTY) ? Evaluator.pieceValue(victim) : Evaluator.PAWN;
                    int aVal = Evaluator.pieceValue(board.squares[Move.from(m)]);
                    pcScores[i] = 16 * vVal - aVal;
                }
                int pcSeeMin = Math.max(0, probBeta - staticEval);
                boolean side = board.whiteToMove;
                for (int i = 0; i < pcCount; i++) {
                    pickBestMove(pcMoves, pcScores, i, pcCount);
                    int m = pcMoves[i];
                    if (see(board, m) < pcSeeMin) {
                        continue;
                    }
                    int movedIdx = board.squares[Move.from(m)] + 6;
                    MoveGenerator.makeMove(board, m);
                    if (MoveGenerator.isKingInCheck(board, side)) {
                        MoveGenerator.unmakeMove(board, m);
                        continue;
                    }
                    moveStack[ply] = m;
                    pieceStack[ply] = movedIdx;
                    int pcScore = -quiescence(board, -probBeta, -probBeta + 1, ply + 1);
                    if (!(allowAbort && (stopRequested || aborted)) && pcScore >= probBeta) {
                        pcScore = -negamax(board, effectiveDepth - 4, -probBeta, -probBeta + 1, ply + 1, false);
                    }
                    MoveGenerator.unmakeMove(board, m);
                    if (allowAbort && (stopRequested || aborted)) {
                        return 0;
                    }
                    if (pcScore >= probBeta) {
                        tt.store(board.zobristKey, m, pcScore, effectiveDepth - 3, TranspositionTable.BOUND_LOWER, ply);
                        return pcScore;
                    }
                }
            }
        }

        // 5. Internal Iterative Reduction (IIR)
        if (effectiveDepth >= 4 && ttMove == Move.NONE && excludedMove == Move.NONE) {
            effectiveDepth--;
        }

        int[] moves = moveBuffers[ply];
        int[] scores = scoreBuffers[ply];
        int pseudoCount = MoveGenerator.generatePseudoLegalMoves(board, moves, 0);

        int pvHint = (isPv && ply < prevPvLength) ? prevPv[ply] : Move.NONE;
        scoreMoves(board, moves, scores, pseudoCount, ply, ttMove, pvHint);

        int[] quietTried = quietTriedBuffers[ply];
        int[] capTried = capTriedBuffers[ply];
        int quietTriedCount = 0;
        int capTriedCount = 0;

        int legalMoves = 0;
        int quietMovesSeen = 0;
        int bestScore = -INF;
        int bestMove = Move.NONE;
        boolean side = board.whiteToMove;

        for (int i = 0; i < pseudoCount; i++) {
            pickBestMove(moves, scores, i, pseudoCount);
            int move = moves[i];
            if (move == excludedMove) {
                continue;
            }

            boolean isTactical = Move.isTactical(move);

            // Pre-make pruning (LMP, Futility, History, SEE)
            if (!isPv && !inCheck && legalMoves > 0 && bestScore > -MATE_THRESHOLD) {
                if (!isTactical) {
                    int lmpLimit = (3 + effectiveDepth * effectiveDepth) / (improving ? 1 : 2);
                    if (effectiveDepth <= 6 && quietMovesSeen >= lmpLimit) {
                        continue;
                    }
                    if (effectiveDepth <= 5 && staticEval + 95 + 75 * effectiveDepth <= alpha) {
                        continue;
                    }
                    int qHist = history[sideIdx][Move.from(move)][Move.to(move)];
                    if (effectiveDepth <= 3 && qHist < -2048 * effectiveDepth) {
                        continue;
                    }
                }
                if (effectiveDepth <= 6) {
                    int seeThresh = isTactical ? (-90 * effectiveDepth) : (-55 * effectiveDepth);
                    if (see(board, move) < seeThresh) {
                        continue;
                    }
                }
            }

            // Singular Extension + Multi-Cut + Negative Extension
            int extension = 0;
            if (effectiveDepth >= 7
                    && ply > 0
                    && i == 0
                    && move == ttMove
                    && excludedMove == Move.NONE
                    && ttBound != TranspositionTable.BOUND_UPPER
                    && ttDepth >= effectiveDepth - 3
                    && Math.abs(ttScore) < MATE_THRESHOLD - 100) {
                int sBeta = ttScore - 2 * effectiveDepth;
                int sDepth = (effectiveDepth - 1) / 2;
                excludedStack[ply] = move;
                int sScore = negamax(board, sDepth, sBeta - 1, sBeta, ply, false);
                excludedStack[ply] = Move.NONE;
                if (allowAbort && (stopRequested || aborted)) {
                    return 0;
                }

                // Restore move buffer & scoring because singular sub-search overwrote moveBuffers[ply]
                pseudoCount = MoveGenerator.generatePseudoLegalMoves(board, moves, 0);
                scoreMoves(board, moves, scores, pseudoCount, ply, ttMove, pvHint);
                // Re-locate ttMove at current position if shifted
                i = 0;
                for (int k = 0; k < pseudoCount; k++) {
                    if (moves[k] == move) {
                        int tm = moves[0]; moves[0] = moves[k]; moves[k] = tm;
                        int ts = scores[0]; scores[0] = scores[k]; scores[k] = ts;
                        break;
                    }
                }

                if (sScore < sBeta) {
                    extension = 1;
                    if (!isPv && sScore < sBeta - 25 && ply < MAX_DEPTH - 8) {
                        extension = 2;
                    }
                } else if (sBeta >= beta) {
                    return sBeta;
                } else if (ttScore >= beta) {
                    extension = -1;
                }
            }

            int movedIdx = board.squares[Move.from(move)] + 6;
            int capType = getCaptureType(board, move);

            MoveGenerator.makeMove(board, move);
            if (MoveGenerator.isKingInCheck(board, side)) {
                MoveGenerator.unmakeMove(board, move);
                continue;
            }
            legalMoves++;
            if (!isTactical) {
                quietMovesSeen++;
            }

            moveStack[ply] = move;
            pieceStack[ply] = movedIdx;

            int newDepth = Math.max(0, effectiveDepth - 1 + extension);
            int score;
            boolean givesCheck = MoveGenerator.isKingInCheck(board, !side);

            if (legalMoves == 1) {
                score = -negamax(board, newDepth, -beta, -alpha, ply + 1, isPv);
            } else {
                int reduction = 0;
                if (effectiveDepth >= 3 && legalMoves >= 3 && !isTactical && !inCheck) {
                    reduction = LMR_TABLE[Math.min(63, effectiveDepth)][Math.min(63, legalMoves)];
                    if (!isPv) reduction++;
                    if (!improving) reduction++;
                    if (givesCheck) reduction--;
                    if (move == killers[ply][0] || move == killers[ply][1]) reduction--;
                    reduction -= history[sideIdx][Move.from(move)][Move.to(move)] / 8192;
                    reduction = Math.max(0, Math.min(newDepth - 1, reduction));
                }

                score = -negamax(board, newDepth - reduction, -alpha - 1, -alpha, ply + 1, false);
                if (!aborted && !stopRequested && reduction > 0 && score > alpha) {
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
                        if (!isTactical) {
                            updateQuietHeuristics(sideIdx, ply, move, effectiveDepth, quietTriedCount);
                        } else {
                            updateCaptureHeuristics(board, ply, movedIdx, Move.to(move), capType, effectiveDepth, capTriedCount);
                        }
                        break;
                    }
                }
            }

            if (!isTactical && quietTriedCount < 64) {
                quietTried[quietTriedCount++] = move;
            } else if (isTactical && capTriedCount < 64) {
                capTried[capTriedCount++] = move;
            }
        }

        if (legalMoves == 0) {
            if (inCheck) {
                return -MATE_SCORE + ply;
            }
            return 0;
        }

        if (excludedMove == Move.NONE) {
            int bound = (bestScore >= beta) ? TranspositionTable.BOUND_LOWER
                    : (bestScore > origAlpha ? TranspositionTable.BOUND_EXACT : TranspositionTable.BOUND_UPPER);
            tt.store(board.zobristKey, bestMove, bestScore, effectiveDepth, bound, ply);
        }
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
        int ttIdx = tt.probeIndex(board.zobristKey);
        int ttMove = Move.NONE;
        if (ttIdx >= 0) {
            ttMove = tt.getMove(ttIdx);
            int ttScore = tt.getScore(ttIdx, ply);
            int ttBound = tt.getBound(ttIdx);
            if (ttBound == TranspositionTable.BOUND_EXACT
                    || (ttBound == TranspositionTable.BOUND_LOWER && ttScore >= beta)
                    || (ttBound == TranspositionTable.BOUND_UPPER && ttScore <= alpha)) {
                return ttScore;
            }
        }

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

        scoreMoves(board, moves, scores, count, ply, ttMove, Move.NONE);

        boolean side = board.whiteToMove;
        int legalMoves = 0;
        int bestMove = Move.NONE;
        int origAlpha = alpha;

        for (int i = 0; i < count; i++) {
            pickBestMove(moves, scores, i, count);
            int move = moves[i];

            if (!inCheck) {
                if (Move.promo(move) == 0) {
                    int victim = board.squares[Move.to(move)];
                    int gain = (victim != Board.EMPTY) ? Evaluator.pieceValue(victim) : Evaluator.PAWN;
                    if (standPat + gain + 200 < alpha) {
                        continue;
                    }
                }
                if (see(board, move) < 0) {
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
                bestMove = move;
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
        int bound = (bestScore >= beta) ? TranspositionTable.BOUND_LOWER
                : (bestScore > origAlpha ? TranspositionTable.BOUND_EXACT : TranspositionTable.BOUND_UPPER);
        tt.store(board.zobristKey, bestMove, bestScore, 0, bound, ply);
        return bestScore;
    }

    private static void scoreMoves(Board board, int[] moves, int[] scores, int count, int ply, int ttMove, int pvHint) {
        int side = board.whiteToMove ? 1 : 0;
        int k1 = killers[ply][0];
        int k2 = killers[ply][1];
        int prevMove = (ply > 0) ? moveStack[ply - 1] : Move.NONE;
        int prevPiece = (ply > 0) ? pieceStack[ply - 1] : 6;
        int cm = (prevMove != Move.NONE) ? counterMoves[prevPiece][Move.to(prevMove)] : Move.NONE;

        for (int i = 0; i < count; i++) {
            int m = moves[i];
            if (m == ttMove) {
                scores[i] = TT_MOVE_SCORE;
            } else if (m == pvHint) {
                scores[i] = PV_MOVE_SCORE;
            } else if (Move.isCapture(m) || Move.isEnPassant(m)) {
                int attacker = board.squares[Move.from(m)];
                int victimType = getCaptureType(board, m);
                int victimVal = SEE_VALUES[victimType];
                int attackerVal = SEE_VALUES[Math.abs(attacker)];
                int mvvLva = 16 * victimVal - attackerVal + captureHistory[attacker + 6][Move.to(m)][victimType] / 8;
                int promo = Move.promo(m);
                if (promo != 0) {
                    mvvLva += 10 * SEE_VALUES[promo];
                }
                scores[i] = (see(board, m) >= 0) ? (GOOD_CAP_BASE + mvvLva) : (BAD_CAP_BASE + mvvLva);
            } else if (Move.promo(m) != 0) {
                scores[i] = PROMO_BASE + SEE_VALUES[Move.promo(m)];
            } else if (m == k1) {
                scores[i] = KILLER_1_SCORE;
            } else if (m == k2) {
                scores[i] = KILLER_2_SCORE;
            } else if (m == cm) {
                scores[i] = COUNTERMOVE_SCORE;
            } else {
                scores[i] = history[side][Move.from(m)][Move.to(m)];
            }
        }
    }

    private static int getCaptureType(Board board, int move) {
        if (Move.isEnPassant(move)) {
            return Board.WP;
        }
        int victim = board.squares[Move.to(move)];
        return (victim != Board.EMPTY) ? Math.abs(victim) : 0;
    }

    public static int see(Board board, int move) {
        int from = Move.from(move);
        int to = Move.to(move);
        int attacker = board.squares[from];
        if (attacker == Board.EMPTY) {
            return 0;
        }

        int promo = Move.promo(move);
        boolean isEp = Move.isEnPassant(move);
        int target = board.squares[to];
        int initialGain = isEp ? SEE_VALUES[Board.WP] : ((target != Board.EMPTY) ? SEE_VALUES[Math.abs(target)] : 0);
        if (promo != 0) {
            initialGain += SEE_VALUES[promo] - SEE_VALUES[Board.WP];
        }

        int[] gain = seeGain;
        int d = 0;
        gain[0] = initialGain;

        int attackerType = (promo != 0) ? promo : Math.abs(attacker);
        long removed = 1L << from;
        if (isEp) {
            int capSq = board.whiteToMove ? (to + 8) : (to - 8);
            removed |= (1L << capSq);
        }

        boolean side = !board.whiteToMove;
        while (d < 30) {
            long bestAtt = findLeastValuableAttacker(board, to, side, removed);
            if (bestAtt == 0L) {
                break;
            }
            d++;
            gain[d] = SEE_VALUES[attackerType] - gain[d - 1];
            int sq = (int) (bestAtt & 63L);
            attackerType = (int) ((bestAtt >>> 6) & 7L);
            removed |= (1L << sq);
            side = !side;
            if (Math.max(-gain[d - 1], gain[d]) < 0) {
                break;
            }
        }

        while (d > 0) {
            gain[d - 1] = -Math.max(-gain[d - 1], gain[d]);
            d--;
        }
        return gain[0];
    }

    private static long findLeastValuableAttacker(Board board, int to, boolean byWhite, long removed) {
        int tr = to >>> 3;
        int tc = to & 7;
        int pawn = byWhite ? Board.WP : Board.BP;
        int pRow = byWhite ? (tr + 1) : (tr - 1);
        if ((pRow & ~7) == 0) {
            if (tc > 0) {
                int s = (pRow << 3) | (tc - 1);
                if ((removed & (1L << s)) == 0L && board.squares[s] == pawn) {
                    return s | ((long) Board.WP << 6);
                }
            }
            if (tc < 7) {
                int s = (pRow << 3) | (tc + 1);
                if ((removed & (1L << s)) == 0L && board.squares[s] == pawn) {
                    return s | ((long) Board.WP << 6);
                }
            }
        }

        int knight = byWhite ? Board.WN : Board.BN;
        for (int k = 0; k < 8; k++) {
            int nr = tr + KNIGHT_DR[k];
            int nc = tc + KNIGHT_DC[k];
            if ((nr & ~7) == 0 && (nc & ~7) == 0) {
                int s = (nr << 3) | nc;
                if ((removed & (1L << s)) == 0L && board.squares[s] == knight) {
                    return s | ((long) Board.WN << 6);
                }
            }
        }

        int bishop = byWhite ? Board.WB : Board.BB;
        int rook = byWhite ? Board.WR : Board.BR;
        int queen = byWhite ? Board.WQ : Board.BQ;
        int queenCandidateSq = -1;

        for (int dir = 0; dir < 4; dir++) {
            int dr = DIAG_DR[dir], dc = DIAG_DC[dir];
            int r = tr + dr, c = tc + dc;
            while ((r & ~7) == 0 && (c & ~7) == 0) {
                int s = (r << 3) | c;
                if ((removed & (1L << s)) == 0L) {
                    int p = board.squares[s];
                    if (p != Board.EMPTY) {
                        if (p == bishop) {
                            return s | ((long) Board.WB << 6);
                        }
                        if (p == queen && queenCandidateSq < 0) {
                            queenCandidateSq = s;
                        }
                        break;
                    }
                }
                r += dr;
                c += dc;
            }
        }

        for (int dir = 0; dir < 4; dir++) {
            int dr = ORTHO_DR[dir], dc = ORTHO_DC[dir];
            int r = tr + dr, c = tc + dc;
            while ((r & ~7) == 0 && (c & ~7) == 0) {
                int s = (r << 3) | c;
                if ((removed & (1L << s)) == 0L) {
                    int p = board.squares[s];
                    if (p != Board.EMPTY) {
                        if (p == rook) {
                            return s | ((long) Board.WR << 6);
                        }
                        if (p == queen && queenCandidateSq < 0) {
                            queenCandidateSq = s;
                        }
                        break;
                    }
                }
                r += dr;
                c += dc;
            }
        }

        if (queenCandidateSq >= 0) {
            return queenCandidateSq | ((long) Board.WQ << 6);
        }

        int kSq = board.kingSq[byWhite ? 1 : 0];
        if (kSq >= 0 && (removed & (1L << kSq)) == 0L) {
            if (Math.abs((kSq >>> 3) - tr) <= 1 && Math.abs((kSq & 7) - tc) <= 1) {
                return kSq | ((long) Board.WK << 6);
            }
        }
        return 0L;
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

    private static void updateQuietHeuristics(int side, int ply, int move, int depth, int quietTriedCount) {
        if (killers[ply][0] != move) {
            killers[ply][1] = killers[ply][0];
            killers[ply][0] = move;
        }
        if (ply > 0 && moveStack[ply - 1] != Move.NONE) {
            counterMoves[pieceStack[ply - 1]][Move.to(moveStack[ply - 1])] = move;
        }
        int bonus = Math.min(depth * depth * 32, 4096);
        addQuietHistory(side, Move.from(move), Move.to(move), bonus);

        int[] tried = quietTriedBuffers[ply];
        for (int i = 0; i < quietTriedCount; i++) {
            int qm = tried[i];
            addQuietHistory(side, Move.from(qm), Move.to(qm), -bonus);
        }
    }

    private static void addQuietHistory(int side, int from, int to, int delta) {
        int cur = history[side][from][to];
        history[side][from][to] = cur + delta - (cur * Math.abs(delta)) / MAX_HISTORY;
    }

    private static void updateCaptureHeuristics(Board board, int ply, int movedIdx, int to, int victimType, int depth, int capTriedCount) {
        int bonus = Math.min(depth * depth * 32, 4096);
        if (victimType > 0) {
            addCaptureHistory(movedIdx, to, victimType, bonus);
        }
        int[] tried = capTriedBuffers[ply];
        for (int i = 0; i < capTriedCount; i++) {
            int cm = tried[i];
            int cVictim = getCaptureType(board, cm);
            if (cVictim > 0) {
                int cAttacker = board.squares[Move.from(cm)] + 6;
                addCaptureHistory(cAttacker, Move.to(cm), cVictim, -bonus / 2);
            }
        }
    }

    private static void addCaptureHistory(int movedIdx, int to, int victimType, int delta) {
        int cur = captureHistory[movedIdx][to][victimType];
        captureHistory[movedIdx][to][victimType] = cur + delta - (cur * Math.abs(delta)) / MAX_HISTORY;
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
