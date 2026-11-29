package com.bw.jAncestryChart.model;

import com.bw.jAncestryChart.TestData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A person removed from the tree (only in the program, not from the file). */
class FamilyTreeWithoutTest {

    // I1 and I2 with the children I3 and I4; I3 married to I7 without children; I4 married to I9 with child I10
    private static FamilyTree tree() {
        return TestData.families("F1: I1 + I2 > I3 I4", "F2: I3 + I7 >", "F3: I4 + I9 > I10");
    }

    private static List<String> ids(List<Person> people) {
        return people.stream().map(Person::id).toList();
    }

    @Test
    void thePersonIsGoneAndTheirFamiliesLoseThem() {
        FamilyTree tree = tree();
        FamilyTree smaller = tree.without(tree.person("I4").orElseThrow());
        assertTrue(smaller.person("I4").isEmpty());
        assertEquals(tree.persons().size() - 1, smaller.persons().size());
        // the parents keep their other child
        assertEquals(List.of("I3"), ids(smaller.person("I1").orElseThrow().children()));
        // the marriage with a child stays, with one partner left
        Person child = smaller.person("I10").orElseThrow();
        assertEquals(List.of("I9"), ids(child.parents()));
        assertEquals(List.of("I10"), ids(smaller.person("I9").orElseThrow().children()));
        // the sibling has no sibling left
        assertTrue(smaller.person("I3").orElseThrow().parents().stream().allMatch(p -> p.children().size() == 1));
    }

    @Test
    void aMarriageToThePersonWithoutChildrenIsGone() {
        FamilyTree tree = tree();
        FamilyTree smaller = tree.without(tree.person("I3").orElseThrow());
        Person widow = smaller.person("I7").orElseThrow();
        assertTrue(widow.familiesAsSpouse().isEmpty(), "no marriage to nobody");
        assertTrue(widow.partners().isEmpty());
        assertEquals(tree.families().size() - 1, smaller.families().size());
    }

    @Test
    void theTreeItCameFromStaysAsItWas() {
        FamilyTree tree = tree();
        Person i1 = tree.person("I1").orElseThrow();
        FamilyTree smaller = tree.without(tree.person("I4").orElseThrow());
        assertEquals(List.of("I3", "I4"), ids(i1.children()), "the old people keep their families");
        assertTrue(tree.person("I4").isPresent());
        assertNotSame(i1, smaller.person("I1").orElseThrow(), "the new tree has people of its own");
        // the rest in the same order, with the same names
        List<String> before = tree.persons().stream().map(Person::id).filter(id -> !id.equals("I4")).toList();
        assertEquals(before, smaller.persons().stream().map(Person::id).toList());
        assertEquals(i1.fullName(), smaller.person("I1").orElseThrow().fullName());
    }

    @Test
    void someoneNotInTheTreeChangesNothing() {
        FamilyTree tree = tree();
        FamilyTree other = TestData.families("F1: I1 + I2 > I3");
        FamilyTree same = tree.without(other.person("I3").orElseThrow());
        assertEquals(tree.persons().size(), same.persons().size());
        assertFalse(same.person("I3").orElseThrow().parents().isEmpty());
        assertNull(same.person("I1").orElseThrow().father());
    }
}
