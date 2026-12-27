package friendfx;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Pay {
    // anchored to the start of the line, so normal player chat doesn't set it off
    private static final String TAGS = "(?:\\[[^\\]]*\\] ?)*";
    private static final String RANK = "(?:[^\\s:<>|\\u00bb]+ )??";
    private static final String START = "^" + TAGS
            + "(?:(?:economy|eco|money|bank|payments?|server|restcraft|survival) ?(?:\\u00bb|\\||:|>>?|\\u2192|-) ?)?";
    private static final String NAME = "(?<name>[.*+]?\\w{1,16})";
    private static final String NUMBER = "(?<num>\\d[\\d,]*(?:\\.\\d+)?) ?(?<suf>[kmbt](?![a-z]))?";
    private static final String MONEY = "[^\\d:>\\u00bb]{0,4}?" + NUMBER;
    private static final String VERB = " (?:has )?(?:just )?(?:paid|sent|gave) ";
    private static final Pattern[] PATTERNS = {
            compile(START + TAGS + RANK + NAME + VERB + "you " + MONEY),
            compile(START + TAGS + RANK + NAME + VERB + MONEY + "\\D{0,12}? to you"),
            compile(START + MONEY + "\\D{0,12}? (?:has been |was )?received from " + TAGS + NAME),
            compile(START + "(?:you(?:'ve| have)? )?received " + MONEY + "\\D{0,12}? from " + TAGS + NAME),
            compile(START + "you(?:'ve| have)? (?:been )?(?:paid|sent|given) " + MONEY + "\\D{0,12}? by " + TAGS + NAME),
    };
    // fancy small capital letters a to z, which some servers use in messages
    private static final String SMALL = "\u1d00\u0299\u1d04\u1d05\u1d07\ua730\u0262\u029c\u026a\u1d0a\u1d0b\u029f\u1d0d"
            + "\u0274\u1d0f\u1d18\u01eb\u0280\ua731\u1d1b\u1d1c\u1d20\u1d21x\u028f\u1d22";

    private static final Deque<String> history = new ArrayDeque<>();
    private static String unknown = "";
    private static String last = "";
    private static boolean lastBar, announcing;
    private static long lastTime;

    static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> read(message.getString(), overlay));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("payfx")
                        .then(ClientCommandManager.literal("test")
                                .then(ClientCommandManager.argument("amount", StringArgumentType.greedyString())
                                        .suggests((c, builder) -> {
                                            for (String hint : new String[]{"500", "5k", "500k", "50m"}) {
                                                if (hint.startsWith(builder.getRemaining())) builder.suggest(hint);
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(c -> {
                                            double value = parse(StringArgumentType.getString(c, "amount"));
                                            if (value <= 0) {
                                                c.getSource().sendFeedback(Component.literal("Try /payfx test 5k"));
                                                return 0;
                                            }
                                            Fx.clear();
                                            Fx.pay(player(Minecraft.getInstance().player.getName().getString()), value);
                                            return 1;
                                        })))
                        .then(ClientCommandManager.literal("history").executes(c -> {
                            if (history.isEmpty()) c.getSource().sendFeedback(Component.literal("No payments seen yet"));
                            for (String line : history) c.getSource().sendFeedback(Component.literal(line));
                            if (!unknown.isEmpty()) {
                                c.getSource().sendFeedback(Component.literal("Last line not recognised: " + unknown));
                            }
                            return 1;
                        }))));
    }

    private static Pattern compile(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    private static String normalize(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            int i = SMALL.indexOf(c);
            out.append(i >= 0 ? (char) ('a' + i) : c);
        }
        return out.toString().trim();
    }

    private static Matcher match(String text) {
        String format = normalize(Config.format);
        if (format.contains("{player}") && format.contains("{amount}")) { // the wording typed in the menu
            Matcher m = compile("^[^a-z0-9:<>\\u00bb]{0,6}" + TAGS + Pattern.quote(format)
                    .replace("{player}", "\\E" + NAME + "\\Q")
                    .replace("{amount}", "\\E" + NUMBER + "\\Q")).matcher(text);
            if (m.find()) return m;
        }
        for (Pattern pattern : PATTERNS) {
            Matcher m = pattern.matcher(text);
            if (m.find()) return m;
        }
        return null;
    }

    private static void read(String message, boolean bar) {
        if (announcing) return;
        String text = normalize(message.replaceAll("\u00a7.", ""));
        Matcher m = match(text);
        if (m == null) {
            if (text.matches("(?i).*(paid|receiv|sent you|\\$).*") && text.matches(".*\\d.*")) unknown = text;
            return;
        }
        long now = System.currentTimeMillis();
        // some servers send the same line to chat and the action bar: count it once
        if (text.equals(last) && bar != lastBar && now - lastTime < 1000) return;
        last = text;
        lastBar = bar;
        lastTime = now;

        String name = m.group("name");
        double value = money(m.group("num"), m.group("suf"));
        String amount = "$" + String.format(Locale.US, "%,.0f", value);
        history.addFirst(name + " paid you " + amount);
        if (history.size() > 10) history.removeLast();

        Minecraft mc = Minecraft.getInstance();
        if (Config.payChat && mc.player != null) {
            announcing = true; // our own chat line must not be read as a new payment
            mc.player.displayClientMessage(Component.literal(
                    "\u00a76\u00bb Money from \u00a7f" + name + "\u00a76: \u00a7a" + amount), false);
            announcing = false;
        }
        if (Config.payFx) Fx.pay(player(name), value);
    }

    static String status() {
        if (!history.isEmpty()) return "Last: " + history.peekFirst();
        if (!unknown.isEmpty()) return "Not recognised: " + unknown;
        return "No payments seen yet";
    }

    static Fx.Friend player(String name) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            for (PlayerInfo p : connection.getOnlinePlayers()) {
                if (p.getProfile().name().equalsIgnoreCase(name)) return new Fx.Friend(name, p);
            }
        }
        return new Fx.Friend(name, null);
    }

    static double parse(String input) {
        Matcher m = compile("(\\d[\\d,]*(?:\\.\\d+)?) ?([kmbt])?").matcher(input.trim());
        return m.matches() ? money(m.group(1), m.group(2)) : -1;
    }

    private static double money(String number, String suffix) {
        double value = Double.parseDouble(number.replace(",", ""));
        if (suffix != null) value *= Math.pow(1000, "kmbt".indexOf(suffix.toLowerCase(Locale.ROOT)) + 1);
        return value;
    }
}
