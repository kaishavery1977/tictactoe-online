package com.neonfuture.tictactoe3d;

import java.util.Arrays;

/**
 * Dependency-free unit tests for TicTacToeAI.
 *
 * Compile & run (no test framework needed):
 *   javac -d .build/test-classes src/com/neonfuture/tictactoe3d/TicTacToeAI.java \
 *         tests/TicTacToeAITest.java
 *   java  -cp .build/test-classes com.neonfuture.tictactoe3d.TicTacToeAITest
 *
 * Exit code 0 = all checks pass; 1 = at least one failure.
 */
public final class TicTacToeAITest {

    private static int passed = 0, failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("  PASS  " + name); }
        else    { failed++; System.out.println("  FAIL  " + name); }
    }

    public static void main(String[] args) {
        System.out.println("TicTacToeAI tests");

        // --- winner detection ---
        check("row win detected",
            TicTacToeAI.winnerOf(new int[]{1,1,1, 0,0,0, 0,0,0}) == 1);
        check("column win detected",
            TicTacToeAI.winnerOf(new int[]{2,0,0, 2,0,0, 2,0,0}) == 2);
        check("diagonal win detected",
            TicTacToeAI.winnerOf(new int[]{1,0,2, 0,1,0, 2,0,1}) == 1);
        check("anti-diagonal win detected",
            TicTacToeAI.winnerOf(new int[]{0,0,2, 0,2,0, 2,0,0}) == 2);
        check("draw board has no winner",
            TicTacToeAI.winnerOf(new int[]{1,2,1, 1,2,2, 2,1,1}) == 0);
        check("winningLine returns the line",
            Arrays.equals(TicTacToeAI.winningLine(new int[]{0,0,0, 1,1,1, 2,2,0}),
                          new int[]{3,4,5}));
        check("isFull on full board",
            TicTacToeAI.isFull(new int[]{1,2,1, 1,2,2, 2,1,1}));
        check("isFull false with an empty cell",
            !TicTacToeAI.isFull(new int[]{1,2,1, 1,0,2, 2,1,1}));

        // --- Easy: always a legal empty cell ---
        int[] b = new int[9];
        int m = TicTacToeAI.bestMove(b, 1, 0);
        check("Easy returns a legal cell", m >= 0 && m <= 8 && b[m] == 0);
        check("bestMove on full board is -1",
            TicTacToeAI.bestMove(new int[]{1,2,1,1,2,2,2,1,1}, 1, 2) == -1);

        // --- Medium: takes the win, blocks the loss ---
        // X X . / . . . / . . .  -> Medium as X must play 2 (win now)
        int[] winNow = {1,1,0, 0,0,0, 0,0,0};
        check("Medium takes the immediate win",
            TicTacToeAI.bestMove(winNow.clone(), 1, 1) == 2);
        // X X . / . O . / . . .  -> Medium as O must block at 2
        int[] block = {1,1,0, 0,2,0, 0,0,0};
        check("Medium blocks opponent's win",
            TicTacToeAI.bestMove(block.clone(), 2, 1) == 2);

        // --- Hard: perfect play ---
        // X X . / . . . / . . .  as X -> must win at 2
        check("Hard takes the immediate win",
            TicTacToeAI.bestMove(new int[]{1,1,0,0,0,0,0,0,0}, 1, 2) == 2);
        // O O . / . X . / . . .  as X -> must block at 2 (only non-losing move)
        check("Hard blocks the only saving move",
            TicTacToeAI.bestMove(new int[]{2,2,0,0,1,0,0,0,0}, 1, 2) == 2);
        // Fork defence: X . . / . O . / . . X, O to move must take a side
        // (an edge: 1,3,5,7) — playing a corner loses to a fork.
        int mv = TicTacToeAI.bestMove(new int[]{1,0,0, 0,2,0, 0,0,1}, 2, 2);
        check("Hard defends the fork with an edge (1/3/5/7)", mv == 1 || mv == 3 || mv == 5 || mv == 7);

        // --- Hard vs Hard from an empty board must draw (perfect play) ---
        int[] board = new int[9];
        int turn = 1, winner = 0;
        while (true) {
            int move = TicTacToeAI.bestMove(board, turn, 2);
            if (move < 0) break;
            board[move] = turn;
            winner = TicTacToeAI.winnerOf(board);
            if (winner != 0 || TicTacToeAI.isFull(board)) break;
            turn = 3 - turn;
        }
        check("Hard vs Hard draws with perfect play", winner == 0 && TicTacToeAI.isFull(board));

        // --- Hard never loses to random Easy across many games ---
        java.util.Random rng = new java.util.Random(42);
        int losses = 0;
        for (int g = 0; g < 200; g++) {
            int[] bb = new int[9];
            int humanFirst = (g % 2 == 0) ? 1 : 2;   // alternate who opens
            int t = 1, w = 0;
            while (true) {
                int move;
                if (t == humanFirst) {
                    java.util.List<Integer> e = new java.util.ArrayList<>();
                    for (int i = 0; i < 9; i++) if (bb[i] == 0) e.add(i);
                    if (e.isEmpty()) break;
                    move = e.get(rng.nextInt(e.size()));
                } else {
                    move = TicTacToeAI.bestMove(bb, t, 2);
                    if (move < 0) break;
                }
                bb[move] = t;
                w = TicTacToeAI.winnerOf(bb);
                if (w != 0 || TicTacToeAI.isFull(bb)) break;
                t = 3 - t;
            }
            int hardSide = humanFirst == 1 ? 2 : 1;
            if (w != 0 && w != hardSide) losses++;
        }
        check("Hard never loses to random play (200 games)", losses == 0);

        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
