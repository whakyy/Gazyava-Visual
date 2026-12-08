package ru.gazyava.casino;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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
        boolean playing, flying, lastLow;
        long start;
        double crash;
        int level, debt, left, jx, jz;
        boolean jailed;
        String home = "minecraft:overworld";
        double hx, hy, hz;
        long worked;
    }
    private static final Map<UUID, State> STATES = new HashMap<>();
    private record Prize(ItemStack stack, int tick) {}
    private static final Map<UUID, Prize> PENDING = new HashMap<>();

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
            State s = state(ctx.server(), ctx.player());
            String res = handle(ctx.player(), s, payload.s().split(" "));
            save(ctx.server(), ctx.player(), s);
            if (res != null) ServerPlayNetworking.send(ctx.player(), new Net.Res(res));
        });
        // вышел во время прокрутки: выигрыш отдаётся сразу, чтобы не пропал
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Prize prize = PENDING.remove(handler.player.getUUID());
            if (prize != null) give(handler.player, prize.stack());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> STATES.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Prize prize = PENDING.get(p.getUUID());
                if (prize != null && server.getTickCount() >= prize.tick() && p.isAlive()) {
                    PENDING.remove(p.getUUID());
                    give(p, prize.stack());
                }
            }
            if (server.getTickCount() % 20 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) tick(server, p);
        });
    }

    private static Path file(MinecraftServer server, Player p) {
        return server.getWorldPath(LevelResource.ROOT).resolve("casino_" + p.getUUID() + ".txt");
    }

    private static State state(MinecraftServer server, Player p) {
        return STATES.computeIfAbsent(p.getUUID(), id -> {
            State s = new State();
            try {
                String[] a = Files.readString(file(server, p)).trim().split(" ");
                s.chips = Integer.parseInt(a[0]);
                if (a.length > 10) {
                    s.level = Integer.parseInt(a[1]); s.debt = Integer.parseInt(a[2]); s.left = Integer.parseInt(a[3]);
                    s.jailed = a[4].equals("1"); s.jx = Integer.parseInt(a[5]); s.jz = Integer.parseInt(a[6]);
                    s.home = a[7]; s.hx = Double.parseDouble(a[8]); s.hy = Double.parseDouble(a[9]); s.hz = Double.parseDouble(a[10]);
                }
            } catch (IOException | NumberFormatException ignored) {}
            return s;
        });
    }

    private static void save(MinecraftServer server, Player p, State s) {
        try {
            Files.writeString(file(server, p), s.chips + " " + s.level + " " + s.debt + " " + s.left + " "
                + (s.jailed ? 1 : 0) + " " + s.jx + " " + s.jz + " " + s.home + " " + s.hx + " " + s.hy + " " + s.hz);
        } catch (IOException ignored) {}
    }

    private static void run(MinecraftServer server, String dim, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
            "execute in " + dim + " run " + cmd);
    }

    /** Раз в секунду: таймер долга, захват коллекторами и возврат сбежавших в подвал. */
    private static void tick(MinecraftServer server, ServerPlayer p) {
        State s = state(server, p);
        if (s.debt <= 0 || !p.isAlive()) return;
        String name = p.getScoreboardName();
        String dim = p.level().dimension().identifier().toString();
        if (!s.jailed) {
            if (--s.left > 0) {
                if (s.left == 60) run(server, dim, "title " + name + " actionbar {text:\"Коллекторы будут через минуту!\",color:\"red\"}");
            } else {
                s.jailed = true;
                s.level = 0;
                s.playing = false;
                s.flying = false;
                s.debt += s.debt / 2;
                jail(server, p, s);
            }
            save(server, p, s);
        } else if (!dim.equals(s.home) || p.distanceToSqr(s.jx + 0.5, 201, s.jz - 0.5) > 25) {
            jail(server, p, s);
            save(server, p, s);
        }
    }

    private static void jail(MinecraftServer server, ServerPlayer p, State s) {
        String name = p.getScoreboardName();
        s.home = p.level().dimension().identifier().toString();
        s.hx = p.getX(); s.hy = p.getY(); s.hz = p.getZ();
        // Подвал строится над игроком: эти чанки точно загружены
        int x = p.getBlockX(), z = p.getBlockZ();
        s.jx = x; s.jz = z;
        run(server, s.home, "fill " + (x - 3) + " 200 " + (z - 3) + " " + (x + 3) + " 205 " + (z + 3) + " bedrock hollow");
        run(server, s.home, "fill " + (x - 2) + " 201 " + z + " " + (x + 2) + " 204 " + z + " barrier");
        run(server, s.home, "setblock " + (x - 2) + " 200 " + (z - 1) + " glowstone");
        run(server, s.home, "setblock " + (x + 2) + " 200 " + (z + 1) + " glowstone");
        run(server, s.home, "tp " + name + " " + (x + 0.5) + " 201 " + (z - 0.5) + " 0 0");
        removeCollectors(server, s);
        for (int dx = -1; dx <= 1; dx += 2)
            run(server, s.home, "summon vindicator " + (x + dx + 0.5) + " 201 " + (z + 1.5)
                + " {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Silent:1b,Rotation:[180f,0f],CustomName:\"Коллектор\",CustomNameVisible:1b,Tags:[\"casino_col\"]}");
        run(server, s.home, "title " + name + " title {text:\"КОЛЛЕКТОРЫ\",color:\"red\"}");
        run(server, s.home, "playsound minecraft:entity.vindicator.celebrate master " + name);
        run(server, s.home, "tellraw " + name + " {text:\"Ты в долговом подвале. Открой телефон и отрабатывай долг.\",color:\"red\"}");
    }

    private static void removeCollectors(MinecraftServer server, State s) {
        run(server, s.home, "kill @e[tag=casino_col,x=" + s.jx + ",y=201,z=" + s.jz + ",distance=..8]");
    }

    private static int limit(State s) { return 500 << s.level; }

    private static String credit(State s, String msg) {
        return "k;" + s.chips + ";" + msg + ";" + s.debt + ";" + s.left + ";" + limit(s) + ";" + (s.level + 1) + ";" + (s.jailed ? 1 : 0);
    }

    private static String loanAction(MinecraftServer server, Player p, State s, String action) {
        switch (action) {
            case "take":
                if (s.debt > 0) return credit(s, "Сначала верни долг");
                s.chips = add(s.chips, limit(s));
                s.debt = limit(s) * 6 / 5;
                s.left = 600;
                return credit(s, "Деньги выданы");
            case "repay":
                if (s.debt <= 0) return credit(s, "Долга нет");
                if (!pay(s, s.debt)) return credit(s, "Не хватает фишек");
                s.debt = 0;
                s.level = Math.min(6, s.level + 1);
                return credit(s, "Лимит повышен!");
            case "work":
                if (!s.jailed || System.currentTimeMillis() - s.worked < 400) return null;
                s.worked = System.currentTimeMillis();
                s.debt = Math.max(0, s.debt - 25);
                if (s.debt > 0) return credit(s, "+25 в счёт долга");
                s.jailed = false;
                removeCollectors(server, s);
                run(server, s.home, "tp " + p.getScoreboardName() + " " + s.hx + " " + s.hy + " " + s.hz);
                return credit(s, "Долг отработан");
            default:
                return credit(s, "-");
        }
    }

    private static void give(Player p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), stack));
    }

    private static final Map<String, Double> PRICES = loadPrices();

    private static Map<String, Double> loadPrices() {
        Map<String, Double> map = new HashMap<>();
        try (var in = Casino.class.getResourceAsStream("/casino_prices.json")) {
            var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            json.getAsJsonObject().entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsDouble()));
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        return map;
    }

    /** Цена одной штуки: по материалам крафта, изношенные вещи дешевле. */
    static int price(ItemStack st) {
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        Double known = PRICES.get(id);
        int full = known != null ? (int) Math.max(1, Math.round(known))
            : basePrice(id.substring(id.indexOf(':') + 1));
        if (st.getMaxDamage() <= 0) return full;
        return Math.max(1, (int) ((long) full * (st.getMaxDamage() - st.getDamageValue()) / st.getMaxDamage()));
    }

    private static int basePrice(String id) {
        String[] gear = {"_sword", "_pickaxe", "_axe", "_shovel", "_hoe", "_helmet", "_chestplate", "_leggings", "_boots", "_spear"};
        int[] count = {2, 3, 3, 1, 2, 5, 8, 7, 4, 1};
        for (int i = 0; i < gear.length; i++) {
            if (!id.endsWith(gear[i])) continue;
            String m = id.substring(0, id.length() - gear[i].length());
            if (m.equals("netherite")) return count[i] * 2000 + 24000;
            int unit = switch (m) {
                case "diamond" -> 2000;
                case "golden" -> 500;
                case "iron", "chainmail" -> 120;
                case "copper" -> 40;
                default -> 20;
            };
            return count[i] * unit;
        }
        return switch (id) {
            case "dragon_egg" -> 100000;
            case "nether_star", "elytra", "heavy_core" -> 40000;
            case "beacon" -> 42000;
            case "mace" -> 44000;
            case "netherite_block" -> 144000;
            case "enchanted_golden_apple" -> 20000;
            case "diamond_block" -> 18000;
            case "netherite_ingot" -> 16000;
            case "trident" -> 14000;
            case "netherite_upgrade_smithing_template", "ancient_debris" -> 12000;
            case "totem_of_undying" -> 10000;
            case "emerald_block" -> 9000;
            case "shulker_box" -> 8200;
            case "enchanting_table" -> 5000;
            case "gold_block" -> 4500;
            case "golden_apple", "shulker_shell", "wither_skeleton_skull" -> 4000;
            case "netherite_scrap" -> 3000;
            case "diamond" -> 2000;
            case "iron_block" -> 1800;
            case "anvil" -> 6200;
            case "emerald", "heart_of_the_sea" -> 1000;
            case "ender_chest", "ghast_tear" -> 800;
            case "gold_ingot", "raw_gold", "ender_eye" -> 500;
            case "ender_pearl", "blaze_rod" -> 300;
            case "iron_ingot", "raw_iron" -> 200;
            case "obsidian", "quartz", "slime_ball" -> 100;
            case "coal", "copper_ingot", "raw_copper", "redstone", "lapis_lazuli", "gunpowder" -> 60;
            default -> 20;
        };
    }

    // икс-рулетка: множители в десятых и их шансы из 10000 (x0.5 два раза подряд не выпадает)
    static final int[] WHEEL = {5, 10, 15, 20, 30, 50, 100, 250, 500, 1000};
    static final int[] WEIGHTS = {2000, 3800, 2500, 1200, 300, 120, 50, 18, 7, 5};

    private static java.util.List<Item> rewards;

    /** Предметы, которые можно выиграть на колесе, от дешёвых к дорогим. */
    static java.util.List<Item> rewards() {
        if (rewards == null) {
            java.util.List<Item> list = new java.util.ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                String id = BuiltInRegistries.ITEM.getKey(item).toString();
                if (item != PHONE && (PRICES.containsKey(id) || basePrice(id.substring(id.indexOf(':') + 1)) > 20)) list.add(item);
            }
            list.sort(java.util.Comparator.comparingInt(i -> price(new ItemStack(i))));
            rewards = list;
        }
        return rewards;
    }

    static double chance(long stake, long reward) { return Math.min(0.95, 0.85 * stake / reward); }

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
        MinecraftServer server = ((ServerPlayer) p).level().getServer();
        if (a[0].equals("take") || a[0].equals("repay") || a[0].equals("work")) return loanAction(server, p, s, a[0]);
        if (a[0].equals("sync") || a[0].equals("info") || s.jailed) return credit(s, "-");
        switch (a[0]) {
            case "sell": {
                int slot = Integer.parseInt(a[1]);
                if (slot < 0 || slot > 35) return null;
                ItemStack st = p.getInventory().getItem(slot);
                if (st.isEmpty() || st.getItem() == PHONE) return "s;" + s.chips + ";Это нельзя сдать";
                long sum = (long) price(st) * st.getCount();
                p.getInventory().setItem(slot, ItemStack.EMPTY);
                s.chips = add(s.chips, sum);
                return "s;" + s.chips + ";+" + sum + " фишек";
            }
            case "up": {
                int slot = Integer.parseInt(a[1]);
                boolean byChips = slot == -2;
                if ((!byChips && (slot < 0 || slot > 35)) || PENDING.containsKey(p.getUUID())) return null;
                ItemStack st = byChips ? ItemStack.EMPTY : p.getInventory().getItem(slot);
                if (!byChips && (st.isEmpty() || st.getItem() == PHONE)) return "s;" + s.chips + ";Это нельзя ставить";
                if (byChips && s.debt > 0) return "s;" + s.chips + ";Сначала верни долг";
                int count = Math.max(1, Math.min(byChips ? Math.max(1, s.chips) : st.getCount(), Integer.parseInt(a[2])));
                if (byChips && count > s.chips) return "s;" + s.chips + ";Не хватает фишек";
                long stake = byChips ? count : (long) price(st) * count;
                for (Item item : rewards()) {
                    if (!BuiltInRegistries.ITEM.getKey(item).toString().equals(a[3])) continue;
                    ItemStack prize = new ItemStack(item);
                    prize.setCount(Math.max(1, Math.min(prize.getMaxStackSize(), Integer.parseInt(a[4]))));
                    long value = (long) price(prize) * prize.getCount();
                    if (value <= stake) return "s;" + s.chips + ";Выбери подороже";
                    double r = RND.nextDouble();
                    boolean win = r < chance(stake, value);
                    if (byChips) s.chips -= count; else st.shrink(count);
                    if (win) PENDING.put(p.getUUID(), new Prize(prize, server.getTickCount() + 74));
                    return "u;" + s.chips + ";" + (win ? 1 : 0) + ";" + (int) (r * 100000);
                }
                return null;
            }
            case "w": {
                int bet = Integer.parseInt(a[1]);
                if (!pay(s, bet)) return "s;" + s.chips + ";Не хватает фишек";
                int i;
                do {
                    int r = RND.nextInt(10000);
                    for (i = 0; r >= WEIGHTS[i]; i++) r -= WEIGHTS[i];
                } while (i == 0 && s.lastLow);
                s.lastLow = i == 0;
                long win = Math.round(bet * WHEEL[i] / 10.0);
                s.chips = add(s.chips, win);
                return "w;" + s.chips + ";Получено " + win + ";" + i;
            }
            case "x": {
                int bet = Integer.parseInt(a[1]);
                double target = Math.max(1, Math.min(1000, Integer.parseInt(a[2]))) / 10.0;
                if (!pay(s, bet)) return "s;" + s.chips + ";Не хватает фишек";
                double roll = 0.97 / (1 - RND.nextDouble());
                if (roll < 1) roll = 0.1 + RND.nextDouble() * 0.9;
                roll = Math.floor(Math.min(100, roll) * 100) / 100;
                // 100x тоже можно выиграть, поэтому на самом верху сравнение включительное
                long win = roll > target || (target >= 100 && roll >= 100) ? Math.round(bet * target) : 0;
                s.chips = add(s.chips, win);
                return "x;" + s.chips + ";" + (win > 0 ? "Выигрыш " + win : "Мимо") + ";" + Math.round(roll * 100);
            }
            case "wd":
                if (s.debt > 0) return "s;" + s.chips + ";Сначала верни долг";
                if (!pay(s, 2000)) return "s;" + s.chips + ";Нужно 2000 фишек";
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
                int n = RND.nextInt(110) == 0 ? 15 : RND.nextInt(15); // 15 золотое x100 // 0 зелёное, нечётные красные, чётные чёрные
                int got = n == 15 ? 3 : n == 0 ? 2 : (n % 2 == 1 ? 0 : 1);
                int win = got == color ? bet * (color == 3 ? 100 : color == 2 ? 14 : 2) : 0;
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
