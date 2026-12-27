package friendfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

final class ConfigScreen extends Screen {
    private static final String[] CORNERS = {"top left", "top right", "bottom left", "bottom right"};
    private static final String[] TIERS = {"Coins", "Black hole", "Supernova", "Mega"};

    ConfigScreen() {
        super(Component.literal("Friend FX settings"));
    }

    @Override
    protected void init() {
        int left = width / 2 - 152, right = width / 2 + 4;
        button(left, 22, 148, () -> on("Friend effects", Config.friendFx), () -> Config.friendFx = !Config.friendFx);
        button(right, 22, 148, () -> on("Payment effects", Config.payFx), () -> Config.payFx = !Config.payFx);
        button(left, 42, 148, () -> on("Jackpot", Config.jackpot), () -> Config.jackpot = !Config.jackpot);
        button(right, 42, 148, () -> on("Say who paid", Config.payChat), () -> Config.payChat = !Config.payChat);
        button(left, 62, 148, () -> on("Friend list", Config.friendList), () -> Config.friendList = !Config.friendList);
        button(right, 62, 148, () -> "List: " + CORNERS[Config.corner], () -> Config.corner = (Config.corner + 1) % 4);
        button(left, 82, 148, () -> "Jackpot at " + Config.jackpotAt + " friends",
                () -> Config.jackpotAt = Config.jackpotAt >= 6 ? 2 : Config.jackpotAt + 1);
        button(right, 82, 148, () -> on("Galaxy key (B)", Config.galaxy), () -> Config.galaxy = !Config.galaxy);
        button(left, 102, 148, () -> on("Sounds", Config.sounds), () -> Config.sounds = !Config.sounds);
        button(right, 102, 148, () -> on("Screen flashes", Config.flashes), () -> Config.flashes = !Config.flashes);

        for (int i = 0; i < 4; i++) {
            int tier = i;
            EditBox box = new EditBox(font, left + i * 77, 136, 73, 16, Component.literal(TIERS[i]));
            box.setValue(Config.shortText(Config.amounts[i]));
            box.setResponder(text -> {
                double value = Pay.parse(text);
                if (value >= 0) Config.amounts[tier] = value;
            });
            addRenderableWidget(box);
            button(left + i * 77, 154, 73, () -> "Test", () -> preview(tier));
        }

        EditBox format = new EditBox(font, left, 188, 304, 16, Component.literal("Payment message"));
        format.setMaxLength(120);
        format.setValue(Config.format);
        format.setResponder(text -> Config.format = text);
        addRenderableWidget(format);
        button(width / 2 - 50, 224, 100, () -> "Done", this::onClose);
    }

    private void button(int x, int y, int w, Supplier<String> label, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label.get()), b -> {
            action.run();
            b.setMessage(Component.literal(label.get()));
        }).bounds(x, y, w, 18).build());
    }

    private static String on(String name, boolean value) {
        return name + ": " + (value ? "\u00a7aON" : "\u00a7cOFF");
    }

    private void preview(int tier) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(null);
        Fx.clear();
        Fx.pay(Pay.player(mc.player.getName().getString()), Math.max(1, Config.amounts[tier]));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int left = width / 2 - 152;
        g.drawCenteredString(font, "Friend FX settings", width / 2, 8, 0xFFFFD040);
        for (int i = 0; i < 4; i++) g.drawString(font, TIERS[i] + " $", left + i * 77, 125, 0xFFFFFFFF, true);
        g.drawString(font, "If auto fails, type it: {player} paid you ${amount}", left, 177, 0xFFAAAAAA, true);
        g.drawString(font, font.plainSubstrByWidth(Pay.status(), 304), left, 210, 0xFF55FF55, true);
    }

    @Override
    public void removed() {
        Config.save();
    }
}
