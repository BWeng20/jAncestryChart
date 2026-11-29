package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.model.Relatives;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.Font;
import java.util.List;
import java.util.function.Consumer;

/**
 * The menu of a person's box (right click): the person's direct relatives &ndash; parents, partners,
 * children and siblings &ndash; to jump to. Choosing one makes that person the one the chart is about. Last, the
 * person's picture can be moved and scaled in its oval, and the person removed from the charts (not from the file).
 */
final class RelativesMenu {

    private RelativesMenu() {
    }

    /**
     * @param person the person whose box was clicked
     * @param root   the person the chart is about now
     * @param choose called with the person chosen
     */
    static JPopupMenu create(Person person, Person root, Consumer<Person> choose) {
        return create(person, root, choose, null);
    }

    /** As above; {@code delete} (if not {@code null}) is called with the person to remove from the charts. */
    static JPopupMenu create(Person person, Person root, Consumer<Person> choose, Consumer<Person> delete) {
        return create(person, root, choose, delete, null);
    }

    /**
     * As above; {@code picture} (if not {@code null}) is called with the person whose picture is to be moved and
     * scaled in its oval.
     */
    static JPopupMenu create(Person person, Person root, Consumer<Person> choose, Consumer<Person> delete,
                             Consumer<Person> picture) {
        return create(person, root, choose, delete, picture, null);
    }

    /**
     * As above; {@code spacing} (if not {@code null}) is called with the person whose box is to get distances of its
     * own.
     */
    static JPopupMenu create(Person person, Person root, Consumer<Person> choose, Consumer<Person> delete,
                             Consumer<Person> picture, Consumer<Person> spacing) {
        JPopupMenu menu = new JPopupMenu();
        if (person != root) {
            JMenuItem self = item(tr("relatives.showChart", person.fullName()), person, choose);
            self.setFont(self.getFont().deriveFont(Font.BOLD));
            menu.add(self);
        } else {
            JMenuItem self = new JMenuItem(person.fullName());
            self.setFont(self.getFont().deriveFont(Font.BOLD));
            self.setEnabled(false);
            menu.add(self);
        }
        Relatives relatives = Relatives.of(person);
        section(menu, tr("relatives.parents"), relatives.parents(), root, choose);
        section(menu, tr("relatives.partners"), relatives.partners(), root, choose);
        section(menu, tr("relatives.children"), relatives.children(), root, choose);
        section(menu, tr("relatives.siblings"), relatives.siblings(), root, choose);
        if (relatives.isEmpty()) {
            menu.addSeparator();
            JMenuItem none = new JMenuItem(tr("relatives.none"));
            none.setEnabled(false);
            menu.add(none);
        }
        if (picture != null || spacing != null || delete != null) {
            menu.addSeparator();
        }
        if (picture != null) {
            JMenuItem adjust = new JMenuItem(tr("relatives.portrait"));
            adjust.setToolTipText(tr("relatives.portrait.tip"));
            adjust.addActionListener(e -> picture.accept(person));
            menu.add(adjust);
        }
        if (spacing != null) {
            JMenuItem distances = new JMenuItem(tr("relatives.spacing"));
            distances.setToolTipText(tr("relatives.spacing.tip"));
            distances.addActionListener(e -> spacing.accept(person));
            menu.add(distances);
        }
        if (delete != null) {
            JMenuItem remove = new JMenuItem(tr("relatives.delete", person.fullName()));
            remove.setToolTipText(tr("relatives.delete.tip"));
            remove.addActionListener(e -> delete.accept(person));
            menu.add(remove);
        }
        return menu;
    }

    /** A caption and one entry per person (nothing if there is nobody). */
    private static void section(JPopupMenu menu, String caption, List<Person> people, Person root,
                                Consumer<Person> choose) {
        if (people.isEmpty()) {
            return;
        }
        menu.addSeparator();
        JMenuItem title = new JMenuItem(caption);
        title.setEnabled(false);
        menu.add(title);
        for (Person p : people) {
            JMenuItem entry = item(label(p), p, choose);
            if (p == root) {
                entry.setToolTipText(tr("relatives.isRoot"));
            }
            menu.add(entry);
        }
    }

    private static JMenuItem item(String text, Person person, Consumer<Person> choose) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(e -> choose.accept(person));
        return item;
    }

    /** The name with the life span, e.g. {@code Rolf Paul Wengenroth (* 1937)}. */
    static String label(Person p) {
        String span = p.lifeSpan();
        return "    " + p.fullName() + (span.isEmpty() ? "" : "  (" + span + ")");
    }
}
