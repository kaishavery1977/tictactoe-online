package com.neonfuture.tictactoe3d;

/**
 * Pure board rules shared by the AI, local game flow and tests.
 *
 * Board encoding: 0 = empty, 1 = X, 2 = O. Cells are indexed 0..8 in
 * row-major order. This class has no Android dependencies, so it can be
 * unit-tested with a plain JVM.
 */
public final class TicTacToeRules {

    public static final int EMPTY = 0;
    public static final int X = 1;
    public static final int O = 2;

    public static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };

    private TicTacToeRules() {
    }

    /** Returns 1 or 2 if that side has a completed line, otherwise 0. */
    public static int winnerOf(int[] b) {
        for (int[] line : LINES) {
            int first = b[line[0]];
            if (first != EMPTY && first == b[line[1]] && first == b[line[2]]) return first;
        }
        return EMPTY;
    }

    /** Returns a copy of the first winning line, or null if there is none. */
    public static int[] winningLine(int[] b) {
        for (int[] line : LINES) {
            int first = b[line[0]];
            if (first != EMPTY && first == b[line[1]] && first == b[line[2]]) {
                return new int[]{line[0], line[1], line[2]};
            }
        }
        return null;
    }

    /** Returns true when every cell is occupied. */
    public static boolean isFull(int[] b) {
        for (int cell : b) {
            if (cell == EMPTY) return false;
        }
        return true;
    }
}
