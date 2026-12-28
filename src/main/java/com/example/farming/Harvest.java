package com.example.farming;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Farming Fortune, divine crop chances and the area harvest. */
public final class Harvest {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET};

    private record Pending(ServerLevel level, ServerPlayer player, BlockPos pos, String crop) {}

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Set<BlockPos> GROWN = new HashSet<>();
    private static boolean areaRunning;

    private static String name(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    /** True if breaking this block is a real harvest of the named crop. */
    private static boolean harvestable(ServerLevel level, BlockPos pos, BlockState state) {
        String block = name(state);
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        if (state.getBlock() instanceof CocoaBlock) return state.getValue(CocoaBlock.AGE) == 2;
        if (state.getBlock() instanceof NetherWartBlock) return state.getValue(NetherWartBlock.AGE) == 3;
        if (block.equals("melon") || block.equals("pumpkin")) { // only ones a stem grew
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (name(level.getBlockState(pos.relative(side))).equals("attached_" + block + "_stem")) return true;
            }
            return false;
        }
        if (block.equals("sugar_cane") || block.equals("cactus")) { // the planted block itself doesn't count
            return name(level.getBlockState(pos.below())).equals(block);
        }
        return false;
    }

    public static double fortune(Player player, String crop) {
        double general = 0;
        double specific = 0;
        ItemStack held = player.getMainHandItem();
        Tools.Info tool = Tools.info(held);
        if (tool != null) {
            double value = Tools.fortune(held);
            general += value;
            if (tool.crop().block.equals(crop)) specific += value;
        }
        if (held.is(FarmingMod.HEAVEN_SENT)) {
            general += 350 + 75;
            specific += 350 + 50;
        }
        for (var entry : held.getEnchantments().entrySet()) {
            if (entry.getKey().is(FarmingMod.HARVESTING)) {
                general += new int[] {33, 66, 100, 150}[Math.min(4, entry.getIntValue()) - 1];
            }
        }
        for (EquipmentSlot slot : ARMOR) general += FarmingMod.armorFortune(player.getItemBySlot(slot));
        if (carries(player, FarmingMod.VEGETABLE_BRACELET)) general += 10 + Tools.tier(held);
        return general + specific;
    }

    private static boolean carries(Player player, Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return true;
        }
        return false;
    }

    /** Chance, from 0 to 1, of a divine crop on one harvest. */
    private static double divineChance(Player player) {
        double percent = 0.001; // 1 in 100,000
        ItemStack held = player.getMainHandItem();
        Tools.Info tool = Tools.info(held);
        if (tool != null && tool.stage() == 1) percent += 3;
        if (held.is(FarmingMod.HEAVEN_SENT)) percent += 3 + 25;
        for (var entry : held.getEnchantments().entrySet()) {
            if (entry.getKey().is(FarmingMod.BLESSING)) {
                int level = entry.getIntValue();
                percent += level >= 10 ? 100 : level >= 2 ? 3 : 1;
            }
        }
        for (EquipmentSlot slot : ARMOR) {
            if (FarmingMod.armorStage(player.getItemBySlot(slot)) == 1) percent += 2.5;
        }
        if (carries(player, FarmingMod.HEAVENS_HUNTER)) percent += 2;
        return percent / 100;
    }

    private static String divineFor(String block) {
        if (block.equals("beetroots")) return "hyperion:divine_beetroot";
        Crop crop = Crop.ofBlock(block);
        return crop == null ? null : crop.divine;
    }

    private static String produceFor(String block) {
        if (block.equals("beetroots")) return "minecraft:beetroot";
        Crop crop = Crop.ofBlock(block);
        return crop == null ? null : crop.produce;
    }

    private static int multiplied(ServerLevel level, int count, double fortune) {
        double total = count * (1 + fortune / 100);
        int whole = (int) total;
        return level.getRandom().nextDouble() < total - whole ? whole + 1 : whole;
    }

    private static void drop(ServerLevel level, BlockPos pos, Item item, int count) {
        while (count > 0) {
            int size = Math.min(count, 64);
            Block.popResource(level, pos, new ItemStack(item, size));
            count -= size;
        }
    }

    public static void initialize() {
        // Matching tools break their crop in one hit
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            String block = name(level.getBlockState(pos));
            Tools.Info tool = Tools.info(player.getItemInHand(hand));
            boolean heaven = player.getItemInHand(hand).is(FarmingMod.HEAVEN_SENT) && produceFor(block) != null;
            if (player.isSpectator() || !heaven && (tool == null || !tool.crop().block.equals(block))) {
                return InteractionResult.PASS;
            }
            if (player instanceof ServerPlayer server) server.gameMode.destroyBlock(pos);
            return InteractionResult.SUCCESS;
        });

        // Checked before the block goes, while stems and stalks are still as they were
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel server && harvestable(server, pos, state)) GROWN.add(pos.immutable());
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer user)) return;
            String block = name(state);
            boolean grown = GROWN.remove(pos);
            if (user.isCreative() || produceFor(block) == null) return;

            // Cane and cactus above also fall: harvest them here so fortune counts for them
            if (block.equals("sugar_cane") || block.equals("cactus")) {
                int above = 0;
                BlockPos up = pos.above();
                while (name(server.getBlockState(up)).equals(block)) {
                    above++;
                    up = up.above();
                }
                for (int k = above - 1; k >= 0; k--) server.destroyBlock(pos.above(k + 1), false);
                if (above > 0) {
                    int total = multiplied(server, above, fortune(user, block));
                    drop(server, pos, item(produceFor(block)), total);
                    Tools.add(user.getMainHandItem(), total);
                }
            }
            if (grown) PENDING.add(new Pending(server, user, pos.immutable(), block));

            // Plentiful Harvest: the rest of a 2x2 square
            if (grown && !areaRunning && user.getMainHandItem().is(FarmingMod.HEAVEN_SENT)) {
                areaRunning = true;
                Direction ahead = user.getDirection();
                Direction side = ahead.getClockWise();
                for (BlockPos other : new BlockPos[] {pos.relative(ahead), pos.relative(side),
                        pos.relative(ahead).relative(side)}) {
                    if (harvestable(server, other, server.getBlockState(other))) user.gameMode.destroyBlock(other);
                }
                areaRunning = false;
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(minecraftServer -> {
            Set<ItemEntity> done = new HashSet<>();
            for (Pending each : PENDING) finish(each, done);
            PENDING.clear();
            GROWN.clear();
        });
    }

    private static void finish(Pending harvest, Set<ItemEntity> done) {
        ServerLevel level = harvest.level();
        ServerPlayer player = harvest.player();
        Item produce = item(produceFor(harvest.crop()));
        double fortune = fortune(player, harvest.crop());
        int gained = 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(harvest.pos()).inflate(0.5), e -> e.tickCount <= 2 && e.getItem().is(produce))) {
            if (!done.add(entity)) continue;
            int count = multiplied(level, entity.getItem().getCount(), fortune);
            gained += count;
            ItemStack stack = entity.getItem().copy();
            stack.setCount(Math.min(count, stack.getMaxStackSize()));
            entity.setItem(stack);
            if (count > stack.getCount()) drop(level, harvest.pos(), produce, count - stack.getCount());
        }
        Tools.Info tool = Tools.info(player.getMainHandItem());
        if (tool != null && tool.crop().block.equals(harvest.crop())) Tools.add(player.getMainHandItem(), gained);

        String divine = divineFor(harvest.crop());
        if (divine != null && level.getRandom().nextDouble() < divineChance(player)) {
            Block.popResource(level, harvest.pos(), new ItemStack(item(divine)));
        }
    }
}
