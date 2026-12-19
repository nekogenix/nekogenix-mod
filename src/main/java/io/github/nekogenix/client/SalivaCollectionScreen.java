package io.github.nekogenix.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.github.nekogenix.Content;
import io.github.nekogenix.gameplay.SalivaTongueMotion;
import io.github.nekogenix.network.SalivaPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class SalivaCollectionScreen extends Screen {
    private static final ResourceLocation JAW = texture("lower_jaw_cavity_topdown_176x144.png");
    private static final ResourceLocation TONGUE = texture("tongue_topdown_resting_72x112.png");
    private static final ResourceLocation ROUTE = texture("saliva_targets_route_176x144.png");
    private static final ResourceLocation SWAB = texture("cotton_swab_cursor_64x64.png");
    private static final ResourceLocation WARNING = texture("tongue_movement_warning_88x44.png");
    private static final ResourceLocation EFFORT_SCALE = texture("effort_scale_112x18.png");
    private static final ResourceLocation EFFORT_SLIDER = texture("effort_slider_9x13.png");
    private static final ResourceLocation SPACE_KEY = texture("space_key_56x20.png");
    private static final int SWAB_TIP_X = 54;
    private static final int SWAB_TIP_Y = 32;
    private final int catId;
    private float saliva, irritation, effort, tongueX = .5F, tongueY = .5F, eventProgress;
    private int event, clientTicks, jawStartedAt;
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
        if (Minecraft.getInstance().screen instanceof SalivaCollectionScreen screen) {
            screen.saliva = state.saliva();
            screen.irritation = state.irritation();
            screen.effort = state.effort();
            if (state.event() == 3 && screen.event != 3) screen.jawStartedAt = screen.clientTicks;
            screen.event = state.event();
            screen.tongueX = state.tongueX();
            screen.tongueY = state.tongueY();
            screen.eventProgress = state.eventProgress();
        }
    }

    public static void finish(int result) {
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof SalivaCollectionScreen screen) {
            screen.ending = true;
            mc.setScreen(null);
        }
        if (mc.player != null && result != 0) mc.player.displayClientMessage(Component.translatable(
                result == 1 ? "minigame.nekogenix.saliva.success" : "minigame.nekogenix.saliva.failed"), true);
    }

    @Override
    public void tick() {
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || minecraft.level.getEntity(catId) == null) {
            cancel();
            return;
        }
        clientTicks++;
        int scale = scale();
        int left = (width - 176 * scale) / 2;
        int top = (height - 144 * scale) / 2 - 8;
        double guiX = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
        double guiY = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
        cursorX = Mth.clamp((guiX - left) / scale, 0, 176);
        cursorY = Mth.clamp((guiY - top) / scale, 0, 144);
        PacketDistributor.sendToServer(new SalivaPackets.Input((int)(cursorX * 1000 / 176),
                (int)(cursorY * 1000 / 144), effortHeld));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        graphics.fill(0, 0, width, height, 0xe8000000);
        int scale = scale();
        int left = (width - 176 * scale) / 2;
        int top = (height - 144 * scale) / 2 - 8;
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 0);
        graphics.pose().scale(scale, scale, 1);
        int jawY = event == 3 ? Math.round(Mth.sin((clientTicks + partial) * .45F) * 2F - eventProgress * 4F) : 0;
        graphics.blit(JAW, 0, jawY, 0, 0, 176, 144, 176, 144);
        if (event != 3) graphics.blit(ROUTE, 0, 0, 0, 0, 176, 144, 176, 144);
        drawTongue(graphics, partial);
        if (event == 1) graphics.blit(WARNING, (int)(tongueX * 176) - 44, (int)(tongueY * 144) - 22,
                0, 0, 88, 44, 88, 44);
        float swabAngle = (float)Math.toDegrees(Math.atan2(72 - cursorY, 88 - cursorX));
        graphics.pose().pushPose();
        graphics.pose().translate(cursorX, cursorY, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(swabAngle));
        graphics.blit(SWAB, -SWAB_TIP_X, -SWAB_TIP_Y, 0, 0, 64, 64, 64, 64);
        graphics.pose().popPose();
        if (event == 3) graphics.blit(SPACE_KEY, 60, 7 + (effortHeld ? 1 : 0), 0, 0, 56, 20, 56, 20);
        graphics.pose().popPose();

        int barsX = Math.min(width - 126, left + 176 * scale + 12);
        if (barsX < 6) barsX = 6;
        int barsY = Math.max(8, top + 8);
        bar(graphics, barsX, barsY, saliva, 0xff5bbfc5, "minigame.nekogenix.saliva.amount");
        bar(graphics, barsX, barsY + 30, irritation, 0xffd85a54, "minigame.nekogenix.saliva.irritation");
        effortBar(graphics, barsX, barsY + 60);
        if (event != 3) graphics.drawCenteredString(font, Component.translatable("minigame.nekogenix.saliva.guide"),
                width / 2, Math.min(height - 14, top + 144 * scale + 5), 0xfff1e8dc);
    }

    private void drawTongue(GuiGraphics graphics, float partial) {
        var tongue = switch (event) {
            case 2 -> SalivaTongueMotion.sweep(tongueX * 176, tongueY * 144, eventProgress);
            case 3 -> SalivaTongueMotion.jawClosing(clientTicks - jawStartedAt + partial, eventProgress);
            default -> SalivaTongueMotion.REST;
        };
        if (tongue == SalivaTongueMotion.REST) {
            graphics.blit(TONGUE, SalivaTongueMotion.ROOT_X - 36, SalivaTongueMotion.ROOT_Y, 0, 0, 72, 112, 72, 112);
            return;
        }

        RenderSystem.setShaderTexture(0, TONGUE);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        var matrix = graphics.pose().last().pose();
        var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int row = 0; row < 112; row += 2) {
            int next = row + 2;
            float x = tongue.centerX(row);
            float y = tongue.y(row);
            float nextX = tongue.centerX(next);
            float nextY = tongue.y(next);
            float v = row / 112F;
            float nextV = next / 112F;
            vertices.addVertex(matrix, x - 36, y, 0).setUv(0, v);
            vertices.addVertex(matrix, nextX - 36, nextY, 0).setUv(0, nextV);
            vertices.addVertex(matrix, nextX + 36, nextY, 0).setUv(1, nextV);
            vertices.addVertex(matrix, x + 36, y, 0).setUv(1, v);
        }
        BufferUploader.drawWithShader(vertices.buildOrThrow());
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
        int sliderX = x + 1 + Math.round(Mth.clamp(effort, 0, 1) * 102);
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
        if (ending) return;
        ending = true;
        PacketDistributor.sendToServer(new SalivaPackets.Abort());
        if (minecraft != null) minecraft.setScreen(null);
    }

    private int scale() { return Math.max(1, Math.min(3, Math.min((width - 150) / 176, (height - 42) / 144))); }
    private static ResourceLocation texture(String name) { return Content.id("textures/gui/saliva/" + name); }
}
