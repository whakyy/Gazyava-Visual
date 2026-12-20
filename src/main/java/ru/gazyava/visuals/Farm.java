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

/** Автоферма: ломает выросшие картошку и морковь рядом и сразу сажает заново. Предметы из руки берутся с панели быстрого доступа. */
public final class Farm {
    private Farm() {}

    private static int cooldown;

    private static boolean isCrop(BlockState s) {
        return s.is(Blocks.POTATOES) || s.is(Blocks.CARROTS);
    }

    private static boolean ripe(BlockState s) {
        return isCrop(s) && s.getValue(BlockStateProperties.AGE_7) >= 7;
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !Module.AUTO_FARM.enabled || Compat.screen(mc) != null) return;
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
                    if (ripe(s) && d < bestH) {
                        bestH = d;
                        harvest = pos;
                    } else if (s.isAir() && d < bestP && mc.level.getBlockState(pos.below()).is(Blocks.FARMLAND)) {
                        bestP = d;
                        plant = pos;
                    }
                }
        if (harvest != null) {
            mc.gameMode.startDestroyBlock(harvest, Direction.UP);
            cooldown = 2;
        } else if (plant != null) {
            int slot = hotbarSlot(p, Items.POTATO);
            if (slot < 0) slot = hotbarSlot(p, Items.CARROT);
            if (slot < 0) return;
            int prev = p.getInventory().getSelectedSlot();
            p.getInventory().setSelectedSlot(slot);
            BlockPos soil = plant.below();
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(soil).add(0, 0.5, 0), Direction.UP, soil, false));
            p.getInventory().setSelectedSlot(prev);
            cooldown = 2;
        }
    }

    private static int hotbarSlot(Player p, Item item) {
        for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(item)) return i;
        return -1;
    }
}
