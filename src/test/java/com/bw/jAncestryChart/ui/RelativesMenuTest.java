package com.bw.jAncestryChart.ui;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.Person;
import org.junit.jupiter.api.Test;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelativesMenuTest {

    private static final FamilyTree TREE = TestData.families("F1: I1 + I2 > I3 I4", "F3: I3 + I7 > I8");

    private static Person p(String id) {
        return TREE.person(id).orElseThrow();
    }

    private static List<JMenuItem> items(JPopupMenu menu) {
        return Arrays.stream(menu.getComponents()).filter(JMenuItem.class::isInstance).map(JMenuItem.class::cast)
                .toList();
    }

    private static List<String> texts(JPopupMenu menu) {
        return items(menu).stream().map(i -> i.getText().strip()).toList();
    }

    @Test
    void listsTheRelativesBySection() {
        JPopupMenu menu = RelativesMenu.create(p("I3"), p("I1"), x -> { });
        List<String> texts = texts(menu);
        assertEquals("Show chart of " + p("I3").fullName(), texts.get(0));
        assertTrue(texts.indexOf("Parents") < texts.indexOf("Partners"));
        assertTrue(texts.indexOf("Partners") < texts.indexOf("Children"));
        assertTrue(texts.indexOf("Children") < texts.indexOf("Siblings"));
        for (String id : List.of("I1", "I2", "I7", "I8", "I4")) {
            assertTrue(texts.stream().anyMatch(t -> t.startsWith(p(id).fullName())), id + " listed");
        }
        assertFalse(items(menu).get(texts.indexOf("Parents")).isEnabled(), "captions cannot be chosen");
    }

    @Test
    void choosingAnEntryShowsThatPerson() {
        List<Person> chosen = new ArrayList<>();
        JPopupMenu menu = RelativesMenu.create(p("I3"), p("I1"), chosen::add);
        JMenuItem child = items(menu).stream().filter(i -> i.getText().strip().startsWith(p("I8").fullName()))
                .findFirst().orElseThrow();
        child.doClick();
        items(menu).get(0).doClick();
        assertEquals(List.of(p("I8"), p("I3")), chosen);
    }

    @Test
    void theRootPersonIsOnlyNamed() {
        JPopupMenu menu = RelativesMenu.create(p("I1"), p("I1"), x -> { });
        JMenuItem first = items(menu).get(0);
        assertEquals(p("I1").fullName(), first.getText());
        assertFalse(first.isEnabled(), "already the person the chart is about");
    }

    @Test
    void someoneWithoutRelatives() {
        // I1 is a spouse in a family without a known partner and without children: no relatives at all
        FamilyTree lonely = TestData.families("F1: I1 + -", "F2: I2 + I3 > I4");
        Person alone = lonely.person("I1").orElseThrow();
        JPopupMenu menu = RelativesMenu.create(alone, lonely.person("I4").orElseThrow(), x -> { });
        assertEquals(List.of("Show chart of " + alone.fullName(), "No relatives known"), texts(menu));
        assertFalse(items(menu).get(1).isEnabled());
    }

    @Test
    void labelShowsTheLifeSpan() {
        Person person = p("I1");
        String label = RelativesMenu.label(person).strip();
        assertTrue(label.startsWith(person.fullName()));
        if (!person.lifeSpan().isEmpty()) {
            assertTrue(label.endsWith("(" + person.lifeSpan() + ")"), label);
        }
    }
}
