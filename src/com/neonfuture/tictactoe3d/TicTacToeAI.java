package com.neonfuture.tictactoe3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Easy / Medium / Hard (perfect minimax) tic tac toe opponents. */
public final class TicTacToeAI {

    public static final String[] NAMES = {"EASY", "MEDIUM", "HARD"};
    public static final String[] DESCRIPTORS = {
            "Relaxed random play",
            "Blocks and builds threats",
            "Perfect minimax play"
    };

    private static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };

    private static final Random RNG = new Random();

    private TicTacToeAI() {
    }

    public static int bestMove(int[] board, int me, int difficulty) {
        List<Integer> empties = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (board[i] == 0) empties.add(i);
        }
        if (empties.isEmpty()) return -1;
        if (difficulty <= 0) {
            return empties.get(RNG.nextInt(empties.size()));
        }
        if (difficulty == 1) {
            return mediumMove(board, me, empties);
        }
        return hardMove(board, me);
    }

    private static int mediumMove(int[] board, int me, List<Integer> empties) {
        int opp = 3 - me;
        // take an immediate win
        for (int i : empties) {
            board[i] = me;
            if (winnerOf(board) == me) {
                board[i] = 0;
                return i;
            }
            board[i] = 0;
        }
        // block the opponent
        for (int i : empties) {
            board[i] = opp;
            if (winnerOf(board) == opp) {
                board[i] = 0;
                return i;
            }
            board[i] = 0;
        }
        // build a double threat when possible
        for (int i : empties) {
            board[i] = me;
            int threats = 0;
            for (int j : empties) {
                if (j == i) continue;
                board[j] = me;
                if (winnerOf(board) == me) threats++;
                board[j] = 0;
            }
            board[i] = 0;
            if (threats >= 2) return i;
        }
        if (board[4] == 0) return 4;
        List<Integer> corners = new ArrayList<>();
        for (int c : new int[]{0, 2, 6, 8}) {
            if (board[c] == 0) corners.add(c);
        }
        if (!corners.isEmpty()) return corners.get(RNG.nextInt(corners.size()));
        // never walk into a losing shape if avoidable
        int fallback = empties.get(RNG.nextInt(empties.size()));
        for (int i : empties) {
            board[i] = me;
            boolean safe = winnerOf(board) != 3 - me;
            board[i] = 0;
            if (safe) {
                fallback = i;
                break;
            }
        }
        return fallback;
    }

    private static int hardMove(int[] board, int me) {
        int bestScore = Integer.MIN_VALUE;
        int best = -1;
        for (int i = 0; i < 9; i++) {
            if (board[i] != 0) continue;
            board[i] = me;
            int score = minimax(board, 3 - me, me, 1, Integer.MIN_VALUE + 1, Integer.MAX_VALUE);
            board[i] = 0;
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private static int minimax(int[] board, int player, int me, int depth, int alpha, int beta) {
        int w = winnerOf(board);
        if (w == me) return 10 - depth;
        if (w == 3 - me) return depth - 10;
        if (isFull(board)) return 0;

        if (player == me) {
            int best = Integer.MIN_VALUE;
            for (int i = 0; i < 9; i++) {
                if (board[i] != 0) continue;
                board[i] = player;
                best = Math.max(best, minimax(board, 3 - player, me, depth + 1, alpha, beta));
                board[i] = 0;
                alpha = Math.max(alpha, best);
                if (beta <= alpha) break;
            }
            return best;
        } else {
            int best = Integer.MAX_VALUE;
            for (int i = 0; i < 9; i++) {
                if (board[i] != 0) continue;
                board[i] = player;
                best = Math.min(best, minimax(board, 3 - player, me, depth + 1, alpha, beta));
                board[i] = 0;
                beta = Math.min(beta, best);
                if (beta <= alpha) break;
            }
            return best;
        }
    }

    public static int winnerOf(int[] b) {
        for (int[] line : LINES) {
            int a0 = b[line[0]];
            if (a0 != 0 && a0 == b[line[1]] && a0 == b[line[2]]) return a0;
        }
        return 0;
    }

    public static int[] winningLine(int[] b) {
        for (int[] line : LINES) {
            int a0 = b[line[0]];
            if (a0 != 0 && a0 == b[line[1]] && a0 == b[line[2]]) {
                return new int[]{line[0], line[1], line[2]};
            }
        }
        return null;
    }

    public static boolean isFull(int[] b) {
        for (int i = 0; i < 9; i++) {
            if (b[i] == 0) return false;
        }
        return true;
    }
}
