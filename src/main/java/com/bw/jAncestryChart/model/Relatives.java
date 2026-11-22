package com.bw.jAncestryChart.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The people directly related to a person: parents, partners, children and siblings. Each list is in the
 * order of the file, without duplicates and without the person themselves.
 *
 * @param parents  the parents of every family the person is a child of (so adoptive parents as well)
 * @param partners the partners of every family the person is a spouse in
 * @param children the children of those families
 * @param siblings the other children of the person's parents, from all their families (half-siblings included)
 */
public record Relatives(List<Person> parents, List<Person> partners, List<Person> children, List<Person> siblings) {

    public Relatives {
        parents = List.copyOf(parents);
        partners = List.copyOf(partners);
        children = List.copyOf(children);
        siblings = List.copyOf(siblings);
    }

    public static Relatives of(Person person) {
        Set<Person> parents = new LinkedHashSet<>();
        Set<Person> siblings = new LinkedHashSet<>();
        for (Family f : person.familiesAsChild()) {
            if (f.husband() != null) {
                parents.add(f.husband());
            }
            if (f.wife() != null) {
                parents.add(f.wife());
            }
            siblings.addAll(f.children());
        }
        for (Person parent : parents) {
            siblings.addAll(parent.children());        // half-siblings from the parents' other families
        }
        parents.remove(person);
        siblings.remove(person);
        return new Relatives(new ArrayList<>(parents), person.partners(), person.children(),
                new ArrayList<>(siblings));
    }

    /** {@code true} if no relative is known. */
    public boolean isEmpty() {
        return parents.isEmpty() && partners.isEmpty() && children.isEmpty() && siblings.isEmpty();
    }
}
