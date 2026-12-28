package com.example.farming;

import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Recipes that need several items in a slot, or a tool of a certain tier. */
public final class Recipes {
    /** counts is what to take from each slot; extraSlot is an inventory slot also used up, or -1. */
    public record Match(ItemStack result, int[] counts, int extraSlot) {}

    private record Cell(Predicate<ItemStack> test, int count) {}

    private static Cell cell(String id, int count) {
        return new Cell(stack -> stack.is(Harvest.item(id)), count);
    }

    private static Cell kind(String suffix, int count) {
        return new Cell(stack -> {
            String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            return suffix.equals("super") ? name.startsWith("bucket_of_enchanted_")
                    : name.startsWith("enchanted_") && FarmingMod.isEnchantedCrop(stack);
        }, count);
    }

    private static Cell tool(Crop crop, int stage, int tier) {
        return new Cell(stack -> stack.is(FarmingMod.TOOLS[crop.ordinal()][stage]) && Tools.tier(stack) >= tier, 1);
    }

    private static boolean fits(CraftingContainer grid, Cell[] cells) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = grid.getItem(slot);
            if (cells[slot] == null) {
                if (!stack.isEmpty()) return false;
            } else if (!cells[slot].test().test(stack) || stack.getCount() < cells[slot].count()) {
                return false;
            }
        }
        return true;
    }

    private static Match of(ItemStack result, Cell[] cells) {
        int[] counts = new int[9];
        for (int slot = 0; slot < 9; slot++) counts[slot] = cells[slot] == null ? 0 : cells[slot].count();
        return new Match(result, counts, -1);
    }

    /** A new tool that keeps the old one's enchantments and rune. */
    private static ItemStack upgraded(Crop crop, int stage, ItemStack old) {
        ItemStack result = new ItemStack(FarmingMod.TOOLS[crop.ordinal()][stage]);
        if (old != null) {
            result.set(DataComponents.ENCHANTMENTS, old.getEnchantments());
            var data = old.get(DataComponents.CUSTOM_DATA);
            if (data != null) {
                var tag = data.copyTag();
                tag.remove("skf_harvested");
                result.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
            }
        }
        Tools.refresh(result);
        return result;
    }

    private static Cell[] around(Cell middle, Cell other) {
        Cell[] cells = new Cell[9];
        java.util.Arrays.fill(cells, other);
        cells[4] = middle;
        return cells;
    }

    public static Match match(CraftingContainer grid, Player player) {
        if (grid.getWidth() != 3 || grid.getHeight() != 3) return null;
        ItemStack centre = grid.getItem(4);

        for (Crop crop : Crop.values()) {
            Cell top = cell(crop.enchanted, 2);
            Cell stick = cell("minecraft:stick", 1);
            Cell[] basic = {top, top, null, null, stick, null, null, stick, null};
            if (fits(grid, basic)) return of(upgraded(crop, 0, null), basic);

            Cell[] harvester = around(tool(crop, 0, 10), cell(crop.enchanted, 32));
            if (fits(grid, harvester)) return of(upgraded(crop, 1, centre), harvester);

            Cell[] divine = around(tool(crop, 1, 20), cell("skynilla_farming:bucket_of_enchanted_" + crop.id, 3));
            divine[1] = cell(crop.divine, 1);
            if (fits(grid, divine)) return of(upgraded(crop, 2, centre), divine);
        }

        // Enchanted cactus: 15 in each of the first five slots, like the other crops
        Cell cactus = cell("minecraft:cactus", 15);
        Cell[] five = {cactus, cactus, cactus, cactus, cactus, null, null, null, null};
        if (fits(grid, five)) return of(new ItemStack(FarmingMod.ENCHANTED_CACTUS), five);

        for (int piece = 0; piece < 4; piece++) {
            Cell[] harvester = around(cell("skynilla_farming:" + FarmingMod.ARMOR_IDS[0][piece], 1),
                    kind("enchanted", 12));
            if (fits(grid, harvester)) return of(new ItemStack(FarmingMod.ARMOR[1][piece]), harvester);
            Cell[] divine = around(cell("skynilla_farming:" + FarmingMod.ARMOR_IDS[1][piece], 1), kind("super", 10));
            if (fits(grid, divine)) return of(new ItemStack(FarmingMod.ARMOR[2][piece]), divine);
        }

        Cell[] hunter = new Cell[9];
        for (Crop crop : Crop.values()) hunter[crop.ordinal()] = cell(crop.enchanted, 10);
        if (fits(grid, hunter)) return of(new ItemStack(FarmingMod.HEAVENS_HUNTER), hunter);

        // Heaven-Sent Harvester: eight maxed tools in the grid, the Wart one in your inventory
        if (centre.is(FarmingMod.GODGRAIN)) {
            Cell[] heaven = new Cell[9];
            heaven[4] = cell("skynilla_farming:godgrain", 1);
            int slot = 0;
            for (int k = 0; k < 8; k++, slot++) {
                if (slot == 4) slot++;
                heaven[slot] = tool(Crop.values()[k], 2, 30);
            }
            if (!fits(grid, heaven)) return null;
            for (int extra = 0; extra < player.getInventory().getContainerSize(); extra++) {
                ItemStack stack = player.getInventory().getItem(extra);
                if (tool(Crop.WART, 2, 30).test().test(stack)) {
                    return new Match(new ItemStack(FarmingMod.HEAVEN_SENT), of(ItemStack.EMPTY, heaven).counts(), extra);
                }
            }
        }
        return null;
    }
}
