package friendfx;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

public class FriendFx implements ClientModInitializer {
    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("friendfx.txt");
    private final Set<String> friends = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<String, Fx.Friend> online = new LinkedHashMap<>();
    private final Map<String, Integer> missing = new HashMap<>();
    private boolean openMenu;

    @Override
    public void onInitializeClient() {
        Config.load();
        load();
        Pay.init();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("friendfx", "main"));
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.friendfx.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.friendfx.show", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            tick(mc);
            while (menu.consumeClick()) openMenu = true;
            if (openMenu) {
                openMenu = false;
                mc.setScreen(new ConfigScreen());
            }
            while (key.consumeClick()) {
                if (mc.player == null || !Config.galaxy) continue;
                if (online.isEmpty()) {
                    mc.player.displayClientMessage(Component.literal("No friends online. Try /friend test galaxy"), true);
                } else {
                    Fx.clear();
                    Fx.add(Fx.Type.GALAXY, new ArrayList<>(online.values()));
                }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("friendfx").executes(c -> {
                    openMenu = true;
                    return 1;
                })));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("friendfx", "overlay"), (g, delta) -> {
            if (Config.friendList && !Fx.playing(Fx.Type.JACKPOT)) Fx.panel(g, online.values());
            Fx.render(g);
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("friend")
                        .then(verb("add", () -> tabNames().stream().filter(n -> !friends.contains(n)).toList(), (src, n) -> {
                            friends.add(n);
                            save();
                            say(src, "\u00a7aAdded " + n);
                        }))
                        .then(verb("remove", () -> new ArrayList<>(friends), (src, n) -> {
                            boolean removed = friends.remove(n);
                            save();
                            say(src, removed ? "\u00a7cRemoved " + n : n + " is not on your list");
                        }))
                        .then(verb("test", () -> List.of("arrive", "leave", "jackpot", "galaxy"), this::test))
                        .then(ClientCommandManager.literal("list").executes(c -> {
                            say(c.getSource(), "Friends: " + String.join(", ", friends));
                            say(c.getSource(), "\u00a7aOnline: " + String.join(", ", online.keySet()));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("hud").executes(c -> {
                            Config.friendList = !Config.friendList;
                            Config.save();
                            say(c.getSource(), "Friend list on screen: " + (Config.friendList ? "on" : "off"));
                            return 1;
                        }))));
    }

    // "/friend <verb> <name>" with tab suggestions
    private LiteralArgumentBuilder<FabricClientCommandSource> verb(String word, Supplier<List<String>> options,
                                                                 BiConsumer<FabricClientCommandSource, String> action) {
        return ClientCommandManager.literal(word).then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                .suggests((c, builder) -> {
                    String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                    for (String option : options.get()) {
                        if (option.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(option);
                    }
                    return builder.buildFuture();
                })
                .executes(c -> {
                    action.accept(c.getSource(), StringArgumentType.getString(c, "name").trim());
                    return 1;
                }));
    }

    private List<String> tabNames() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return List.of();
        return connection.getOnlinePlayers().stream().map(p -> p.getProfile().name())
                .filter(n -> n.matches("[.*+]?\\w{1,16}")).sorted().toList();
    }

    private void tick(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) {
            online.clear();
            missing.clear();
            Fx.clear();
            return;
        }
        Map<String, Fx.Friend> now = new HashMap<>();
        for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
            String name = p.getProfile().name();
            if (friends.contains(name)) now.put(name, new Fx.Friend(name, p));
        }
        List<Fx.Friend> arrived = new ArrayList<>();
        for (Fx.Friend f : now.values()) {
            missing.remove(f.name());
            if (online.put(f.name(), f) == null) arrived.add(f);
        }
        for (String name : new ArrayList<>(online.keySet())) {
            if (now.containsKey(name)) continue;
            if (!friends.contains(name)) {
                online.remove(name);
            } else if (missing.merge(name, 1, Integer::sum) > 40) { // 2s grace so lag doesn't spam
                missing.remove(name);
                Fx.Friend gone = online.remove(name);
                if (Config.friendFx) Fx.add(Fx.Type.LEAVE, List.of(gone));
            }
        }
        if (arrived.isEmpty()) return;
        if (Config.friendFx && arrived.size() <= 2) arrived.forEach(f -> Fx.add(Fx.Type.ARRIVE, List.of(f)));
        if (Config.jackpot && online.size() >= Config.jackpotAt) Fx.add(Fx.Type.JACKPOT, new ArrayList<>(online.values()));
    }

    private void test(FabricClientCommandSource src, String what) {
        Minecraft mc = Minecraft.getInstance();
        Fx.Type type;
        try {
            type = Fx.Type.valueOf(what.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            say(src, "Use arrive, leave, jackpot or galaxy");
            return;
        }
        List<Fx.Friend> list = new ArrayList<>(online.values());
        if (list.isEmpty()) {
            list.add(new Fx.Friend(mc.player.getName().getString(), mc.getConnection().getPlayerInfo(mc.player.getUUID())));
        }
        Fx.clear();
        Fx.add(type, list);
    }

    private void say(FabricClientCommandSource src, String message) {
        src.sendFeedback(Component.literal(message));
    }

    private void load() {
        try {
            if (Files.exists(file)) Files.readAllLines(file).stream().filter(s -> !s.isBlank()).forEach(friends::add);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void save() {
        try {
            Files.write(file, friends);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
