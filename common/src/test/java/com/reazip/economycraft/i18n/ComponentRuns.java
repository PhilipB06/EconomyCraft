package com.reazip.economycraft.i18n;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class ComponentRuns {
    private ComponentRuns() {}

    private static final Style UNSET = Style.EMPTY;
    private static final Style ALL_SET = Style.EMPTY
            .withColor(ChatFormatting.DARK_PURPLE)
            .withBold(true)
            .withItalic(true)
            .withUnderlined(true)
            .withStrikethrough(true)
            .withObfuscated(true);

    record Run(String text, String color, boolean bold, boolean italic, boolean underlined,
               boolean strikethrough, boolean obfuscated, String click) {}

    static List<Run> flatten(Component component, Style base) {
        List<Run> runs = new ArrayList<>();
        component.visit((style, text) -> {
            if (text.isEmpty()) return Optional.empty();
            Run run = new Run(text,
                    style.getColor() == null ? "none" : style.getColor().serialize(),
                    style.isBold(), style.isItalic(), style.isUnderlined(),
                    style.isStrikethrough(), style.isObfuscated(),
                    String.valueOf(style.getClickEvent()));
            if (!runs.isEmpty()) {
                Run last = runs.get(runs.size() - 1);
                Run merged = new Run(last.text() + text, run.color(), run.bold(), run.italic(), run.underlined(),
                        run.strikethrough(), run.obfuscated(), run.click());
                if (new Run(text, last.color(), last.bold(), last.italic(), last.underlined(),
                        last.strikethrough(), last.obfuscated(), last.click()).equals(run)) {
                    runs.set(runs.size() - 1, merged);
                    return Optional.empty();
                }
            }
            runs.add(run);
            return Optional.empty();
        }, base);
        return runs;
    }

    static String describe(Component component) {
        return "unset-base=" + flatten(component, UNSET) + "\nall-set-base=" + flatten(component, ALL_SET);
    }

    static boolean identical(Component a, Component b) {
        return flatten(a, UNSET).equals(flatten(b, UNSET)) && flatten(a, ALL_SET).equals(flatten(b, ALL_SET));
    }
}
