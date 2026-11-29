package com.bw.jAncestryChart.layout;


import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.*;

public class DecorativeCrownFiller {

    public static class BranchNode {
        public final double x, y;
        public final double dirNormalizedX, dirNormalizedY;
        public final int order; // 0 = echtes Skelett, >= 1 = dekorative Abzweigung
        public final BranchNode parent;

        public BranchNode(double x, double y, double dirX, double dirY, int order, BranchNode parent) {
            this.x = x;
            this.y = y;
            double len = Math.hypot(dirX, dirY);
            this.dirNormalizedX = len > 0 ? dirX / len : 0;
            this.dirNormalizedY = len > 0 ? dirY / len : -1;
            this.order = order;
            this.parent = parent;
        }
    }

    public static class Segment {
        public final double x1, y1, x2, y2;
        public final boolean isSkeleton;

        public Segment(double x1, double y1, double x2, double y2, boolean isSkeleton) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.isSkeleton = isSkeleton;
        }
    }

    public static class Config {
        public double rootX = 500;
        public double rootY = 900;
        public double maxHeight = 800;
        public double baseHalfWidth = 35;
        public double topHalfWidth = 480;
        public double stepLength = 32;
        public double skeletonClearance = 22; // Mindestabstand zu echten Stammbaum-Ästen
        public double twigClearance = 14;     // Mindestabstand zu anderen Deko-Zweigen
        public int maxDecorativeDepth = 4;    // Wie weit Deko-Zweige vom Skelett wegragen
        public long seed = 123L;
    }

    public static List<Segment> generateDecorativeBranches(
            List<BranchNode> skeletonNodes,
            List<Segment> skeletonSegments,
            List<Rectangle2D> personLabelBounds,
            Config cfg) {

        Random rng = new Random(cfg.seed);
        List<Segment> allSegments = new ArrayList<>(skeletonSegments);
        List<Segment> decorativeOnly = new ArrayList<>();
        Queue<BranchNode> queue = new ArrayDeque<>();

        // 1. Startpunkte entlang der oberen Skelett-Äste auswählen
        for (BranchNode skel : skeletonNodes) {
            double hRatio = (cfg.rootY - skel.y) / cfg.maxHeight;
            if (hRatio > 0.25 && hRatio < 0.96) {
                // Beidseitig Abzweigungs-Kandidaten am Skelettknoten ansetzen
                queue.add(skel);
            }
        }

        while (!queue.isEmpty()) {
            BranchNode curr = queue.poll();
            if (curr.order >= cfg.maxDecorativeDepth) {
                continue;
            }

            // Am Skelett (order == 0) links & rechts abzweigen, danach 1–2 Sub-Zweige
            double[] sides = (curr.order == 0)
                    ? new double[]{-1.0, 1.0}
                    : (rng.nextDouble() < 0.55 ? new double[]{-0.7, 0.7} : new double[]{rng.nextBoolean() ? -0.5 : 0.5});

            for (double side : sides) {
                // Winkel nach außen und leicht nach oben drehen
                double angle = side * (0.45 + rng.nextDouble() * 0.35);
                double nx = curr.dirNormalizedX * Math.cos(angle) - curr.dirNormalizedY * Math.sin(angle);
                double ny = curr.dirNormalizedX * Math.sin(angle) + curr.dirNormalizedY * Math.cos(angle);

                // Nach oben ziehen (y abnehmend)
                ny = Math.min(ny, -0.25);
                double len = Math.hypot(nx, ny);
                nx /= len;
                ny /= len;

                double nextX = curr.x + nx * cfg.stepLength;
                double nextY = curr.y + ny * cfg.stepLength;

                // Prüfung 1: Innerhalb der stark verbreiternden Kronen-Hülle?
                double hRatio = Math.max(0.0, Math.min(1.0, (cfg.rootY - nextY) / cfg.maxHeight));
                double maxHalfW = cfg.baseHalfWidth
                        + (cfg.topHalfWidth - cfg.baseHalfWidth) * Math.pow(hRatio, 1.6);

                if (hRatio >= 1.0 || Math.abs(nextX - cfg.rootX) > maxHalfW) {
                    continue;
                }

                Segment candidate = new Segment(curr.x, curr.y, nextX, nextY, false);

                // Prüfung 2: Keine Personen-Boxen schneiden & Abstand zu allen Ästen wahren
                if (!intersectsPersonBox(candidate, personLabelBounds)
                        && hasValidClearance(candidate, allSegments, cfg)) {

                    allSegments.add(candidate);
                    decorativeOnly.add(candidate);
                    queue.add(new BranchNode(nextX, nextY, nx, ny, curr.order + 1, curr));
                }
            }
        }
        return decorativeOnly;
    }

    private static boolean intersectsPersonBox(Segment seg, List<Rectangle2D> boxes) {
        Line2D line = new Line2D.Double(seg.x1, seg.y1, seg.x2, seg.y2);
        for (Rectangle2D box : boxes) {
            if (line.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasValidClearance(Segment cand, List<Segment> existing, Config cfg) {
        for (Segment other : existing) {
            // Direkt verbundener Elternast darf am Startpunkt berühren
            boolean sharesStart = Math.hypot(cand.x1 - other.x1, cand.y1 - other.y1) < 1e-3
                    || Math.hypot(cand.x1 - other.x2, cand.y1 - other.y2) < 1e-3;
            if (sharesStart) {
                continue;
            }

            // Kreuzung prüfen
            if (Line2D.linesIntersect(cand.x1, cand.y1, cand.x2, cand.y2,
                    other.x1, other.y1, other.x2, other.y2)) {
                return false;
            }

            // Abstand der Endspitze zum anderen Segment prüfen
            double minDist = other.isSkeleton ? cfg.skeletonClearance : cfg.twigClearance;
            double distSq = Line2D.ptSegDistSq(other.x1, other.y1, other.x2, other.y2, cand.x2, cand.y2);
            if (distSq < minDist * minDist) {
                return false;
            }
        }
        return true;
    }
}