package io.github.nekogenix.gameplay;

import net.minecraft.util.Mth;

public final class SalivaTongueMotion {
    public static final int ROOT_X = 88;
    public static final int ROOT_Y = 16;
    public static final int TIP_ROW = 110;
    private static final int ROOT_ROWS = 24;
    public static final Pose REST = new Pose(0, 72, 0);

    public record Pose(float bend, float bendRow, float retraction) {
        public float centerX(float row) {
            if (row <= bendRow) return ROOT_X + bend * ease((row - ROOT_ROWS) / (bendRow - ROOT_ROWS));
            return ROOT_X + bend * (1 - .55F * ease((row - bendRow) / (TIP_ROW - bendRow)));
        }

        public float y(float row) {
            return ROOT_Y + Math.min(row, ROOT_ROWS) + Math.max(0, row - ROOT_ROWS) * reach();
        }

        private float reach() {
            return 1 - retraction / (TIP_ROW - ROOT_ROWS);
        }

        private float rowAt(float y) {
            float row = y - ROOT_Y;
            return row <= ROOT_ROWS ? row : ROOT_ROWS + (row - ROOT_ROWS) / reach();
        }
    }

    public static Pose sweep(float targetX, float targetY, float progress) {
        float amount = ease(progress);
        float retraction = 6 * amount;
        float bendRow = ROOT_ROWS + (targetY - ROOT_Y - ROOT_ROWS) / (1 - retraction / (TIP_ROW - ROOT_ROWS));
        return new Pose((targetX - ROOT_X) * amount, bendRow, retraction);
    }

    public static Pose jawClosing(float ticks, float danger) {
        float fadeIn = ease(ticks / 5);
        float curl = .5F - .5F * Mth.cos(ticks * .31F);
        return new Pose(7 * Mth.sin(ticks * .26F) * fadeIn, 77, (5 + 8 * curl + 6 * danger) * fadeIn);
    }

    public static boolean touches(float x, float y, float targetX, float targetY, float progress) {
        Pose pose = sweep(targetX, targetY, progress);
        float row = pose.rowAt(y);
        if (row < 0 || row >= TIP_ROW) return false;

        float halfWidth;
        if (row < 8) halfWidth = Mth.lerp(row / 8, 18, 25);
        else if (row < 32) halfWidth = Mth.lerp((row - 8) / 24, 25, 22);
        else if (row < 72) halfWidth = Mth.lerp((row - 32) / 40, 22, 14);
        else if (row < 96) halfWidth = Mth.lerp((row - 72) / 24, 14, 7);
        else if (row < 104) halfWidth = 7;
        else halfWidth = Mth.lerp((row - 104) / 6, 6, 3);
        return Math.abs(x - pose.centerX(row)) <= halfWidth;
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private SalivaTongueMotion() {}
}
