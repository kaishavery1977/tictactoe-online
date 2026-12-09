package com.neonfuture.tictactoe3d;

/**
 * Dependency-free tests for the extracted pure helpers in GameText and for
 * TicTacToeRules. Run with:
 *   javac -d .build/test-classes src/com/neonfuture/tictactoe3d/GameText.java \
 *         src/com/neonfuture/tictactoe3d/TicTacToeRules.java tests/GameTextTest.java
 *   java  -cp .build/test-classes com.neonfuture.tictactoe3d.GameTextTest
 */
public final class GameTextTest {

    private static int passed = 0, failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("  PASS  " + name); }
        else    { failed++; System.out.println("  FAIL  " + name); }
    }

    public static void main(String[] args) {
        System.out.println("GameText / TicTacToeRules tests");

        check("clamp01 below range", GameText.clamp01(-0.5f) == 0f);
        check("clamp01 above range", GameText.clamp01(1.5f) == 1f);
        check("clamp01 inside range", GameText.clamp01(0.25f) == 0.25f);
        check("clamp01 NaN treated safely", GameText.clamp01(Float.NaN) == 0f);
        check("clamp int bounds", GameText.clamp(99, 0, 5) == 5 && GameText.clamp(-3, 0, 5) == 0);

        check("sanitize trims and upper-cases",
            "KAIS".equals(GameText.sanitizeName("  kais ", "PLAYER 1")));
        check("sanitize falls back on blank",
            "PLAYER 1".equals(GameText.sanitizeName("   ", "PLAYER 1")));
        check("sanitize falls back on null",
            "PLAYER 2".equals(GameText.sanitizeName(null, "PLAYER 2")));
        check("sanitize truncates to 12 chars",
            GameText.sanitizeName("abcdefghijklmnopqrstuvwxyz", "PLAYER 1").length() == 12);

        check("formatTime zero", "00:00".equals(GameText.formatTime(0)));
        check("formatTime 65 seconds", "01:05".equals(GameText.formatTime(65_000)));
        check("formatTime 600 seconds", "10:00".equals(GameText.formatTime(600_000)));
        check("formatTime negatives clamp to zero", "00:00".equals(GameText.formatTime(-5000)));

        check("rules detect row winner",
            TicTacToeRules.winnerOf(new int[]{2,2,2, 0,1,0, 0,0,1}) == 2);
        check("rules return winning line copy",
            java.util.Arrays.equals(
                TicTacToeRules.winningLine(new int[]{1,0,0, 0,1,0, 0,0,1}),
                new int[]{0,4,8}));
        check("rules full-board detection",
            TicTacToeRules.isFull(new int[]{1,2,1, 1,2,2, 2,1,1})
                && !TicTacToeRules.isFull(new int[]{1,2,1, 1,0,2, 2,1,1}));

        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
