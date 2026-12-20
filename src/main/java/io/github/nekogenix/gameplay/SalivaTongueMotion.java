package io.github.nekogenix.gameplay;

import net.minecraft.util.Mth;

public final class SalivaTongueMotion {
    public static final int ROOT_X = 88;
    public static final int ROOT_Y = 16;
    public static final int TIP_ROW = 110;
    private static final int ROOT_ROWS = 24;
    private static final int READY_TIP_Y = 78;
    private static final int ROOT_TOP = 30;
    private static final int[] ROOT_HALF_WIDTH = {14, 18, 20, 22, 22};
    private static final int BASE_CENTER_Y = 46;
    private static final int BASE_RADIUS = 24;
    private static final int TIP_RADIUS = 13;
    private static final int CURVE_STEPS = 40;
    public static final Pose REST = new Pose(0, 72, 0);

    public record Pose(float bend, float bendRow, float retraction) {
        public float centerX(float row) {
            if (bendRow == TIP_ROW) {
                float t = Mth.clamp((row - ROOT_ROWS) / (TIP_ROW - ROOT_ROWS), 0, 1);
                return ROOT_X + bend * (float) reachCurve(t);
            }
            if (row <= bendRow) return ROOT_X + bend * ease((row - ROOT_ROWS) / (bendRow - ROOT_ROWS));
            return ROOT_X + bend * (1 - .55F * ease((row - bendRow) / (TIP_ROW - bendRow)));
        }

        public float y(float row) {
            return ROOT_Y + Math.min(row, ROOT_ROWS) + Math.max(0, row - ROOT_ROWS) * reach();
        }

        private float reach() {
            return 1 - retraction / (TIP_ROW - ROOT_ROWS);
        }
    }

    public static Pose sweep(float targetX, float targetY, float progress) {
        float amount = ease(progress);
        float tipY = Mth.lerp(amount, READY_TIP_Y, targetY);
        return new Pose((targetX - ROOT_X) * amount, TIP_ROW, ROOT_Y + TIP_ROW - tipY);
    }

    public static Pose jawClosing(float ticks, float danger) {
        float fadeIn = ease(ticks / 5);
        float curl = .5F - .5F * Mth.cos(ticks * .31F);
        return new Pose(7 * Mth.sin(ticks * .26F) * fadeIn, 77, (5 + 8 * curl + 6 * danger) * fadeIn);
    }

    public static boolean touches(float x, float y, float targetX, float targetY, float progress) {
        if (!(y >= ROOT_TOP && y < ROOT_Y + TIP_ROW && Math.abs(x - ROOT_X) <= 36)) return false;
        int px = pixelCenter(x) - ROOT_X;
        int py = pixelCenter(y);
        if (py < ROOT_Y + ROOT_ROWS) return Math.abs(px) <= ROOT_HALF_WIDTH[(py - ROOT_TOP) / 2];

        double amount = ease(progress);
        boolean lower = targetY > 96;
        double tipOffset = Math.copySign(lower ? 3.5 : 6, targetX - ROOT_X);
        double tipCenterX = (targetX - ROOT_X - tipOffset) * amount;
        double tipCenterY = Mth.lerp(amount, READY_TIP_Y - 6, targetY - (lower ? 8 : 6));
        if (py > tipCenterY + TIP_RADIUS + 1) return false;
        double curl = (1 - amount) * (1 - amount);
        for (int step = 0; step <= CURVE_STEPS; step++) {
            double t = (double) step / CURVE_STEPS;
            double dx = px - tipCenterX * reachCurve(t);
            double dy = py - Mth.lerp(t, BASE_CENTER_Y, tipCenterY);
            double radius = Mth.lerp(t * t, BASE_RADIUS, TIP_RADIUS) + .72 * curl * t;
            if (dx * dx + dy * dy < radius * radius) return true;
        }
        return false;
    }

    private static int pixelCenter(float coordinate) {
        return Mth.floor(coordinate / 2) * 2 + 1;
    }

    private static double reachCurve(double t) {
        return t * t * (1.38 - .38 * t);
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private SalivaTongueMotion() {}
}
