package de.candycraft.lootdrops;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.ArrayList;
import java.util.List;

/** Loot je Uhrzeit nach dem Plan. */
final class LootTable {

    private LootTable() {}

    static List<ItemStack> forHour(int hour) {
        List<ItemStack> l = new ArrayList<>();
        switch (hour) {
            case 10 -> {
                l.add(book(Enchantment.EFFICIENCY, 4));
                l.add(new ItemStack(Material.DIAMOND_PICKAXE));
                add(l, Material.GOLDEN_APPLE, 2);
                add(l, Material.EXPERIENCE_BOTTLE, 32);
                add(l, Material.DIAMOND, 5);
                add(l, Material.COOKED_BEEF, 32);
            }
            case 11 -> {
                add(l, Material.COOKED_BEEF, 64);
                add(l, Material.BREAD, 64);
                add(l, Material.EXPERIENCE_BOTTLE, 8);
            }
            case 12 -> {
                l.add(new ItemStack(Material.DIAMOND_AXE));
                add(l, Material.IRON_INGOT, 32);
                add(l, Material.EXPERIENCE_BOTTLE, 16);
            }
            case 13 -> {
                l.add(book(Enchantment.FORTUNE, 3));
                add(l, Material.DIAMOND, 4);
                l.add(new ItemStack(Material.SHIELD));
                add(l, Material.GOLDEN_APPLE, 1);
            }
            case 14 -> {
                l.add(new ItemStack(Material.BOW));
                add(l, Material.ARROW, 32);
                add(l, Material.EXPERIENCE_BOTTLE, 24);
                add(l, Material.COOKED_BEEF, 32);
            }
            case 15 -> {
                l.add(book(Enchantment.PROTECTION, 3));
                add(l, Material.DIAMOND, 8);
                add(l, Material.GOLDEN_APPLE, 2);
                add(l, Material.LAVA_BUCKET, 1);
            }
            case 16 -> {
                l.add(new ItemStack(Material.DIAMOND_PICKAXE));
                l.add(new ItemStack(Material.DIAMOND_AXE));
                add(l, Material.EXPERIENCE_BOTTLE, 32);
                add(l, Material.DIAMOND, 6);
            }
            case 17 -> {
                l.add(book(Enchantment.UNBREAKING, 3));
                add(l, Material.DIAMOND, 10);
                add(l, Material.GOLDEN_APPLE, 2);
                l.add(new ItemStack(Material.BOW));
                add(l, Material.ARROW, 32);
            }
            case 18 -> {
                l.add(new ItemStack(Material.DIAMOND_SWORD));
                l.add(book(Enchantment.SHARPNESS, 3));
                add(l, Material.EXPERIENCE_BOTTLE, 48);
                add(l, Material.DIAMOND, 10);
            }
            case 19 -> {
                l.add(book(Enchantment.SHARPNESS, 4));
                add(l, Material.DIAMOND, 14);
                add(l, Material.GOLDEN_APPLE, 3);
                l.add(new ItemStack(Material.SHIELD));
            }
            case 20 -> {
                l.add(new ItemStack(Material.IRON_PICKAXE));
                l.add(new ItemStack(Material.IRON_AXE));
                add(l, Material.EXPERIENCE_BOTTLE, 32);
                add(l, Material.COOKED_BEEF, 64);
                add(l, Material.GOLDEN_APPLE, 1);
            }
            case 21 -> {
                l.add(book(Enchantment.LOOTING, 3));
                add(l, Material.DIAMOND, 16);
                add(l, Material.GOLDEN_APPLE, 3);
                l.add(new ItemStack(Material.BOW));
                add(l, Material.EXPERIENCE_BOTTLE, 64);
            }
            case 22 -> {
                l.add(book(Enchantment.MENDING, 1));
                l.add(book(Enchantment.PROTECTION, 4));
                add(l, Material.DIAMOND, 20);
                ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
                sword.addEnchantment(Enchantment.SHARPNESS, 4);
                l.add(sword);
                l.add(new ItemStack(Material.DIAMOND_PICKAXE));
                add(l, Material.GOLDEN_APPLE, 5);
                add(l, Material.EXPERIENCE_BOTTLE, 64);
                ItemStack bow = new ItemStack(Material.BOW);
                bow.addEnchantment(Enchantment.POWER, 3);
                l.add(bow);
                l.add(new ItemStack(Material.SHIELD));
            }
            default -> add(l, Material.GOLDEN_APPLE, 1);
        }
        return l;
    }

    private static ItemStack book(Enchantment ench, int level) {
        ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) it.getItemMeta();
        meta.addStoredEnchant(ench, level, true);
        it.setItemMeta(meta);
        return it;
    }

    private static void add(List<ItemStack> list, Material m, int amount) {
        while (amount > 0) {
            int n = Math.min(amount, m.getMaxStackSize());
            list.add(new ItemStack(m, n));
            amount -= n;
        }
    }
}
