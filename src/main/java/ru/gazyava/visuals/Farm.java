package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Автоферма: ломает выросшие картошку, морковь, пшеницу, свёклу и адский нарост рядом и сразу сажает ту же культуру заново.
 * Семена берутся с панели быстрого доступа.
 */
public final class Farm {
    private Farm() {}

    private static int cooldown;
    /** Что собрали последним: то и сажаем, чтобы грядки не перемешивались. */
    private static Item lastSeed;

    private static Item seedFor(BlockState s) {
        if (s.is(Blocks.POTATOES)) return Items.POTATO;
        if (s.is(Blocks.CARROTS)) return Items.CARROT;
        if (s.is(Blocks.WHEAT)) return Items.WHEAT_SEEDS;
        if (s.is(Blocks.BEETROOTS)) return Items.BEETROOT_SEEDS;
        if (s.is(Blocks.NETHER_WART)) return Items.NETHER_WART;
        return null;
    }

    private static boolean ripe(BlockState s) {
        if (s.is(Blocks.POTATOES) || s.is(Blocks.CARROTS) || s.is(Blocks.WHEAT)) return s.getValue(BlockStateProperties.AGE_7) >= 7;
        if (s.is(Blocks.BEETROOTS) || s.is(Blocks.NETHER_WART)) return s.getValue(BlockStateProperties.AGE_3) >= 3;
        return false;
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !Module.AUTO_FARM.enabled || Compat.screen(mc) != null
            || Movement.eating()) return;
        if (cooldown-- > 0) return;
        double reach = Math.min(4.2, p.blockInteractionRange() - 0.4);
        int r = (int) Math.ceil(reach);
        BlockPos base = p.blockPosition();
        Vec3 eye = p.getEyePosition();
        BlockPos harvest = null, plant = null;
        double bestH = 1e9, bestP = 1e9;
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -2; dy <= 2; dy++)
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos pos = base.offset(dx, dy, dz);
                    double d = eye.distanceToSqr(Vec3.atCenterOf(pos));
                    if (d > reach * reach) continue;
                    BlockState s = mc.level.getBlockState(pos);
                    if (ripe(s)) {
                        if (d < bestH) {
                            bestH = d;
                            harvest = pos;
                        }
                    } else if (s.isAir() && d < bestP) {
                        BlockState below = mc.level.getBlockState(pos.below());
                        boolean sand = below.is(Blocks.SOUL_SAND);
                        if ((sand || below.is(Blocks.FARMLAND)) && seedSlot(p, sand) >= 0) {
                            bestP = d;
                            plant = pos;
                        }
                    }
                }
        if (harvest != null) {
            Item seed = seedFor(mc.level.getBlockState(harvest));
            if (seed != null) lastSeed = seed;
            mc.gameMode.startDestroyBlock(harvest, Direction.UP);
            p.swing(InteractionHand.MAIN_HAND);
            cooldown = 2;
        } else if (plant != null) {
            BlockPos soil = plant.below();
            int slot = seedSlot(p, mc.level.getBlockState(soil).is(Blocks.SOUL_SAND));
            if (slot < 0) return;
            int prev = p.getInventory().getSelectedSlot();
            p.getInventory().setSelectedSlot(slot);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(soil).add(0, 0.5, 0), Direction.UP, soil, false));
            p.swing(InteractionHand.MAIN_HAND);
            p.getInventory().setSelectedSlot(prev);
            cooldown = 2;
        }
    }

    /** Слот с семенами: на песке души только нарост, на грядке сначала то, что собрали последним. */
    private static int seedSlot(Player p, boolean soulSand) {
        if (soulSand) return hotbarSlot(p, Items.NETHER_WART);
        Item[] order = {lastSeed, Items.POTATO, Items.CARROT, Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS};
        for (Item item : order) {
            if (item == null || item == Items.NETHER_WART) continue;
            int slot = hotbarSlot(p, item);
            if (slot >= 0) return slot;
        }
        return -1;
    }

    private static int hotbarSlot(Player p, Item item) {
        for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(item)) return i;
        return -1;
    }
}
