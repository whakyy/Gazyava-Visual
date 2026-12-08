package ru.gazyava.casino;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class Casino implements ModInitializer {
    public static Runnable open = () -> {};
    public static Item PHONE;
    private static final Random RND = new Random();

    static class PhoneItem extends Item {
        PhoneItem(Properties p) { super(p); }
        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (level.isClientSide()) open.run();
            return InteractionResult.SUCCESS;
        }
    }

    static class State {
        int chips = 1000;
        int bet, mines, board, opened;
        boolean playing, flying;
        long start;
        double crash;
    }
    private static final Map<UUID, State> STATES = new HashMap<>();

    @Override
    public void onInitialize() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("casino", "phone"));
        PHONE = Registry.register(BuiltInRegistries.ITEM, key, new PhoneItem(new Item.Properties().setId(key).stacksTo(1)));
        PayloadTypeRegistry.serverboundPlay().register(Net.Req.TYPE, Net.Req.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Net.Res.TYPE, Net.Res.CODEC);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            Inventory inv = handler.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++)
                if (inv.getItem(i).getItem() == PHONE) return;
            give(handler.player, new ItemStack(PHONE));
        }));

        ServerPlayNetworking.registerGlobalReceiver(Net.Req.TYPE, (payload, ctx) -> {
            Player p = ctx.player();
            Path file = ctx.server().getWorldPath(LevelResource.ROOT).resolve("casino_" + p.getUUID() + ".txt");
            // Состояние держится в памяти, фишки и текущая ставка пишутся в мир
            State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
            try {
                s.chips = Files.exists(file) ? Integer.parseInt(Files.readString(file).trim()) : 1000;
            } catch (IOException | NumberFormatException e) { s.chips = 1000; }
            String res = handle(p, s, payload.s().split(" "));
            try { Files.writeString(file, Integer.toString(s.chips)); } catch (IOException ignored) {}
            if (res != null) ServerPlayNetworking.send(ctx.player(), new Net.Res(res));
        });
    }

    private static void give(Player p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), stack));
    }

    private static boolean takeDiamond(Player p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.getItem() == Items.DIAMOND) { st.shrink(1); return true; }
        }
        return false;
    }

    private static boolean pay(State s, int bet) {
        if (bet <= 0 || s.chips < bet) return false;
        s.chips -= bet;
        return true;
    }

    private static int add(int chips, double win) { return (int) Math.min(1_000_000_000L, chips + Math.round(win)); }

    private static double mineMult(State s) {
        double m = 0.97;
        for (int i = 0; i < Integer.bitCount(s.opened); i++) m *= (25.0 - i) / (25 - s.mines - i);
        return Integer.bitCount(s.opened) == 0 ? 1 : m;
    }

    private static String mineState(State s, String msg) {
        return "m;" + s.chips + ";" + msg + ";" + (s.playing ? 1 : 0) + ";" + s.opened + ";"
            + (s.playing ? 0 : s.board) + ";" + Math.round(mineMult(s) * 100);
    }

    static double rocketAt(double seconds) { return Math.exp(0.15 * seconds); }

    private static String rocketState(State s, String msg, int st, double mult) {
        return "c;" + s.chips + ";" + msg + ";" + st + ";" + Math.round(mult * 100);
    }

    private static String handle(Player p, State s, String[] a) {
        switch (a[0]) {
            case "sync":
                return "s;" + s.chips + "; ";
            case "dep":
                if (!takeDiamond(p)) return "s;" + s.chips + ";Нет алмазов";
                s.chips = add(s.chips, 100);
                return "s;" + s.chips + ";+100 фишек";
            case "wd":
                if (!pay(s, 100)) return "s;" + s.chips + ";Нужно 100 фишек";
                give(p, new ItemStack(Items.DIAMOND));
                return "s;" + s.chips + ";Получен алмаз";
            case "mstart": {
                int bet = Integer.parseInt(a[1]), mines = Math.max(1, Math.min(24, Integer.parseInt(a[2])));
                if (s.playing) return mineState(s, "Игра уже идёт");
                if (!pay(s, bet)) return "s;" + s.chips + ";Не хватает фишек";
                s.bet = bet; s.mines = mines; s.board = 0; s.opened = 0; s.playing = true;
                while (Integer.bitCount(s.board) < mines) s.board |= 1 << RND.nextInt(25);
                return mineState(s, "Открывай клетки");
            }
            case "mopen": {
                int i = Integer.parseInt(a[1]);
                if (!s.playing || i < 0 || i > 24 || (s.opened & 1 << i) != 0) return null;
                if ((s.board & 1 << i) != 0) { s.playing = false; return mineState(s, "БУМ! Проигрыш"); }
                s.opened |= 1 << i;
                if (Integer.bitCount(s.opened) == 25 - s.mines) return handle(p, s, new String[]{"mcash"});
                return mineState(s, "Чисто!");
            }
            case "mcash": {
                if (!s.playing || s.opened == 0) return null;
                s.playing = false;
                long win = Math.round(s.bet * mineMult(s));
                s.chips = add(s.chips, win);
                return mineState(s, "Забрал " + win);
            }
            case "r": {
                int bet = Integer.parseInt(a[1]), color = Integer.parseInt(a[2]);
                if (!pay(s, bet)) return "s;" + s.chips + ";Не хватает фишек";
                int n = RND.nextInt(15); // 0 зелёное, нечётные красные, чётные чёрные
                int got = n == 0 ? 2 : (n % 2 == 1 ? 0 : 1);
                int win = got == color ? bet * (color == 2 ? 14 : 2) : 0;
                s.chips = add(s.chips, win);
                return "r;" + s.chips + ";" + (win > 0 ? "Выигрыш " + win : "Мимо") + ";" + n;
            }
            case "cstart": {
                int bet = Integer.parseInt(a[1]);
                if (s.flying && rocketAt((System.nanoTime() - s.start) / 1e9) < s.crash) return null;
                if (!pay(s, bet)) return "s;" + s.chips + ";Не хватает фишек";
                s.bet = bet; s.flying = true; s.start = System.nanoTime();
                s.crash = Math.min(100, Math.max(1, 0.97 / (1 - RND.nextDouble())));
                return rocketState(s, "Летим!", 1, 1);
            }
            case "cpoll":
            case "ccash": {
                if (!s.flying) return null;
                double now = rocketAt((System.nanoTime() - s.start) / 1e9);
                if (now >= s.crash) { s.flying = false; return rocketState(s, "Ракета взорвалась!", 2, s.crash); }
                if (a[0].equals("cpoll")) return null;
                s.flying = false;
                long win = Math.round(s.bet * now);
                s.chips = add(s.chips, win);
                return rocketState(s, "Забрал " + win, 3, now);
            }
            default:
                return null;
        }
    }
}
