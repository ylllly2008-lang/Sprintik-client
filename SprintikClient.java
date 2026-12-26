package sprintik;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class SprintikClient implements ClientModInitializer {

    public static final String MOD_ID = "sprintik";

    public static KeyBinding menuKey;

    public static boolean killAura = true;
    public static float   kaRange = 3.6f, kaCps = 12f;
    public static boolean kaRotate = true;

    public static boolean elytraTarget = true;
    public static float   etRange = 120f;

    public static boolean targetESP = true;
    public static boolean autoTotem = true;
    public static boolean autoGapple = true;
    public static float   agMinHealth = 16f;

    public static boolean itemPhysics = true;
    public static float   ipFriction = 0.92f;

    public static boolean hatCape = true, hat = true, cape = true;

    public static boolean fog = true;
    public static float   fogDensity = 0.35f, fogStart = 8f, fogEnd = 48f;

    public static boolean snowflakes = true;
    public static int     snowCount = 400;
    public static float   snowSpeed = 0.6f;

    public static boolean targetAura = true;
    public static float   taRadius = 0.9f, taSpeed = 180f;

    private static long lastAttack = 0L;
    private static LivingEntity currentTarget = null;
    private static float auraAngle = 0f;
    private static long lastTick = System.currentTimeMillis();

    @Override
    public void onInitializeClient() {
        Native.load();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.sprintik.menu", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menuKey.wasPressed()) {
                if (mc.currentScreen == null) mc.setScreen(new ClickGUI());
            }
            tick(mc);
        });

        HudElementRegistry.attachElementBefore(
            VanillaHudElements.CHAT,
            Identifier.of(MOD_ID, "sprintik_hud"),
            (ctx, tickCounter) -> renderHud(ctx)
        );
    }

    private static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastTick) / 1000f);
        lastTick = now;

        if (killAura) {
            LivingEntity t = findTarget(mc, kaRange);
            currentTarget = t;
            if (t != null) {
                if (kaRotate) {
                    faceEntity(mc.player, t.getX(), t.getY() + t.getEyeHeight(t.getPose()), t.getZ());
                }
                long delay = Math.max(50L, (long) (1000f / Math.max(1f, kaCps)));
                if (now - lastAttack >= delay) {
                    mc.interactionManager.attackEntity(mc.player, t);
                    mc.player.swingHand(Hand.MAIN_HAND);
                    lastAttack = now;
                }
            }
        } else {
            currentTarget = null;
        }

        if (autoTotem && !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
                    int slot = i < 9 ? i + 36 : i;
                    mc.interactionManager.clickSlot(
                        mc.player.playerScreenHandler.syncId, slot, 40,
                        SlotActionType.SWAP, mc.player);
                    break;
                }
            }
        }

        if (autoGapple && mc.player.getHealth() <= agMinHealth) {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getStack(i).isOf(Items.GOLDEN_APPLE)) {
                    mc.player.getInventory().setSelectedSlot(i);
                    if (!mc.player.isUsingItem()) {
                        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    }
                    break;
                }
            }
        }

        if (elytraTarget && mc.player.isGliding()) {
            LivingEntity t = findTarget(mc, etRange);
            if (t != null) {
                faceEntity(mc.player, t.getX(), t.getY() + 1.0, t.getZ());
            }
        }

        auraAngle = (auraAngle + taSpeed * dt) % 360f;
        if (snowflakes) Native.updateSnowflakes(dt);
    }

    private static void faceEntity(PlayerEntity player, double tx, double ty, double tz) {
        double dx = tx - player.getX();
        double dy = ty - (player.getY() + player.getEyeHeight(player.getPose()));
        double dz = tz - player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        player.setYaw((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        player.setPitch((float) (-Math.toDegrees(Math.atan2(dy, dist))));
    }

    private static LivingEntity findTarget(MinecraftClient mc, float range) {
        if (mc.world == null || mc.player == null) return null;
        LivingEntity best = null;
        double bestD = range;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || le == mc.player) continue;
            if (le instanceof PlayerEntity pe && pe.isCreative()) continue;
            if (le.isDead() || le.getHealth() <= 0f) continue;
            double d = mc.player.distanceTo(le);
            if (d < bestD) {
                bestD = d;
                best = le;
            }
        }
        return best;
    }

    private static void renderHud(DrawContext ctx) {
        if (!targetESP && !targetAura) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (currentTarget == null || mc.player == null || mc.gameRenderer == null) return;

        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();

        float[] p = Native.project(
            currentTarget.getX(), currentTarget.getY() + currentTarget.getHeight() * 0.5,
            currentTarget.getZ(),
            camPos.x, camPos.y, camPos.z,
            mc.gameRenderer.getCamera().getYaw(),
            mc.gameRenderer.getCamera().getPitch(), w, h);

        if (p.length < 3 || p[2] <= 0f) return;

        if (targetESP) {
            int bw = 60, bh = 120;
            int x = (int) p[0] - bw / 2, y = (int) p[1] - bh / 2;
            ctx.fill(x, y, x + bw, y + 2, 0xFFFF4040);
            ctx.fill(x, y + bh - 2, x + bw, y + bh, 0xFFFF4040);
            ctx.fill(x, y, x + 2, y + bh, 0xFFFF4040);
            ctx.fill(x + bw - 2, y, x + bw, y + bh, 0xFFFF4040);
        }

        if (targetAura) {
            int r = (int) (taRadius * 40);
            int cx = (int) p[0], cy = (int) p[1];
            for (int a = 0; a < 360; a += 8) {
                double rad = Math.toRadians(a + auraAngle);
                int x = cx + (int) (Math.cos(rad) * r);
                int y = cy + (int) (Math.sin(rad) * r);
                ctx.fill(x, y, x + 2, y + 2, 0xFFFF3333);
            }
        }
    }

    public static class ClickGUI extends Screen {
        private int winX = 60, winY = 40, winW = 300, winH = 240;
        private int tab = 0;
        private boolean dragging = false;
        private int dragX, dragY;

        public ClickGUI() { super(Text.literal("Sprintik Client")); }

        @Override
        public void render(DrawContext ctx, int mx, int my, float delta) {
            ctx.fill(0, 0, width, height, 0x66000000);
            ctx.fill(winX, winY, winX + winW, winY + winH, 0xCC101018);
            drawRectBorder(ctx, winX, winY, winW, winH, 0xFFFF4080);
            ctx.drawText(textRenderer, "Sprintik Client", winX + 8, winY + 6, 0xFFFFFFFF, false);

            int tx = winX + 8;
            ctx.fill(tx, winY + 24, tx + 70, winY + 42, tab == 0 ? 0xFFFF4080 : 0xFF303040);
            ctx.drawText(textRenderer, "Attack", tx + 12, winY + 28, 0xFFFFFFFF, false);
            ctx.fill(tx + 78, winY + 24, tx + 148, winY + 42, tab == 1 ? 0xFFFF4080 : 0xFF303040);
            ctx.drawText(textRenderer, "Visuals", tx + 90, winY + 28, 0xFFFFFFFF, false);

            int y = winY + 52;
            if (tab == 0) {
                drawToggle(ctx, "KillAura", killAura, winX + 10, y); y += 18;
                drawToggle(ctx, "ElytraTarget", elytraTarget, winX + 10, y); y += 18;
                drawToggle(ctx, "TargetESP", targetESP, winX + 10, y); y += 18;
                drawToggle(ctx, "AutoTotem", autoTotem, winX + 10, y); y += 18;
                drawToggle(ctx, "AutoGapple", autoGapple, winX + 10, y);
            } else {
                drawToggle(ctx, "ItemPhysics", itemPhysics, winX + 10, y); y += 18;
                drawToggle(ctx, "HatCape", hatCape, winX + 10, y); y += 18;
                drawToggle(ctx, "Fog", fog, winX + 10, y); y += 18;
                drawToggle(ctx, "Snowflakes", snowflakes, winX + 10, y); y += 18;
                drawToggle(ctx, "TargetAura", targetAura, winX + 10, y);
            }
        }

        private void drawRectBorder(DrawContext ctx, int x, int y, int w, int h, int color) {
            ctx.fill(x, y, x + w, y + 1, color);
            ctx.fill(x, y + h - 1, x + w, y + h, color);
            ctx.fill(x, y, x + 1, y + h, color);
            ctx.fill(x + w - 1, y, x + w, y + h, color);
        }

        private void drawToggle(DrawContext ctx, String name, boolean on, int x, int y) {
            ctx.fill(x, y, x + 14, y + 14, on ? 0xFF40FF40 : 0xFF404040);
            ctx.drawText(textRenderer, name, x + 20, y + 2, 0xFFFFFFFF, false);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (my >= winY && my <= winY + 24 && mx >= winX && mx <= winX + winW) {
                dragging = true; dragX = (int) mx - winX; dragY = (int) my - winY; return true;
            }
            int tx = winX + 8;
            if (my >= winY + 24 && my <= winY + 42) {
                if (mx >= tx && mx <= tx + 70) { tab = 0; return true; }
                if (mx >= tx + 78 && mx <= tx + 148) { tab = 1; return true; }
            }
            int y = winY + 52;
            if (tab == 0) {
                if (hit(mx, my, winX + 10, y)) { killAura = !killAura; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { elytraTarget = !elytraTarget; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { targetESP = !targetESP; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { autoTotem = !autoTotem; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { autoGapple = !autoGapple; return true; }
            } else {
                if (hit(mx, my, winX + 10, y)) { itemPhysics = !itemPhysics; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { hatCape = !hatCape; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { fog = !fog; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { snowflakes = !snowflakes; return true; } y += 18;
                if (hit(mx, my, winX + 10, y)) { targetAura = !targetAura; return true; }
            }
            return super.mouseClicked(mx, my, button);
        }

        private boolean hit(double mx, double my, int x, int y) {
            return mx >= x && mx <= x + 100 && my >= y && my <= y + 14;
        }

        @Override
        public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
            if (dragging) { winX = (int) mx - dragX; winY = (int) my - dragY; return true; }
            return super.mouseDragged(mx, my, button, dx, dy);
        }

        @Override
        public boolean mouseReleased(double mx, double my, int button) {
            dragging = false;
            return super.mouseReleased(mx, my, button);
        }

        @Override public boolean shouldPause() { return false; }
    }

    public static class Native {
        private static boolean loaded = false;
        private static final List<float[]> fallbackSnow = new ArrayList<>();

        public static void load() {
            try {
                System.loadLibrary("sprintik_native");
                loaded = true;
            } catch (Throwable ignored) {
                try {
                    Path dir = Files.createTempDirectory("sprintik_native");
                    Path cpp = dir.resolve("sprintik_native.cpp");
                    Files.writeString(cpp, CPP_SOURCE);
                } catch (IOException ignoredIo) {}
            }
        }

        public static void updateSnowflakes(float dt) {
            if (loaded) {
                nativeUpdateSnow(dt);
                return;
            }
            if (fallbackSnow.isEmpty()) {
                for (int i = 0; i < snowCount; i++) {
                    fallbackSnow.add(new float[]{
                        (float) (Math.random() * 100 - 50),
                        (float) (Math.random() * 60),
                        (float) (Math.random() * 100 - 50),
                        0.5f + (float) Math.random() * 0.5f
                    });
                }
            }
            for (float[] s : fallbackSnow) {
                s[1] -= s[3] * dt * 4.0f * snowSpeed;
                s[0] += (float) Math.sin(Math.random() * Math.PI * 2.0) * dt;
                if (s[1] < -10f) s[1] = 60f;
            }
        }

        public static float[] project(double px, double py, double pz,
                                      double cx, double cy, double cz,
                                      float yaw, float pitch, int w, int h) {
            if (loaded) return nativeProject(px, py, pz, cx, cy, cz, yaw, pitch, w, h);
            double dx = px - cx, dy = py - cy, dz = pz - cz;
            double yawR = Math.toRadians(yaw);
            double pitchR = Math.toRadians(pitch);
            double x1 = dx * Math.cos(yawR) - dz * Math.sin(yawR);
            double z1 = dx * Math.sin(yawR) + dz * Math.cos(yawR);
            double y2 = dy * Math.cos(pitchR) - z1 * Math.sin(pitchR);
            double z2 = dy * Math.sin(pitchR) + z1 * Math.cos(pitchR);
            if (z2 <= 0.01) return new float[]{-1f, -1f, -1f};
            float fov = 70.0f;
            float scale = (h / 2.0f) / (float) Math.tan(Math.toRadians(fov / 2.0));
            return new float[]{
                w / 2.0f + (float) (x1 / z2) * scale,
                h / 2.0f - (float) (y2 / z2) * scale,
                (float) z2
            };
        }

        private static native void nativeUpdateSnow(float dt);
        private static native float[] nativeProject(double px, double py, double pz,
                                                    double cx, double cy, double cz,
                                                    float yaw, float pitch, int w, int h);
    }

    private static final String CPP_SOURCE = "/* native source */";
}
