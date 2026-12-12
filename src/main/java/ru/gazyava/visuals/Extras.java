package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import java.util.ArrayList;
import java.util.List;

/** Киллфид, эффект тотема на экране, стиль чата и автоподключение наборов с упаковками. */
public final class Extras {
    record Line(String text, int color, long time) {}
    static final List<Line> feed = new ArrayList<>();
    static long popStart;
    static int popSkin = 1;

    private static int skinKey = Integer.MIN_VALUE, elytraKey = Integer.MIN_VALUE;
    private static Double chatBg, chatText;

    static void log(String text, int color) {
        if (!Module.KILLFEED.enabled) return;
        feed.add(new Line(text, color, System.currentTimeMillis()));
        while (feed.size() > 6) feed.remove(0);
    }

    /** Сообщения о смертях из чата попадают в киллфид. */
    static void message(Component msg) {
        if (msg.getContents() instanceof TranslatableContents tc && tc.getKey().startsWith("death."))
            log("☠ " + msg.getString(), 0xFFFFFF);
    }

    /** Мой тотем сработал: на экране вылетает выбранная упаковка. */
    static void selfPop() {
        popStart = System.currentTimeMillis();
        popSkin = Module.TOTEMS.mode > 0 ? Module.TOTEMS.mode : 1 + (int) (Math.random() * 3);
    }

    private static int ticks;

    static void tick(Minecraft mc) {
        Social.tick(mc, ++ticks);
        feed.removeIf(l -> System.currentTimeMillis() - l.time > 6000);
        // чат: прозрачный фон, пока модуль включён
        var bg = mc.options.textBackgroundOpacity();
        if (Module.CHAT_STYLE.enabled) {
            if (chatBg == null) chatBg = bg.get();
            if (bg.get() > 0.12) bg.set(0.12);
        } else if (chatBg != null) {
            bg.set(chatBg);
            chatBg = null;
        }
        // выбранный вид тотема сразу включает набор ресурсов с упаковкой
        int key = Module.TOTEMS.enabled ? Module.TOTEMS.mode : 0;
        if (skinKey == Integer.MIN_VALUE) skinKey = key;
        else if (key != skinKey) {
            skinKey = key;
            applySkin(mc, key);
        }
        int ek = Module.ELYTRA.enabled ? Module.ELYTRA.mode + 1 : 0;
        if (elytraKey == Integer.MIN_VALUE) elytraKey = ek == 0 ? 0 : Integer.MIN_VALUE;
        if (ek != elytraKey) {
            elytraKey = ek;
            applyElytra(mc, ek);
        }
    }

    private static void applyElytra(Minecraft mc, int mode) {
        try {
            var repo = mc.getResourcePackRepository();
            repo.reload();
            String[] names = {"elytra_misery", "elytra_fire", "elytra_ice", "elytra_rainbow", "elytra_gold"};
            List<String> selected = new ArrayList<>(repo.getSelectedIds());
            selected.removeIf(id -> id.contains("gazyavavisual") && id.contains("elytra_"));
            if (mode > 0)
                for (var pack : repo.getAvailablePacks())
                    if (pack.getId().contains("gazyavavisual") && pack.getId().endsWith(names[mode - 1])) selected.add(pack.getId());
            repo.setSelected(selected);
            mc.options.updateResourcePacks(repo);
        } catch (RuntimeException ignored) {
            // набор не нашёлся
        }
    }

    private static void applySkin(Minecraft mc, int mode) {
        try {
            var repo = mc.getResourcePackRepository();
            repo.reload();
            String[] names = {"hrumki", "kiriki", "gazyava"};
            List<String> selected = new ArrayList<>(repo.getSelectedIds());
            selected.removeIf(id -> id.contains("gazyavavisual") && (id.endsWith("hrumki") || id.endsWith("kiriki") || id.endsWith("gazyava")));
            if (mode > 0) {
                String want = names[mode - 1];
                for (var pack : repo.getAvailablePacks())
                    if (pack.getId().contains("gazyavavisual") && pack.getId().endsWith(want)) selected.add(pack.getId());
            }
            repo.setSelected(selected);
            mc.options.updateResourcePacks(repo);
        } catch (RuntimeException ignored) {
            // набор не нашёлся: HUD-иконка всё равно работает
        }
    }
}
