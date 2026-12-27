package friendfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.*;

final class Fx {
    enum Type { ARRIVE, LEAVE, JACKPOT, GALAXY, PAY }

    record Friend(String name, PlayerInfo info) {}

    private static final class Effect {
        final Type type;
        List<Friend> friends;
        long start = -1, end;
        int cues, combo = 1;
        double amount;

        Effect(Type type, List<Friend> friends) {
            this.type = type;
            this.friends = friends;
        }
    }

    private static final Deque<Effect> queue = new ArrayDeque<>();

    static void add(Type type, List<Friend> friends) {
        if (queue.size() < 6) queue.add(new Effect(type, friends));
    }

    static void clear() {
        queue.clear();
    }

    static boolean playing(Type type) {
        return !queue.isEmpty() && queue.peek().type == type;
    }

    static void render(GuiGraphics g) {
        Effect e = queue.peek();
        if (e == null) return;
        long now = System.currentTimeMillis();
        if (e.start < 0) {
            e.start = now;
            e.end = switch (e.type) {
                case ARRIVE -> 5200;
                case LEAVE -> 2600;
                case JACKPOT -> 7000;
                case GALAXY -> 6300;
                case PAY -> 1500 + tier(e.amount) * 1600;
            };
        }
        long t = now - e.start;
        if (t > e.end) {
            queue.poll();
            return;
        }
        switch (e.type) {
            case ARRIVE -> arrive(g, e, t);
            case LEAVE -> leave(g, e, t);
            case JACKPOT -> jackpot(g, e, t);
            case GALAXY -> galaxy(g, e, t);
            case PAY -> payment(g, e, t);
        }
    }

    // ---- friend joins: black hole charges, implodes, goes supernova ----
    private static void arrive(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.38f;
        cue(e, 0, true, "charge");
        cue(e, 1, t >= 2100, "boom");
        if (t < 2100) {
            float grow = clamp(t / 900f), collapse = clamp((t - 1750) / 350f);
            float shake = t * t / 700000f;
            float sx = x + sin(t / 17.0) * shake, sy = y + cos(t / 13.0) * shake;
            float r = h * 0.12f * grow * (1 - collapse * 0.93f);
            g.fill(0, 0, w, h, argb(0.5f * grow, 0x12041F));
            inflow(g, sx, sy, r, t);
            blackHole(g, sx, sy, r, t * (float) t / 900000f);
            return;
        }
        long after = t - 2100;
        float fade = clamp((5200 - t) / 500f), pop = back(after / 500f);
        image(g, "rays", 256, x, y, w * 1.2f, w * 1.2f, after / 2500f, argb(fade * 0.6f, 0xFFC870));
        glow(g, x, y, h * 0.8f, argb(fade * 0.7f, 0x9050FF));
        head(g, f, x, y, h * 0.2f * pop * fade, (1 - clamp(after / 500f)) * 6.283f);
        explosion(g, x, y, after, true);
        float split = 6 * clamp(1 - after / 700f), ny = y + h * 0.15f;
        text(g, f.name(), x - split, ny, 3 * pop, argb(fade * 0.8f, 0xFF3070));
        text(g, f.name(), x + split, ny, 3 * pop, argb(fade * 0.8f, 0x30E0FF));
        text(g, f.name(), x, ny, 3 * pop, argb(fade, 0xFFFFFF));
        text(g, "HAS ARRIVED", x, ny + 32, 1.5f * pop, argb(fade, 0xFFD040));
    }

    // ---- friend leaves: their head gets swallowed ----
    private static void leave(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.25f;
        cue(e, 0, true, "leave");
        if (t < 1900) {
            float r = h * 0.06f * clamp(t / 300f) * clamp((1900 - t) / 300f);
            inflow(g, x, y, r, t);
            blackHole(g, x, y, r, t / 150f);
            float p = clamp(t / 1600f);
            double a = p * p * 14;
            float d = (1 - p) * h * 0.2f;
            head(g, f, x + cos(a) * d, y + sin(a) * d * 0.6f, 32 * (1 - p), (float) a);
        } else {
            float q = clamp((t - 1900) / 600f);
            image(g, "ring", 256, x, y, q * h * 0.6f, q * h * 0.6f, 0, argb(1 - q, 0xB070FF));
            glow(g, x, y, (1 - q) * h * 0.25f, argb(1 - q, 0xFFFFFF));
        }
        text(g, f.name() + " left", x, y + h * 0.14f, 1.5f, argb(clamp((2600 - t) / 400f), 0xC8A8FF));
    }

    // ---- press B: friends orbit a black hole, which then blows them away ----
    private static void galaxy(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), n = e.friends.size();
        float x = w / 2f, y = h * 0.45f;
        cue(e, 0, true, "blackhole");
        cue(e, 1, t >= 4500, "boom");
        if (t >= 4500) {
            float p = (t - 4500) / 1800f;
            explosion(g, x, y, t - 4500, true);
            for (int i = 0; i < n; i++) {
                double a = 4.5 + i * Math.PI * 2 / n;
                head(g, e.friends.get(i), x + cos(a) * w * (0.28f + p * 0.5f), y + sin(a) * h * 0.2f + p * p * h * 0.6f,
                        28 * clamp(1 - p), p * 12);
            }
            return;
        }
        float grow = clamp(t / 800f);
        g.fill(0, 0, w, h, argb(0.6f * grow, 0x0A0218));
        for (int pass = 0; pass < 2; pass++) { // far side, then the hole, then near side
            for (int i = 0; i < n; i++) {
                double a = t / 1000.0 + i * Math.PI * 2 / n;
                if ((sin(a) >= 0) != (pass == 1)) continue;
                Friend f = e.friends.get(i);
                float depth = 1 + 0.35f * sin(a);
                float hx = x + cos(a) * w * 0.28f * grow, hy = y + sin(a) * h * 0.2f * grow;
                for (int k = 1; k <= 10; k++) {
                    double b = a - k * 0.07;
                    glow(g, x + cos(b) * w * 0.28f * grow, y + sin(b) * h * 0.2f * grow, (20 - k * 1.5f) * depth,
                            argb(0.5f - k * 0.045f, 0x9A5CFF));
                }
                head(g, f, hx, hy, 24 * depth, 0);
                text(g, f.name(), hx, hy + 14 * depth, depth, -1);
            }
            if (pass == 0) {
                float r = h * 0.09f * grow * (1 + 0.25f * clamp((t - 3800) / 700f));
                inflow(g, x, y, r, t);
                blackHole(g, x, y, r, t / 500f);
            }
        }
        text(g, n == 1 ? "1 FRIEND ONLINE" : n + " FRIENDS ONLINE", x, h * 0.08f, 2 * grow, 0xFFFFD040);
    }

    // ---- three or more friends: slot machine and coin fountain ----
    private static void jackpot(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), n = e.friends.size();
        int bw = 196, bh = 96, x = 8;
        float out = clamp((t - 6500) / 500f);
        int y = (int) (-bh - 4 + (bh + 12) * back(t / 500f) - out * (bh + 20));
        float cx = x + bw / 2f, cy = y + bh / 2f;
        boolean won = t >= 2800;
        if (won) {
            image(g, "rays", 256, cx, cy, 460, 460, t / 1500f, argb(0.6f * (1 - out), 0xFFD040));
            glow(g, cx, cy, 340, argb(0.7f * (1 - out), 0xFF8020));
        }
        g.fill(x - 2, y - 2, x + bw + 2, y + bh + 2, won && t / 150 % 2 == 0 ? 0xFFFFF4A0 : 0xFF5A0A12);
        g.fill(x, y, x + bw, y + bh, 0xFFE0A020);
        g.fill(x + 3, y + 3, x + bw - 3, y + bh - 3, 0xFFA01828);
        g.fill(x + 8, y + 9, x + bw - 8, y + 27, 0xFF2A0810);
        for (int i = 0; i < 16; i++) {
            glow(g, x + 13 + i * 11, y + 6, 9, (i + t / 150) % 2 == 0 ? 0xFFFFF4A0 : 0xFF806020);
        }
        for (int i = 0; i < 3; i++) {
            int rx = x + 10 + i * 60, ry = y + 31, rw = 56, rh = 48;
            long stop = 1400 + i * 700;
            g.fill(rx, ry, rx + rw, ry + rh, 0xFFF4ECD8);
            g.enableScissor(rx, ry, rx + rw, ry + rh);
            if (t < stop) {
                float offset = t % 90 / 90f * 28;
                for (int row = -1; row < 3; row++) {
                    int index = (int) Math.floorMod(t / 90 - row + i, (long) n);
                    head(g, e.friends.get(index), rx + rw / 2f, ry - 4 + row * 28 + offset, 22, 0);
                }
            } else {
                Friend f = e.friends.get(i % n);
                float since = clamp((t - stop) / 300f);
                float bounce = sin(since * Math.PI * 2) * 6 * (1 - since);
                head(g, f, rx + rw / 2f, ry + 19 + bounce, 28, 0);
                float scale = Math.min(1f, (rw - 4) / (float) Math.max(1, Minecraft.getInstance().font.width(f.name())));
                text(g, f.name(), rx + rw / 2f, ry + 37 + bounce, scale, 0xFF202020);
            }
            g.disableScissor();
            cue(e, i, t >= stop, "stop");
        }
        cue(e, 3, won, "jackpot");
        int[] rainbow = {0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55, 0xFF55FF55, 0xFF55FFFF, 0xFF5599FF, 0xFFFF55FF};
        text(g, won ? "JACKPOT" : "SPINNING...", cx, y + 14, won ? 1.4f : 1f,
                won ? rainbow[(int) (t / 120 % rainbow.length)] : -1);
        text(g, n + (n == 1 ? " friend online" : " friends online"), cx, y + 83, 1f, -1);
        if (won) {
            float q = clamp((t - 2800) / 700f);
            image(g, "ring", 256, cx, cy, q * w * 1.5f, q * w * 1.5f, 0, argb(1 - q, 0xFFE080));
            coins(g, cx, cy, t - 2800, w * 0.12f, 140);
        }
    }

    // ---- small always-on list of friends who are online ----
    static void panel(GuiGraphics g, Collection<Friend> friends) {
        var font = Minecraft.getInstance().font;
        int shown = 0;
        int y = Config.corner < 2 ? 4 : g.guiHeight() - Math.min(8, friends.size()) * 16 - 40;
        for (Friend f : friends) {
            if (shown++ == 8) break;
            int width = font.width(f.name()) + 32;
            int left = Config.corner % 2 == 0 ? 4 : g.guiWidth() - width - 4;
            g.fill(left, y, left + width, y + 14, 0xA0100820);
            g.fill(left, y, left + 2, y + 14, 0xFF9A5CFF);
            head(g, f, left + 10, y + 7, 10, 0);
            g.drawString(font, f.name(), left + 18, y + 3, -1, true);
            glow(g, left + width - 7, y + 7, 10, argb(0.7f + 0.3f * sin(System.currentTimeMillis() / 250.0), 0x55FF77));
            y += 16;
        }
    }

    // ---- money: bigger payments get bigger animations ----
    private static int tier(double amount) { // 0 = too small to animate
        for (int i = 3; i >= 0; i--) {
            if (amount >= Config.amounts[i]) return i + 1;
        }
        return 0;
    }

    static void pay(Friend from, double amount) {
        for (Effect e : queue) {
            if (e.type != Type.PAY) continue; // payments close together stack into a combo
            int before = tier(e.amount);
            e.amount += amount;
            e.combo++;
            e.friends = List.of(from);
            if (tier(e.amount) > before) { // upgraded: replay as the bigger animation
                e.start = -1;
                e.cues = 0;
            } else if (e.start >= 0) {
                e.end = Math.max(e.end, System.currentTimeMillis() - e.start + 2500);
            }
            return;
        }
        if (tier(amount) == 0) return;
        Effect e = new Effect(Type.PAY, List.of(from));
        e.amount = amount;
        queue.add(e);
    }

    private static void payment(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float x = w / 2f, y = h * 0.35f, fade = clamp((e.end - t) / 400f);
        long boom = tier == 1 ? 0 : tier == 2 ? 1800 : 2100;
        cue(e, 0, true, tier == 1 ? "cash" : tier == 2 ? "blackhole" : "charge");
        if (t < boom) { // a black hole charges up and eats coins
            float grow = clamp(t / 700f), collapse = clamp((t - boom + 300) / 300f);
            float r = h * (tier == 2 ? 0.08f : 0.12f) * grow * (1 - collapse * 0.9f);
            float shake = tier == 2 ? 0 : t * t / 700000f;
            float sx = x + sin(t / 17.0) * shake, sy = y + cos(t / 13.0) * shake;
            if (tier > 2) g.fill(0, 0, w, h, argb(0.5f * grow, 0x12041F));
            inflow(g, sx, sy, r, t);
            blackHole(g, sx, sy, r, t * (float) t / 900000f);
            for (int i = 0; i < tier * 20; i++) {
                float p = (t - i * 20) / 1000f;
                if (p <= 0 || p >= 1) continue;
                double a = i * 2.4 + p * 5;
                float d = (1 - p) * h * 0.5f, size = 14 * (1 - p * 0.6f);
                image(g, "coin", 64, sx + cos(a) * d, sy + sin(a) * d * 0.5f, size, size, 0, -1);
            }
            return;
        }
        long after = t - boom;
        if (tier > 1) cue(e, 1, true, tier == 2 ? "cash" : "boom");
        if (tier >= 3) {
            image(g, "rays", 256, x, y, w * 1.2f, w * 1.2f, after / 2500f, argb(fade * 0.6f, 0xFFD040));
            glow(g, x, y, h * 0.9f, argb(fade * 0.7f, tier == 4 ? 0xFF8020 : 0x9050FF));
            explosion(g, x, y, after, true);
        } else {
            glow(g, x, y, h * 0.5f, argb(fade * 0.7f, 0xFFB020));
            if (tier == 2 && after < 600) {
                image(g, "ring", 256, x, y, after / 600f * w, after / 600f * w, 0, argb(1 - after / 600f, 0xB070FF));
            }
        }
        coins(g, x, y, after, 0, tier == 4 ? 220 : tier * 30);
        if (tier == 4) { // fireworks
            explosion(g, w * 0.2f, h * 0.3f, after - 900, false);
            explosion(g, w * 0.8f, h * 0.35f, after - 1800, false);
            explosion(g, x, h * 0.75f, after - 2700, false);
            cue(e, 2, after >= 900, "jackpot");
        }
        float pop = back(after / 400f), scale = (1.5f + tier * 0.5f) * pop;
        double value = e.amount * (1 - Math.pow(1 - clamp(after / 1200f), 3)); // counts up
        int color = tier < 4 ? 0x55FF55 : t / 150 % 2 == 0 ? 0xFFD040 : 0xFF55FF;
        text(g, "+$" + String.format(Locale.US, "%,.0f", value), x, y - 4 * scale, scale, argb(fade, color));
        if (tier == 4) text(g, "MEGA PAYMENT", x, y - 4 * scale - 22, 2 * pop, argb(fade, 0xFFD040));
        Friend from = e.friends.get(0);
        head(g, from, x, y + 30, 28 * pop * fade, 0);
        text(g, "from " + from.name(), x, y + 48, 1.2f * pop, argb(fade, 0xFFFFFF));
        if (e.combo > 1) text(g, "COMBO x" + e.combo, x, y + 64, 1.5f, argb(fade, 0xFFAA00));
    }

    // ---- building blocks ----
    private static void blackHole(GuiGraphics g, float x, float y, float r, float spin) {
        if (r < 1) return;
        int cy = Math.max(0, Math.min(g.guiHeight(), (int) y));
        glow(g, x, y, r * 9, 0x907A3CFF);
        g.enableScissor(0, 0, g.guiWidth(), cy);
        image(g, "disc", 512, x, y, r * 6, r * 1.9f, spin, -1);
        g.disableScissor();
        image(g, "disc", 512, x, y, r * 3.2f, r * 3.2f, -spin * 0.6f, -1);
        image(g, "core", 512, x, y, r * 4, r * 4, 0, -1);
        g.enableScissor(0, cy, g.guiWidth(), g.guiHeight()); // front of the disc covers the core
        image(g, "disc", 512, x, y, r * 6, r * 1.9f, spin, -1);
        g.disableScissor();
    }

    private static void inflow(GuiGraphics g, float x, float y, float r, long t) {
        for (int i = 0; i < 90; i++) {
            float p = (t / 900f + i * 0.618f) % 1f;
            for (int k = 0; k < 7; k++) {
                float d = r * (6 - p * 4.8f) + k * r * 0.09f;
                double a = i * 2.39996 + p * 2.5 - k * 0.035;
                int px = (int) (x + cos(a) * d), py = (int) (y + sin(a) * d * 0.6f), s = k < 2 ? 2 : 1;
                g.fill(px, py, px + s, py + s, argb(p * (0.9f - k * 0.12f), i % 3 == 0 ? 0xFFB060 : 0xD8C0FF));
            }
        }
    }

    // shockwaves, sparks and one flash; t is the time since the blast
    private static void explosion(GuiGraphics g, float x, float y, long t, boolean flash) {
        if (t < 0 || t > 1800) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float p = t / 1800f, ease = 1 - (1 - p) * (1 - p) * (1 - p);
        for (int i = 0; i < 3; i++) {
            float q = (t - i * 140) / 900f;
            if (q <= 0 || q >= 1) continue;
            float size = (1 - (1 - q) * (1 - q) * (1 - q)) * w * (1.4f - i * 0.3f);
            image(g, "ring", 256, x, y, size, size, 0, argb(1 - q, i == 0 ? 0xFFFFFF : i == 1 ? 0xFFB050 : 0xA060FF));
        }
        for (int i = 0; i < 220; i++) {
            double a = i * 2.39996;
            float dist = (0.2f + (i * 0.754877f) % 1f * 0.6f) * w * ease;
            glow(g, x + cos(a) * dist, y + sin(a) * dist * 0.75f + p * p * h * 0.25f, (1 - p) * (i % 9 == 0 ? 24 : 10),
                    argb(1 - p, i % 3 == 0 ? 0xFFF4C8 : i % 3 == 1 ? 0xFF8A30 : 0xB070FF));
        }
        if (flash && Config.flashes && t < 500) g.fill(0, 0, w, h, argb(0.7f * (1 - t / 500f), 0xFFF0DC));
    }

    private static void coins(GuiGraphics g, float x, float y, long t, float drift, int count) {
        for (int i = 0; i < count; i++) {
            float age = (t - i * 18) / 1000f;
            if (age < 0) continue;
            float px = x + (cos(i * 2.39996) * (40 + i % 7 * 30) + drift) * age;
            float py = y - (100 + i % 5 * 45) * age + 240 * age * age;
            if (py > g.guiHeight()) continue;
            float flip = Math.max(0.15f, Math.abs(cos(age * 9 + i)));
            image(g, "coin", 64, px, py, 13 * flip, 13, 0, -1);
        }
    }

    private static void image(GuiGraphics g, String name, int tex, float x, float y, float w, float h, float angle, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / tex, h / tex);
        g.pose().rotate(angle);
        g.blit(RenderPipelines.GUI_TEXTURED, id("textures/" + name + ".png"), -tex / 2, -tex / 2, 0f, 0f,
                tex, tex, tex, tex, color);
        g.pose().popMatrix();
    }

    private static void glow(GuiGraphics g, float x, float y, float size, int color) {
        image(g, "glow", 128, x, y, size, size, 0, color);
    }

    private static void head(GuiGraphics g, Friend f, float x, float y, float size, float angle) {
        if (f.info() == null || size < 1) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().rotate(angle);
        g.pose().scale(size / 32f, size / 32f);
        PlayerFaceRenderer.draw(g, f.info().getSkin(), -16, -16, 32);
        g.pose().popMatrix();
    }

    private static void text(GuiGraphics g, String s, float x, float y, float scale, int color) {
        if (scale <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.drawCenteredString(Minecraft.getInstance().font, s, 0, 0, color);
        g.pose().popMatrix();
    }

    private static void cue(Effect e, int number, boolean due, String sound) {
        Minecraft mc = Minecraft.getInstance();
        if (!due || e.cues != number || mc.player == null) return;
        e.cues++;
        if (Config.sounds) mc.player.playSound(SoundEvent.createVariableRangeEvent(id(sound)), 0.9f, 1f);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("friendfx", path);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static float back(float p) { // ease with a little overshoot
        float q = clamp(p) - 1;
        return 1 + 2.7f * q * q * q + 1.7f * q * q;
    }

    private static int argb(float alpha, int rgb) {
        return ((int) (clamp(alpha) * 255) << 24) | rgb;
    }
}
