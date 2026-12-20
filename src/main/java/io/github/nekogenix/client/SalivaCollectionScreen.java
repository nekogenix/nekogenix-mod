package io.github.nekogenix.client;

import com.mojang.math.Axis;
import io.github.nekogenix.Content;
import io.github.nekogenix.gameplay.SalivaTongueMotion;
import io.github.nekogenix.network.SalivaPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class SalivaCollectionScreen extends Screen {
    private static final ResourceLocation JAW = texture("lower_jaw_cavity_topdown_176x144.png");
    private static final ResourceLocation TONGUE = texture("tongue_96x112.png");
    private static final ResourceLocation BITE = texture("bite_48x40.png");
    private static final ResourceLocation ROUTE = texture("saliva_targets_route_176x144.png");
    private static final ResourceLocation SWAB = texture("cotton_swab_cursor_64x64.png");
    private static final ResourceLocation WARNING = texture("tongue_movement_warning_88x44.png");
    private static final ResourceLocation EFFORT_SCALE = texture("effort_scale_112x18.png");
    private static final ResourceLocation EFFORT_SLIDER = texture("effort_slider_9x13.png");
    private static final ResourceLocation SPACE_KEY = texture("space_key_56x20.png");
    private static final int SWAB_TIP_X = 54;
    private static final int SWAB_TIP_Y = 32;
    private final int catId;
    private final SalivaAnimation animation = new SalivaAnimation();
    private float saliva, irritation, effort, tongueX = .5F, tongueY = .5F;
    private int event, biteTicks;
    private double cursorX = 34, cursorY = 48;
    private boolean effortHeld, ending;

    private SalivaCollectionScreen(int catId) {
        super(Component.translatable("minigame.nekogenix.saliva.title"));
        this.catId = catId;
    }

    public static void start(int catId) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new SalivaCollectionScreen(catId));
    }

    public static void update(SalivaPackets.State state) {
        if (Minecraft.getInstance().screen instanceof SalivaCollectionScreen screen && !screen.ending) {
            screen.saliva = state.saliva();
            screen.irritation = state.irritation();
            screen.effort = state.effort();
            screen.event = state.event();
            screen.tongueX = state.tongueX();
            screen.tongueY = state.tongueY();
            screen.animation.update(screen.event, screen.tongueX, screen.tongueY, state.eventProgress());
        }
    }

    public static void finish(int result) {
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof SalivaCollectionScreen screen) {
            if (!screen.ending && result == 2 && screen.event == SalivaAnimation.JAW) {
                screen.animation.bite();
                screen.biteTicks = 5;
            } else {
                mc.setScreen(null);
            }
            screen.ending = true;
        }
        if (mc.player != null && result != 0) mc.player.displayClientMessage(Component.translatable(
                result == 1 ? "minigame.nekogenix.saliva.success" : "minigame.nekogenix.saliva.failed"), true);
    }

    @Override
    public void tick() {
        if (ending) {
            if (--biteTicks <= 0 && minecraft != null && minecraft.screen == this) minecraft.setScreen(null);
            return;
        }
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || minecraft.level.getEntity(catId) == null) {
            cancel();
            return;
        }
        animation.tick();
        updateCursor(scale());
        PacketDistributor.sendToServer(new SalivaPackets.Input((int)(cursorX * 1000 / 176),
                (int)(cursorY * 1000 / 144), effortHeld));
    }

    private void updateCursor(int scale) {
        double guiX = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
        double guiY = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
        cursorX = Mth.clamp((guiX - boardLeft(scale)) / scale, 0, 176);
        cursorY = Mth.clamp((guiY - boardTop(scale)) / scale, 0, 144);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        graphics.fill(0, 0, width, height, 0xe8000000);
        int scale = scale();
        int left = boardLeft(scale);
        int top = boardTop(scale);
        boolean closing = event == SalivaAnimation.JAW;
        updateCursor(scale);
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.blit(JAW, 0, 0, 0, 0, 176, 144, 176, 144);
        if (!closing) graphics.blit(ROUTE, 0, 0, 0, 0, 176, 144, 176, 144);
        int frame = animation.frame();
        int w = SalivaAnimation.WIDTH, h = SalivaAnimation.HEIGHT;
        graphics.blit(TONGUE, SalivaTongueMotion.ROOT_X - w / 2, SalivaTongueMotion.ROOT_Y,
                frame % SalivaAnimation.COLUMNS * w, frame / SalivaAnimation.COLUMNS * h, w, h,
                SalivaAnimation.COLUMNS * w, SalivaAnimation.ROWS * h);
        if (event == SalivaAnimation.WARNING) graphics.blit(WARNING, Math.round(tongueX * 176) - 44, Math.round(tongueY * 144) - 22,
                0, 0, 88, 44, 88, 44);
        float swabAngle = (float)Math.toDegrees(Math.atan2(72 - cursorY, 88 - cursorX));
        graphics.pose().pushPose();
        graphics.pose().translate(cursorX, cursorY, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(swabAngle));
        graphics.blit(SWAB, -SWAB_TIP_X, -SWAB_TIP_Y, 0, 0, 64, 64, 64, 64);
        graphics.pose().popPose();
        graphics.pose().popPose();

        int barsX = left + 176 * scale + 12;
        int barsY = top + (144 * scale - 134) / 2;
        bar(graphics, barsX, barsY, saliva, 0xff5bbfc5, "minigame.nekogenix.saliva.amount");
        bar(graphics, barsX, barsY + 30, irritation, 0xffd85a54, "minigame.nekogenix.saliva.irritation");
        effortBar(graphics, barsX, barsY + 60);
        int hintY = Math.min(height - 14, top + 144 * scale + 5);
        if (closing) {
            graphics.blit(BITE, barsX + 1, barsY + 94, animation.danger() * 48, 0,
                    48, 40, (SalivaAnimation.CLOSED + 1) * 48, 40);
            if (ending) return;
            graphics.blit(SPACE_KEY, barsX + 57, barsY + 103 + (effortHeld ? 2 : 0), 0, 0, 56, 20, 56, 20);
            boolean low = effort < .39F;
            boolean high = effort > .62F;
            String hint = low ? "minigame.nekogenix.saliva.hold_effort" : high
                    ? "minigame.nekogenix.saliva.release_effort" : "minigame.nekogenix.saliva.balance_effort";
            graphics.drawCenteredString(font, Component.translatable(hint), width / 2, hintY,
                    low ? 0xffffdd7e : high ? 0xffff8678 : 0xff97dc8a);
        } else {
            graphics.drawCenteredString(font, Component.translatable("minigame.nekogenix.saliva.guide"),
                    width / 2, hintY, 0xfff1e8dc);
        }
    }

    private void bar(GuiGraphics graphics, int x, int y, float value, int color, String label) {
        graphics.drawString(font, Component.translatable(label), x, y, 0xfff1e8dc, false);
        graphics.fill(x, y + 11, x + 114, y + 23, 0xff26191c);
        graphics.fill(x + 2, y + 13, x + 2 + Math.round(110 * Mth.clamp(value, 0, 1)), y + 21, color);
        graphics.renderOutline(x, y + 11, 114, 12, 0xffdbcfc2);
    }

    private void effortBar(GuiGraphics graphics, int x, int y) {
        graphics.drawString(font, Component.translatable("minigame.nekogenix.saliva.effort"), x, y, 0xfff1e8dc, false);
        graphics.blit(EFFORT_SCALE, x, y + 10, 0, 0, 112, 18, 112, 18);
        int sliderX = x + SalivaAnimation.effortSliderOffset(effort);
        graphics.blit(EFFORT_SLIDER, sliderX, y + 7, 0, 0, 9, 13, 9, 13);
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) { effortHeld = true; return true; }
        if (key == GLFW.GLFW_KEY_ESCAPE) { cancel(); return true; }
        return super.keyPressed(key, scanCode, modifiers);
    }
    @Override public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) { effortHeld = false; return true; }
        return super.keyReleased(key, scanCode, modifiers);
    }
    @Override public void onClose() { cancel(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }

    private void cancel() {
        if (ending) {
            if (minecraft != null && minecraft.screen == this) minecraft.setScreen(null);
            return;
        }
        ending = true;
        PacketDistributor.sendToServer(new SalivaPackets.Abort());
        if (minecraft != null) minecraft.setScreen(null);
    }

    private int boardLeft(int scale) { return (width - 176 * scale - 126) / 2; }
    private int boardTop(int scale) { return (height - 144 * scale) / 2 - 8; }
    private int scale() { return Math.max(1, Math.min(3, Math.min((width - 150) / 176, (height - 42) / 144))); }
    private static ResourceLocation texture(String name) { return Content.id("textures/gui/saliva/" + name); }
}
