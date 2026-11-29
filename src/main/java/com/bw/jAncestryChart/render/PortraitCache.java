package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.model.MediaReference;
import com.bw.jAncestryChart.model.Person;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads, crops and shrinks portrait images once. Formats that {@link ImageIO} cannot read
 * (for example HEIC) are remembered as missing and drawn as a placeholder.
 *
 * <p>Pictures differ in how much they show around the face, so each picture is measured: its face is looked for
 * ({@link FaceFinder}) and the picture is cut to the oval around it, so that every face takes the same share of its
 * oval at the same height (as far as the picture reaches around the face; one cut close shows its face larger).
 * A picture without a face found is shown whole. A GEDCOM {@code CROP} is not used ({@link MediaReference}).
 *
 * <p>The part shown can also be chosen by hand ({@link #choose}), and so can its look ({@link PortraitLook}:
 * mirrored, black and white or sepia); that is remembered until {@link #clear()} (another file, or the same file
 * again, is opened). Parts are given in fractions of the picture's width and height (as {@link #picture} reads it,
 * mirrored if the look says so), so they do not depend on its size; a part chosen by hand may reach beyond the
 * picture, which leaves the oval's background there.
 */
public final class PortraitCache {

    private static final int MAX_SIZE = 192;
    /** The face found takes this share of the oval's width. */
    static final double FACE_SHARE = 0.5;
    /** The middle of the face found is this far down the oval (share of its height). */
    static final double FACE_LEVEL = 0.47;
    /** Width to height of the oval the portraits are shown in. */
    private static final double OVAL = LabelGeometry.PORTRAIT_WIDTH / LabelGeometry.PORTRAIT_HEIGHT;
    /** Parts this close (fractions of the picture) are the same. */
    private static final double SAME_PART = 1e-3;

    private final Map<MediaReference, Optional<Portrait>> images = new ConcurrentHashMap<>();
    private final Map<MediaReference, Rectangle2D> chosen = new ConcurrentHashMap<>();
    private final Map<MediaReference, PortraitLook> looks = new ConcurrentHashMap<>();

    /**
     * A prepared portrait: the image to draw, the part around the face found ({@code null} if none was
     * found) and the part the oval shows of the whole picture (both of the picture as it is, not mirrored).
     */
    private record Portrait(BufferedImage image, Rectangle2D face, Rectangle2D whole) {
        Rectangle2D automatic(PortraitLook look) {
            Rectangle2D part = face != null ? face : whole;
            return look.mirrored() ? PortraitLook.mirror(part) : part;
        }
    }

    /** The prepared image, or {@code null} if there is none or it cannot be read. Loads on first use. */
    public BufferedImage get(MediaReference ref) {
        Portrait p = portrait(ref);
        return p == null ? null : p.image();
    }

    /** Loads all portraits of the given people, several at a time (call this off the event thread). */
    public void preload(Collection<Person> persons) {
        persons.stream().map(Person::portrait).filter(Objects::nonNull).distinct().toList()
                .parallelStream().forEach(this::get);
    }

    /** Forgets all pictures and the parts and looks chosen by hand. */
    public void clear() {
        images.clear();
        chosen.clear();
        looks.clear();
    }

    /**
     * The part of the picture the oval shows now (chosen by hand, or else the automatic one), in fractions of the
     * picture as its look shows it; {@code null} if the picture cannot be read.
     */
    public Rectangle2D part(MediaReference ref) {
        Portrait p = portrait(ref);
        return p == null ? null : chosen.getOrDefault(ref, p.automatic(look(ref)));
    }

    /**
     * The part shown without a choice by hand: around the face found, or else the whole picture as the oval shows it
     * (of the picture as its look shows it).
     */
    public Rectangle2D automaticPart(MediaReference ref) {
        Portrait p = portrait(ref);
        return p == null ? null : p.automatic(look(ref));
    }

    /** Whether the part shown of this picture was chosen by hand. */
    public boolean isChosen(MediaReference ref) {
        return ref != null && chosen.containsKey(ref);
    }

    /** How the picture is shown: mirrored, in black and white or sepia ({@link PortraitLook#PLAIN} if not chosen). */
    public PortraitLook look(MediaReference ref) {
        return ref == null ? PortraitLook.PLAIN : looks.getOrDefault(ref, PortraitLook.PLAIN);
    }

    /**
     * Shows {@code part} of the picture in {@code look} from now on (until {@link #clear()}); a {@code null} part, or
     * the automatic one, goes back to that. {@code picture} is the picture as {@link #picture} reads it for
     * {@code ref} (not mirrored); {@code part} is one of the picture as {@code look} shows it.
     */
    public void choose(MediaReference ref, BufferedImage picture, Rectangle2D part, PortraitLook look) {
        Portrait p = portrait(ref);
        if (p == null) {
            return;
        }
        remember(ref, part != null && !same(part, p.automatic(look)) ? part : null, look);
        images.put(ref, Optional.of(new Portrait(prepare(picture, chosen.get(ref), look(ref), p.face()),
                p.face(), p.whole())));
    }

    /**
     * Remembers a part and a look chosen by hand (e.g. read from a project), shown from when the picture is prepared
     * next; a {@code null} part is the automatic one, a {@code null} look the plain one.
     */
    public void setChosen(MediaReference ref, Rectangle2D part, PortraitLook look) {
        remember(ref, part, look);
        images.remove(ref);
    }

    private void remember(MediaReference ref, Rectangle2D part, PortraitLook look) {
        if (part == null) {
            chosen.remove(ref);
        } else {
            chosen.put(ref, new Rectangle2D.Double(part.getX(), part.getY(), part.getWidth(), part.getHeight()));
        }
        if (look == null || look.plain()) {
            looks.remove(ref);
        } else {
            looks.put(ref, look);
        }
    }

    /** The parts chosen by hand, by picture. */
    public Map<MediaReference, Rectangle2D> chosenParts() {
        return Map.copyOf(chosen);
    }

    /** The looks chosen by hand (other than plain), by picture. */
    public Map<MediaReference, PortraitLook> chosenLooks() {
        return Map.copyOf(looks);
    }

    /** The whole picture of {@code ref}, or {@code null} if it cannot be read. */
    public static BufferedImage picture(MediaReference ref) {
        try {
            return ImageIO.read(ref.file().toFile());
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private Portrait portrait(MediaReference ref) {
        if (ref == null) {
            return null;
        }
        return images.computeIfAbsent(ref, this::load).orElse(null);
    }

    private Optional<Portrait> load(MediaReference ref) {
        try {
            BufferedImage picture = picture(ref);
            if (picture == null) {
                return Optional.empty();
            }
            Rectangle2D face = facePart(picture);
            Rectangle2D whole = wholePart(picture.getWidth(), picture.getHeight());
            return Optional.of(new Portrait(prepare(picture, chosen.get(ref), look(ref), face), face, whole));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * The image to draw: {@code chosen} (of the picture as {@code look} shows it), or else the part around the
     * {@code face}, or else the whole picture; mirrored and toned as {@code look} says.
     */
    private static BufferedImage prepare(BufferedImage picture, Rectangle2D chosen, PortraitLook look,
                                         Rectangle2D face) {
        BufferedImage image;
        if (chosen != null || face != null) {
            Rectangle2D part = chosen != null ? chosen : look.mirrored() ? PortraitLook.mirror(face) : face;
            // a part of the mirrored picture is the mirrored part of the picture, mirrored
            image = look.mirrored() ? PortraitLook.mirror(cut(picture, PortraitLook.mirror(part), MAX_SIZE))
                    : cut(picture, part, MAX_SIZE);
        } else {
            image = shrink(picture, MAX_SIZE);
            image = look.mirrored() ? PortraitLook.mirror(image) : image;
        }
        return look.toned(image);
    }

    private static boolean same(Rectangle2D a, Rectangle2D b) {
        return Math.abs(a.getX() - b.getX()) < SAME_PART && Math.abs(a.getY() - b.getY()) < SAME_PART
                && Math.abs(a.getWidth() - b.getWidth()) < SAME_PART
                && Math.abs(a.getHeight() - b.getHeight()) < SAME_PART;
    }

    /** The part around the face of the picture (in fractions of it), or {@code null} if no face is found. */
    static Rectangle2D facePart(BufferedImage picture) {
        int w = picture.getWidth();
        int h = picture.getHeight();
        return FaceFinder.find(picture).map(face -> {
            Rectangle r = frame(w, h, face, FACE_SHARE, FACE_LEVEL);
            return (Rectangle2D) new Rectangle2D.Double(r.x / (double) w, r.y / (double) h, r.width / (double) w,
                    r.height / (double) h);
        }).orElse(null);
    }

    /**
     * The part of a whole picture of {@code w} &times; {@code h} pixels the oval shows (in fractions of it): it is
     * filled, the picture in the middle across and near the top ({@link TreeRenderer#PORTRAIT_TOP}).
     */
    static Rectangle2D wholePart(int w, int h) {
        double aspect = w / (double) h;
        if (aspect > OVAL) {
            double pw = OVAL / aspect;
            return new Rectangle2D.Double((1 - pw) / 2, 0, pw, 1);
        }
        double ph = aspect / OVAL;
        return new Rectangle2D.Double(0, (1 - ph) * TreeRenderer.PORTRAIT_TOP, 1, ph);
    }

    /**
     * The part of a picture of {@code w} &times; {@code h} pixels to show in the oval: as tall as the oval for its
     * width, with the {@code face} taking {@code share} of its width and its middle {@code level} of the height down.
     * Where the picture does not reach that far, the part is made smaller (the face larger) or moved, never beyond the
     * picture.
     */
    static Rectangle frame(int w, int h, Rectangle2D face, double share, double level) {
        double fw = face.getWidth() / share;
        double fh = fw / OVAL;
        double fit = Math.min(1, Math.min(w / fw, h / fh));
        fw *= fit;
        fh *= fit;
        double x = Math.max(0, Math.min(w - fw, face.getCenterX() - fw / 2));
        double y = Math.max(0, Math.min(h - fh, face.getCenterY() - level * fh));
        int left = (int) Math.round(x);
        int top = (int) Math.round(y);
        return new Rectangle(left, top, Math.min(w - left, (int) Math.round(fw)), Math.min(h - top, (int) Math.round(fh)));
    }

    /**
     * {@code part} of the picture (in fractions of it, possibly reaching beyond it: transparent there), at most
     * {@code maxSize} pixels high or wide.
     */
    static BufferedImage cut(BufferedImage picture, Rectangle2D part, int maxSize) {
        int w = picture.getWidth();
        int h = picture.getHeight();
        double px = part.getX() * w;
        double py = part.getY() * h;
        double pw = part.getWidth() * w;
        double ph = part.getHeight() * h;
        double k = Math.min(1, maxSize / Math.max(pw, ph));
        int ow = Math.max(1, (int) Math.round(pw * k));
        int oh = Math.max(1, (int) Math.round(ph * k));
        // halved while still at least as large as needed, for a smooth result
        BufferedImage source = picture;
        while (source.getWidth() / 2 >= w * k && source.getHeight() / 2 >= h * k && source.getWidth() >= 4
                && source.getHeight() >= 4) {
            source = resize(source, source.getWidth() / 2, source.getHeight() / 2);
        }
        AffineTransform at = AffineTransform.getScaleInstance(ow / pw, oh / ph);
        at.translate(-px, -py);
        at.scale(w / (double) source.getWidth(), h / (double) source.getHeight());
        BufferedImage out = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, at, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    /** Scales down in halving steps for a smooth result. */
    public static BufferedImage shrink(BufferedImage image, int maxSize) {
        int w = image.getWidth();
        int h = image.getHeight();
        double factor = Math.min(1.0, maxSize / (double) Math.max(w, h));
        int targetW = Math.max(1, (int) Math.round(w * factor));
        int targetH = Math.max(1, (int) Math.round(h * factor));
        BufferedImage current = image;
        while (w / 2 >= targetW && h / 2 >= targetH) {
            w /= 2;
            h /= 2;
            current = resize(current, w, h);
        }
        return resize(current, targetW, targetH);
    }

    private static BufferedImage resize(BufferedImage image, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(image, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }
}
