package com.pixy.bot;

import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Pure Java: makes a NEW unique, number-free, valid Minecraft name by joining two identity names (KaizenVex, NyxOrion...)
 * once all 50 identities are in use, so a mass spawn never produces a duplicate.
 */
public final class NameForge {
    private NameForge() { }

    /** @return an unused name (3-16 chars, letters only as in the bases) or null if every combination is taken */
    public static String make(List<String> bases, Predicate<String> free, Random rnd) {
        int n = bases.size();
        if (n < 2) return null;
        for (int i = 0; i < 300; i++) {
            String s = join(bases.get(rnd.nextInt(n)), bases.get(rnd.nextInt(n)));
            if (s != null && free.test(s)) return s;
        }
        for (int i = 0; i < n; i++)                                     // exhaustive fallback
            for (int j = 0; j < n; j++) {
                String s = join(bases.get(i), bases.get(j));
                if (s != null && free.test(s)) return s;
            }
        return null;
    }

    private static String join(String a, String b) {
        if (a.equalsIgnoreCase(b)) return null;
        if (a.length() + b.length() > 16) { a = a.substring(0, Math.min(a.length(), 8)); b = b.substring(0, Math.min(b.length(), 8)); }
        return a + b;
    }
}
