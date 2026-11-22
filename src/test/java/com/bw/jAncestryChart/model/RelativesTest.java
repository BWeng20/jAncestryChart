package com.bw.jAncestryChart.model;

import com.bw.jAncestryChart.TestData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelativesTest {

    // I1 and I2 have I3 and I4; I1 has I6 with I5 as well; I3 and I7 have I8
    private static final FamilyTree TREE = TestData.families("F1: I1 + I2 > I3 I4", "F2: I1 + I5 > I6",
            "F3: I3 + I7 > I8");

    private static Person p(String id) {
        return TREE.person(id).orElseThrow();
    }

    private static List<String> ids(List<Person> people) {
        return people.stream().map(Person::id).toList();
    }

    @Test
    void parentsPartnersChildrenAndSiblings() {
        Relatives r = Relatives.of(p("I3"));
        assertEquals(List.of("I1", "I2"), ids(r.parents()));
        assertEquals(List.of("I7"), ids(r.partners()));
        assertEquals(List.of("I8"), ids(r.children()));
        assertEquals(List.of("I4", "I6"), ids(r.siblings()), "full sibling first, then the half-sibling");
        assertFalse(r.isEmpty());
    }

    @Test
    void halfSiblingsFromAParentsOtherFamily() {
        assertEquals(List.of("I3", "I4"), ids(Relatives.of(p("I6")).siblings()));
    }

    @Test
    void severalPartnersAndTheirChildren() {
        Relatives r = Relatives.of(p("I1"));
        assertTrue(r.parents().isEmpty());
        assertEquals(List.of("I2", "I5"), ids(r.partners()));
        assertEquals(List.of("I3", "I4", "I6"), ids(r.children()));
        assertTrue(r.siblings().isEmpty());
    }

    @Test
    void someoneWithoutRelatives() {
        FamilyTree alone = TestData.families("F1: I1 + I2 > I3");
        Relatives r = Relatives.of(alone.person("I3").orElseThrow());
        assertEquals(List.of("I1", "I2"), ids(r.parents()));
        assertTrue(r.siblings().isEmpty(), "an only child");
        assertFalse(Relatives.of(alone.person("I1").orElseThrow()).isEmpty());
    }
}
