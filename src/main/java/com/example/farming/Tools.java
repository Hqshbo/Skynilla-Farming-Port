package com.example.farming;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Tool tiers: villager I-X, harvester X-XX, divine XX-XXX, raised by crops harvested. */
public final class Tools {
    private static final int[] FIRST = {1, 10, 20};
    private static final int[] LAST = {10, 20, 30};
    private static final int[] CROPS_NEEDED = {10_000, 75_000, 200_000};
    private static final String KEY = "skf_harvested";

    public record Info(Crop crop, int stage) {}

    public static Info info(ItemStack stack) {
        for (Crop crop : Crop.values()) {
            for (int stage = 0; stage < 3; stage++) {
                if (stack.is(FarmingMod.TOOLS[crop.ordinal()][stage])) return new Info(crop, stage);
            }
        }
        return null;
    }

    public static int harvested(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(KEY, 0);
    }

    public static int tier(ItemStack stack) {
        Info info = info(stack);
        if (info == null) return 0;
        int stage = info.stage();
        long gained = (long) harvested(stack) * (LAST[stage] - FIRST[stage]) / CROPS_NEEDED[stage];
        return (int) Math.min(LAST[stage], FIRST[stage] + gained);
    }

    /** Farming fortune, which equals the crop's own fortune. */
    public static double fortune(ItemStack stack) {
        int tier = tier(stack);
        if (tier == 0) return 0;
        return switch (info(stack).stage()) {
            case 0 -> 10 + (tier - 1) * 40 / 9.0;
            case 1 -> 75 + (tier - 10) * 7.5;
            default -> 200 + (tier - 20) * 15;
        };
    }

    public static String roman(int number) {
        String[] tens = {"", "X", "XX", "XXX"};
        String[] ones = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
        return tens[number / 10] + ones[number % 10];
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }

    /** Adds to the harvest count and rewrites the name and tooltip. */
    public static void add(ItemStack stack, int crops) {
        Info info = info(stack);
        if (info == null) return;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putInt(KEY, (int) Math.min(1_000_000_000L, (long) tag.getIntOr(KEY, 0) + crops));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        refresh(stack);
    }

    public static void refresh(ItemStack stack) {
        Info info = info(stack);
        if (info == null) return;
        int tier = tier(stack);
        ChatFormatting color = info.stage() == 0 ? ChatFormatting.GRAY : info.stage() == 1
                ? ChatFormatting.DARK_PURPLE : ChatFormatting.LIGHT_PURPLE;
        stack.set(DataComponents.CUSTOM_NAME, line(info.crop().toolName(info.stage()) + " " + roman(tier), color));

        String rune = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getStringOr("skynilla_rune", "");
        List<Component> lore = new ArrayList<>();
        int fortune = (int) Math.round(fortune(stack));
        lore.add(line("Farming Fortune: +" + fortune, ChatFormatting.GOLD));
        lore.add(line(info.crop().title + " Fortune: +" + fortune, ChatFormatting.GOLD));
        if (info.stage() == 1) lore.add(line("Divine crop chance: +3%", ChatFormatting.AQUA));
        lore.add(line("Crops harvested: " + harvested(stack) + " / " + CROPS_NEEDED[info.stage()],
                ChatFormatting.GRAY));
        if (tier == LAST[info.stage()] && info.stage() < 2) lore.add(line("Ready to upgrade!", ChatFormatting.GREEN));
        if (!rune.isEmpty()) lore.add(line("Rune: " + rune.replace('_', ' '), ChatFormatting.YELLOW));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        if (tier == 30) {
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(FarmingMod.MOD_ID,
                    info.crop().id + "_winged"));
        }
    }
}
