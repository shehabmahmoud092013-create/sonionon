package friendfx;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class Config {
    static boolean friendFx = true, jackpot = true, friendList = true, galaxy = true;
    static boolean payFx = true, payChat = true, sounds = true, flashes = true;
    static int corner = 0, jackpotAt = 3;
    static double[] amounts = {0, 1_000, 100_000, 10_000_000}; // coins, black hole, supernova, mega
    static String format = "";

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("friendfx.properties");
    }

    static void load() {
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file())) {
            p.load(in);
        } catch (IOException e) {
            return; // first run
        }
        friendFx = flag(p, "friendFx");
        jackpot = flag(p, "jackpot");
        friendList = flag(p, "friendList");
        galaxy = flag(p, "galaxy");
        payFx = flag(p, "payFx");
        payChat = flag(p, "payChat");
        sounds = flag(p, "sounds");
        flashes = flag(p, "flashes");
        format = p.getProperty("format", "");
        try {
            corner = Math.floorMod(Integer.parseInt(p.getProperty("corner", "0")), 4);
            jackpotAt = Integer.parseInt(p.getProperty("jackpotAt", "3"));
            for (int i = 0; i < 4; i++) {
                amounts[i] = Double.parseDouble(p.getProperty("amount" + i, String.valueOf(amounts[i])));
            }
        } catch (NumberFormatException e) {
            e.printStackTrace();
        }
    }

    private static boolean flag(Properties p, String key) {
        return Boolean.parseBoolean(p.getProperty(key, "true"));
    }

    static void save() {
        Properties p = new Properties();
        p.setProperty("friendFx", String.valueOf(friendFx));
        p.setProperty("jackpot", String.valueOf(jackpot));
        p.setProperty("friendList", String.valueOf(friendList));
        p.setProperty("galaxy", String.valueOf(galaxy));
        p.setProperty("payFx", String.valueOf(payFx));
        p.setProperty("payChat", String.valueOf(payChat));
        p.setProperty("sounds", String.valueOf(sounds));
        p.setProperty("flashes", String.valueOf(flashes));
        p.setProperty("format", format);
        p.setProperty("corner", String.valueOf(corner));
        p.setProperty("jackpotAt", String.valueOf(jackpotAt));
        for (int i = 0; i < 4; i++) p.setProperty("amount" + i, String.valueOf(amounts[i]));
        try (Writer out = Files.newBufferedWriter(file())) {
            p.store(out, "Friend FX settings");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static String shortText(double value) {
        String[] suffix = {"", "k", "m", "b", "t"};
        int i = 0;
        while (i < 4 && value >= 1000 && value % 1000 == 0) {
            value /= 1000;
            i++;
        }
        return (value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value)) + suffix[i];
    }
}
