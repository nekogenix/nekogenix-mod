package io.github.nekogenix.client;

import io.github.nekogenix.Nekogenix;
import io.github.nekogenix.gameplay.SalivaTongueMotion;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Nekogenix.ID)
@PrefixGameTestTemplate(false)
public final class SalivaAnimationTests {
    private static final int[][] TARGETS = {{62, 88}, {114, 88}, {72, 105}, {104, 105}};

    @GameTest(template = "empty")
    public static void tongueReachesEachTargetBetweenServerSamples(GameTestHelper helper) {
        var animation = new SalivaAnimation();
        for (int direction = 0; direction < TARGETS.length; direction++) {
            for (int first = 0; first <= 1; first++) {
                for (int i = first; i < 30; i++) {
                    if ((i & 1) == first) animation.update(1, .5F, .5F, 0);
                    animation.tick();
                }
                helper.assertTrue(animation.frame() == 158, "The warning draws the tongue back for the reach");
                for (int tick = first; tick < 32; tick++) {
                    if ((tick & 1) == first) {
                        float progress = Math.min(tick, 32 - tick) / 16F;
                        animation.update(2, TARGETS[direction][0] / 176F, TARGETS[direction][1] / 144F, progress);
                    }
                    animation.tick();
                    helper.assertTrue(animation.frame() == 32 * direction + tick,
                            "Both packet parities must play the outbound and return drawings in order");
                }
                animation.update(0, 0, 0, 0);
                helper.assertTrue(animation.frame() == 159, "The tip returns to the prepared pose after reaching");
                for (int i = 0; i < 16; i++) animation.tick();
                helper.assertTrue(animation.frame() == 128, "The tongue settles back into the idle loop");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void drawnSweepsFollowTheServerPath(GameTestHelper helper) throws IOException {
        try (var stream = Nekogenix.class.getResourceAsStream("/assets/nekogenix/textures/gui/saliva/tongue_96x112.png")) {
            BufferedImage sheet = ImageIO.read(stream);
            helper.assertTrue(sheet.getWidth() == SalivaAnimation.COLUMNS * SalivaAnimation.WIDTH
                    && sheet.getHeight() == SalivaAnimation.ROWS * SalivaAnimation.HEIGHT, "The sheet fits the GUI grid");
            for (int direction = 0; direction < TARGETS.length; direction++) {
                var target = TARGETS[direction];
                for (int tick = 0; tick < 32; tick++) {
                    int frame = direction * 32 + tick;
                    int left = frame % SalivaAnimation.COLUMNS * SalivaAnimation.WIDTH;
                    int top = frame / SalivaAnimation.COLUMNS * SalivaAnimation.HEIGHT;
                    float progress = Math.min(tick, 32 - tick) / 16F;
                    var pose = SalivaTongueMotion.sweep(target[0], target[1], progress);
                    for (int row = 24; row <= SalivaTongueMotion.TIP_ROW; row++) {
                        int x = Math.round(pose.centerX(row)) - SalivaTongueMotion.ROOT_X + SalivaAnimation.WIDTH / 2;
                        int y = Math.round(pose.y(row)) - SalivaTongueMotion.ROOT_Y;
                        helper.assertTrue((sheet.getRGB(left + x, top + y) >>> 24) == 255,
                                "The visible tongue follows the server's movement in frame " + frame);
                    }
                    for (int y = 0; y < SalivaAnimation.HEIGHT; y++) {
                        for (int x = 0; x < SalivaAnimation.WIDTH; x++) {
                            int boardX = SalivaTongueMotion.ROOT_X - SalivaAnimation.WIDTH / 2 + x;
                            int boardY = SalivaTongueMotion.ROOT_Y + y;
                            boolean visible = (sheet.getRGB(left + x, top + y) >>> 24) != 0;
                            boolean hit = SalivaTongueMotion.touches(boardX, boardY, target[0], target[1], progress);
                            if (visible != hit) helper.fail("Swab collision differs from frame " + frame
                                    + " at " + boardX + ", " + boardY);
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void effortPointerMatchesBothYellowBands(GameTestHelper helper) throws IOException {
        try (var stream = Nekogenix.class.getResourceAsStream("/assets/nekogenix/textures/gui/saliva/effort_scale_112x18.png")) {
            BufferedImage scale = ImageIO.read(stream);
            int red = scale.getRGB(10, 9);
            int yellow = scale.getRGB(30, 9);
            int green = scale.getRGB(55, 9);
            int previous = 0;
            for (int step = 0; step <= 1000; step++) {
                float effort = step / 1000F;
                int pointer = SalivaAnimation.effortSliderOffset(effort) + 4;
                int expected = step < 200 || step > 820 ? red : step >= 390 && step <= 620 ? green : yellow;
                helper.assertTrue(pointer >= previous && scale.getRGB(pointer, 9) == expected,
                        "The effort pointer must show the correct zone at " + effort);
                previous = pointer;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void biteOnlyClosesOnFailure(GameTestHelper helper) {
        var animation = new SalivaAnimation();
        animation.update(3, 0, 0, 0);
        for (int i = 0; i < 20; i++) animation.tick();
        helper.assertTrue(animation.frame() >= 176 && animation.frame() < 192 && animation.danger() == 0,
                "The tongue moves under tension without falsely advancing the bite");
        animation.update(3, 0, 0, 59 / 60F);
        for (int i = 0; i < 40; i++) animation.tick();
        helper.assertTrue(animation.danger() == 29, "A delayed packet must never cause a false bite");
        animation.update(3, 0, 0, .5F);
        helper.assertTrue(animation.danger() == 15, "Recovery must drain the indicator");
        animation.update(0, 0, 0, 0);
        helper.assertTrue(animation.frame() == 174 && animation.danger() == 0, "Recovery must not snap the tongue back");
        for (int i = 0; i < 16; i++) animation.tick();
        helper.assertTrue(animation.frame() == 128, "The tongue must return to rest");
        animation.update(3, 0, 0, 58 / 60F);
        animation.bite();
        helper.assertTrue(animation.danger() == 30 && animation.frame() == 175, "Only a confirmed bite closes the mouth");
        helper.succeed();
    }
}
