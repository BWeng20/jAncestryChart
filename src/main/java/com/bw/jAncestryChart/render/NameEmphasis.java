package com.bw.jAncestryChart.render;

import static com.bw.jAncestryChart.I18n.tr;

import java.util.Locale;

/** Which part of a person's name a box shows large and bold; the other part is shown small. */
public enum NameEmphasis {
    /** The surname: the family lines stand out (the usual way for research into ancestors). */
    SURNAME,
    /** The given names: the people stand out, as the family calls them. */
    GIVEN;

    public static NameEmphasis parse(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        for (NameEmphasis e : values()) {
            if (!t.isEmpty() && e.name().toLowerCase(Locale.ROOT).startsWith(t)) {
                return e;
            }
        }
        throw new IllegalArgumentException(tr("cli.unknownEmphasis", text));
    }

    @Override
    public String toString() {
        return tr("emphasis." + name());
    }
}
