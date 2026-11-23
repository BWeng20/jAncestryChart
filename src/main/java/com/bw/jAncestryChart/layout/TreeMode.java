package com.bw.jAncestryChart.layout;

import static com.bw.jAncestryChart.I18n.tr;

import java.util.Locale;

/** Which relatives of the root person the chart shows. */
public enum TreeMode {
    /** Parents, grandparents, ... in rows above the root person. */
    ANCESTORS,
    /** Children, grandchildren, ... in rows above the root person. */
    DESCENDANTS;

    public static TreeMode parse(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.startsWith("anc")) {
            return ANCESTORS;
        }
        if (t.startsWith("desc")) {
            return DESCENDANTS;
        }
        throw new IllegalArgumentException(tr("cli.unknownMode", text));
    }

    @Override
    public String toString() {
        return tr("mode." + name());
    }
}
