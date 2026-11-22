package com.reazip.economycraft.api.v1;

final class PluralRules {
    static final String ONE = "one";
    static final String FEW = "few";
    static final String MANY = "many";
    static final String OTHER = "other";

    private PluralRules() {}

    static String category(String language, long count) {
        long n = Math.abs(count);
        int split = language.indexOf('_');
        String base = split < 0 ? language : language.substring(0, split);
        return switch (base) {
            case "zh", "lzh", "ja", "ko", "vi", "th", "id", "ms", "lo" -> OTHER;
            case "fr" -> n <= 1 ? ONE : OTHER;
            case "pt" -> language.equals("pt_pt") ? (n == 1 ? ONE : OTHER) : (n <= 1 ? ONE : OTHER);
            case "ru", "uk", "be", "rpr" -> eastSlavic(n);
            case "pl", "szl" -> polish(n);
            case "cs", "sk" -> n == 1 ? ONE : (n >= 2 && n <= 4 ? FEW : OTHER);
            default -> n == 1 ? ONE : OTHER;
        };
    }

    private static String eastSlavic(long n) {
        long mod10 = n % 10;
        long mod100 = n % 100;
        if (mod10 == 1 && mod100 != 11) return ONE;
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return FEW;
        return MANY;
    }

    private static String polish(long n) {
        if (n == 1) return ONE;
        long mod10 = n % 10;
        long mod100 = n % 100;
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return FEW;
        return MANY;
    }
}
