package io.github.nekogenix.client;

import net.minecraft.util.Mth;

final class SalivaAnimation {
    static final int WARNING = 1;
    static final int SWEEP = 2;
    static final int JAW = 3;
    static final int CLOSED = 30;
    static final int WIDTH = 96, HEIGHT = 112;
    static final int COLUMNS = 16, ROWS = 12;
    private static final int REACH = 16;
    private static final int SWEEP_TICKS = REACH * 2;
    private static final int REST = 4 * SWEEP_TICKS;
    private static final int PREPARE = REST + COLUMNS;
    private static final int CURL = PREPARE + COLUMNS;
    private static final int TENSION = CURL + COLUMNS;
    private static final int JAW_REST = -6;
    private int sweepPhase = -1;
    private int ticksSinceUpdate;
    private int sweepStart;
    private int extension;
    private int target;
    private int poseTicks;
    private int danger;

    static int effortSliderOffset(float effort) {
        if (effort < .20F) return Math.round(Mth.clampedMap(effort, 0, .20F, 0, 19));
        if (effort < .39F) return Math.round(Mth.clampedMap(effort, .20F, .39F, 20, 39));
        if (effort <= .62F) return Math.round(Mth.clampedMap(effort, .39F, .62F, 40, 63));
        if (effort <= .82F) return Math.round(Mth.clampedMap(effort, .62F, .82F, 64, 83));
        return Math.round(Mth.clampedMap(effort, .82F, 1, 84, 103));
    }

    void update(int event, float targetX, float targetY, float progress) {
        float amount = Math.clamp(progress, 0F, 1F);
        ticksSinceUpdate = 0;
        if (event == SWEEP) {
            int direction = (targetY > .67F ? 2 : 0) + (targetX > .5F ? 1 : 0);
            sweepStart = direction * SWEEP_TICKS;
            int reach = Math.round(amount * REACH);
            boolean returning = sweepPhase >= REACH || reach < sweepPhase
                    || reach == REACH - 1 && sweepPhase == reach;
            sweepPhase = returning ? SWEEP_TICKS - reach : reach;
            extension = REACH;
        } else {
            sweepPhase = -1;
        }
        danger = event == JAW ? Math.min(CLOSED - 1, (int) (amount * CLOSED)) : 0;
        int next = switch (event) {
            case WARNING, SWEEP -> REACH;
            case JAW -> JAW_REST - Math.round(9 * amount);
            default -> 0;
        };
        if (target != next) poseTicks = 0;
        target = next;
    }

    void tick() {
        if (sweepPhase >= 0) {
            ticksSinceUpdate = Math.min(2, ticksSinceUpdate + 1);
            return;
        }
        poseTicks++;
        if (extension == target || target == REACH && poseTicks % 2 == 0) return;
        extension += Integer.compare(target, extension);
        if (extension == target) poseTicks = 0;
    }

    int frame() {
        if (sweepPhase >= 0) {
            int phase = sweepPhase + (ticksSinceUpdate == 2 ? 1 : 0);
            return sweepStart + Math.min(SWEEP_TICKS - 1, phase);
        }
        if (extension > 0) return PREPARE + extension - 1;
        if (extension == JAW_REST && target == JAW_REST) return TENSION + poseTicks / 2 % COLUMNS;
        if (extension < 0) return CURL - extension - 1;
        return REST + (target == 0 ? poseTicks / 3 % COLUMNS : 0);
    }

    int danger() {
        return danger;
    }

    void bite() {
        danger = CLOSED;
        sweepPhase = -1;
        extension = target = -REACH;
    }
}
