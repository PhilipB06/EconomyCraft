package com.reazip.economycraft.api.v1;

import net.minecraft.network.chat.Component;

final class TranslationFormat {
    private TranslationFormat() {}

    static int argumentCount(String template) {
        int max = 0;
        int sequential = 0;
        int i = 0;
        while (i < template.length()) {
            char c = template.charAt(i);
            if (c != '%') {
                i++;
                continue;
            }
            if (i + 1 >= template.length()) return -1;
            char next = template.charAt(i + 1);
            if (next == '%') {
                i += 2;
                continue;
            }
            if (next == 's') {
                sequential++;
                max = Math.max(max, sequential);
                i += 2;
                continue;
            }
            int j = i + 1;
            while (j < template.length() && Character.isDigit(template.charAt(j))) j++;
            if (j == i + 1 || j - i > 4 || j + 1 >= template.length()
                    || template.charAt(j) != '$' || template.charAt(j + 1) != 's') {
                return -1;
            }
            int index = Integer.parseInt(template.substring(i + 1, j));
            if (index < 1) return -1;
            max = Math.max(max, index);
            i = j + 2;
        }
        return max;
    }

    static boolean isValid(String template) {
        return argumentCount(template) >= 0;
    }

    static String format(String template, Object[] args) {
        StringBuilder out = new StringBuilder(template.length() + 16);
        int sequential = 0;
        int i = 0;
        while (i < template.length()) {
            char c = template.charAt(i);
            if (c != '%' || i + 1 >= template.length()) {
                out.append(c);
                i++;
                continue;
            }
            char next = template.charAt(i + 1);
            if (next == '%') {
                out.append('%');
                i += 2;
                continue;
            }
            if (next == 's') {
                out.append(argument(args, sequential++));
                i += 2;
                continue;
            }
            int j = i + 1;
            while (j < template.length() && Character.isDigit(template.charAt(j))) j++;
            if (j > i + 1 && j - i <= 4 && j + 1 < template.length()
                    && template.charAt(j) == '$' && template.charAt(j + 1) == 's') {
                out.append(argument(args, Integer.parseInt(template.substring(i + 1, j)) - 1));
                i = j + 2;
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static String argument(Object[] args, int index) {
        if (index < 0 || index >= args.length) return "";
        Object arg = args[index];
        if (arg instanceof Component component) return component.getString();
        return String.valueOf(arg);
    }
}
