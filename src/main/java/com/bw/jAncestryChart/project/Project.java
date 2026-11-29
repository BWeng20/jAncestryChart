package com.bw.jAncestryChart.project;

import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.layout.BoxSpacing;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.MediaReference;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.PortraitLook;

import java.awt.geom.Rectangle2D;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Everything a project keeps ({@link ProjectFile}): the people with their pictures ({@link Source}), the people
 * removed from the charts, whose chart it is, all settings (including the mode and the number of generations), the
 * parts of pictures chosen by hand, the distances chosen for single boxes and the view. The chart itself is not kept:
 * it is laid out again from these.
 *
 * @param source   the GEDCOM data and its pictures
 * @param deleted  the people removed from the charts, by id, in the order they were removed
 * @param root     the id of the person the chart is about, or {@code null} for the usual choice
 * @param settings all settings ({@link LaunchOptions#settings()}; the file, root and export target are not used)
 * @param pictures the parts of pictures chosen by hand
 * @param view     where the chart was zoomed or moved to, or {@code null} if it was fitted to the window
 * @param spacings the distances chosen by hand for single boxes, by the id of their person ({@link BoxSpacing};
 *                 the other boxes keep the usual ones)
 */
public record Project(Source source, List<String> deleted, String root, LaunchOptions settings,
                      List<Picture> pictures, View view, Map<String, BoxSpacing> spacings) {

    public Project {
        Objects.requireNonNull(source);
        Objects.requireNonNull(settings);
        deleted = List.copyOf(deleted);
        pictures = List.copyOf(pictures);
        spacings = spacings == null ? Map.of() : Map.copyOf(spacings);
    }

    /** Without distances chosen for single boxes. */
    public Project(Source source, List<String> deleted, String root, LaunchOptions settings, List<Picture> pictures,
                   View view) {
        this(source, deleted, root, settings, pictures, view, Map.of());
    }

    /**
     * How a picture is shown, chosen by hand: the part shown in its oval (in fractions of the picture's width and
     * height, as its look shows it) and its look (mirrored, black and white or sepia).
     *
     * @param file the picture's file (one of {@link Source#media()})
     * @param part the part chosen, or {@code null} for the automatic one
     * @param look the look chosen ({@link PortraitLook#PLAIN} if none)
     */
    public record Picture(Path file, Rectangle2D part, PortraitLook look) {
        public Picture {
            look = look == null ? PortraitLook.PLAIN : look;
        }

        /** A part chosen, shown as the picture is. */
        public Picture(Path file, Rectangle2D part) {
            this(file, part, PortraitLook.PLAIN);
        }

        boolean shows(MediaReference ref) {
            return ref.file().equals(file);
        }
    }

    /** The zoom factor and the point of the chart in the middle of the window. */
    public record View(double scale, double x, double y) {
    }

    /** The people and families, without the people removed. */
    public FamilyTree tree() {
        FamilyTree tree = source.tree();
        for (String id : deleted) {
            FamilyTree t = tree;
            tree = t.person(id).map(t::without).orElse(t);
        }
        return tree;
    }

    /** Tells {@code cache} the parts and looks chosen by hand for the pictures of the people of {@code tree}. */
    public void choosePictures(FamilyTree tree, PortraitCache cache) {
        for (Person p : tree.persons()) {
            MediaReference ref = p.portrait();
            if (ref != null) {
                pictures.stream().filter(pic -> pic.shows(ref)).findFirst()
                        .ifPresent(pic -> cache.setChosen(ref, pic.part(), pic.look()));
            }
        }
    }

    /** The parts and looks of pictures {@code cache} was told by hand. */
    public static List<Picture> pictures(PortraitCache cache) {
        Map<MediaReference, Rectangle2D> parts = cache.chosenParts();
        Map<MediaReference, PortraitLook> looks = cache.chosenLooks();
        Set<MediaReference> refs = new LinkedHashSet<>(parts.keySet());
        refs.addAll(looks.keySet());
        List<Picture> pictures = new ArrayList<>();
        for (MediaReference ref : refs) {
            pictures.add(new Picture(ref.file(), parts.get(ref), looks.get(ref)));
        }
        return pictures;
    }
}
