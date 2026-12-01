/*
 * Portions derived from FanFreeform / Hyper手势 (https://github.com/oxohang/FanFreeform)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

package com.slideindex.app.overlay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class HoneycombGeometry {
    private static final float SQRT_THREE_OVER_TWO = 0.8660254f;

    static final class Point {
        final float x;
        final float y;

        Point(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private HoneycombGeometry() { }

    /**
     * 槽位坐标：第 k 个槽位的位置只由 k 决定，与当前图标总数无关。
     *
     * 从中心格开始按六边形环（半径 1、2、3……）递增枚举，环内从正上方开始顺时针。
     * 因此追加/删除末尾图标不会移动任何已有槽位（见 HoneycombGeometryTest）。
     */
    static List<Point> stablePoints(int count, float pitch) {
        if (count <= 0 || pitch <= 0f) return Collections.emptyList();
        ArrayList<Point> result = new ArrayList<>(count);
        result.add(new Point(0f, 0f));
        int ring = 1;
        while (result.size() < count && ring <= count) {
            ArrayList<Point> ringPoints = new ArrayList<>(6 * ring);
            for (int axialQ = -ring; axialQ <= ring; axialQ++) {
                for (int axialR = -ring; axialR <= ring; axialR++) {
                    if (hexDistance(axialQ, axialR) != ring) continue;
                    ringPoints.add(new Point(
                            (axialQ + axialR * 0.5f) * pitch,
                            axialR * SQRT_THREE_OVER_TWO * pitch));
                }
            }
            ringPoints.sort(Comparator.comparingDouble(HoneycombGeometry::angleFromTop));
            for (Point point : ringPoints) {
                if (result.size() >= count) break;
                result.add(point);
            }
            ring++;
        }
        return result;
    }

    /** 轴向坐标的六边形距离。 */
    private static int hexDistance(int axialQ, int axialR) {
        return (Math.abs(axialQ) + Math.abs(axialR) + Math.abs(axialQ + axialR)) / 2;
    }

    /** 以正上方为 0、顺时针递增的角度，用于同一个环内排序。 */
    private static double angleFromTop(Point point) {
        double angle = Math.atan2(point.x, -point.y);
        return angle < 0 ? angle + Math.PI * 2 : angle;
    }

    static float smoothScale(float distance, float radius,
                             float centerScale, float edgeScale) {
        if (radius <= 0f) return edgeScale;
        float t = clamp(distance / radius, 0f, 1f);
        t = t * t * (3f - 2f * t);
        return centerScale + (edgeScale - centerScale) * t;
    }

    static float edgeAlpha(float distance, float start, float end) {
        return 1f;
    }

    static int hit(List<Point> centers, float x, float y, float radius) {
        int best = -1;
        float bestDistance = radius * radius;
        for (int index = 0; index < centers.size(); index++) {
            Point point = centers.get(index);
            if (!Float.isFinite(point.x) || !Float.isFinite(point.y)) continue;
            float dx = x - point.x;
            float dy = y - point.y;
            float distance = dx * dx + dy * dy;
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = index;
            }
        }
        return best;
    }

    static int hitScaled(List<Point> centers, float x, float y, float iconSize,
                         float effectCenterX, float effectCenterY, float effectRadius,
                         float centerScale, float edgeScale) {
        int best = -1;
        float bestNormalized = Float.MAX_VALUE;
        for (int index = 0; index < centers.size(); index++) {
            Point point = centers.get(index);
            if (!Float.isFinite(point.x) || !Float.isFinite(point.y)) continue;
            float effectDistance = (float) Math.hypot(point.x - effectCenterX,
                    point.y - effectCenterY);
            float scale = smoothScale(effectDistance, effectRadius, centerScale, edgeScale);
            float hitRadius = Math.max(8f, iconSize * scale * 0.58f);
            float dx = x - point.x;
            float dy = y - point.y;
            float normalized = (dx * dx + dy * dy) / (hitRadius * hitRadius);
            if (normalized <= 1f && normalized < bestNormalized) {
                bestNormalized = normalized;
                best = index;
            }
        }
        return best;
    }

    static float edgeVisibility(float distance, float viewportRadius, float iconRadius) {
        float start = Math.max(0f, viewportRadius - iconRadius);
        float end = viewportRadius + iconRadius;
        if (distance <= start) return 1f;
        if (distance >= end) return 0f;
        float progress = clamp((distance - start) / Math.max(1f, end - start), 0f, 1f);
        progress = progress * progress * (3f - 2f * progress);
        return 1f - progress;
    }

    static float edgeInset(float distance, float viewportRadius, float iconRadius) {
        float visibility = edgeVisibility(distance, viewportRadius, iconRadius);
        return iconRadius * (1f - visibility) * 0.62f;
    }

    static float edgeScale(float distance, float viewportRadius, float iconRadius) {
        float visibility = edgeVisibility(distance, viewportRadius, iconRadius);
        return visibility <= 0f ? 0f : 0.22f + 0.78f * visibility;
    }

    static int hitVisible(float[] centersX, float[] centersY, float[] radii,
                          int count, float x, float y) {
        int best = -1;
        float bestNormalized = Float.MAX_VALUE;
        int limit = Math.min(count, Math.min(centersX.length,
                Math.min(centersY.length, radii.length)));
        for (int index = 0; index < limit; index++) {
            float radius = radii[index];
            if (!Float.isFinite(centersX[index]) || !Float.isFinite(centersY[index])
                    || radius <= 1f) continue;
            float dx = x - centersX[index];
            float dy = y - centersY[index];
            float normalized = (dx * dx + dy * dy) / (radius * radius);
            if (normalized <= 1f && normalized < bestNormalized) {
                bestNormalized = normalized;
                best = index;
            }
        }
        return best;
    }

    static float pressureInfluence(float distance, float radius) {
        if (radius <= 0f || distance >= radius) return 0f;
        float influence = 1f - clamp(distance / radius, 0f, 1f);
        return influence * influence * (3f - 2f * influence);
    }

    static float fisheyeScale(float distance, float radius,
                              float farScale, float focusScale) {
        float influence = pressureInfluence(distance, radius);
        return farScale + (focusScale - farScale) * influence;
    }

    static float surfaceBulgeOffset(float distance, float radius,
                                    float maximumOffset) {
        if (distance <= 0f || radius <= 0f || maximumOffset <= 0f
                || distance >= radius) return 0f;
        float progress = clamp(distance / radius, 0f, 1f);
        float remaining = 1f - progress;
        return maximumOffset * 6.75f * progress * remaining * remaining;
    }

    static float edgePanStrength(float distance, float radius, float startFraction) {
        if (radius <= 0f) return 0f;
        float start = radius * clamp(startFraction, 0f, 0.98f);
        if (distance <= start) return 0f;
        float progress = clamp((distance - start) / Math.max(1f, radius - start),
                0f, 1f);
        return progress * progress * (3f - 2f * progress);
    }

    static float counterPanDelta(float fingerDelta, float acceleration) {
        return -fingerDelta * clamp(acceleration, 0f, 1f);
    }

    static float resisted(float value, float min, float max, float factor) {
        if (value < min) return min + (value - min) * factor;
        if (value > max) return max + (value - max) * factor;
        return value;
    }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Layout-space slot coordinate (pixels, centered at origin). */
    public static final class LayoutSlot {
        public final float x;
        public final float y;

        public LayoutSlot(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    /** Pitch in pixels matching runtime overlay layout. */
    public static float pitchPx(float iconSizeDp, float spacingDp, float density) {
        return Math.max(iconSizeDp + 4f, spacingDp) * density;
    }

    public static List<LayoutSlot> layoutSlots(int count, float pitchPx) {
        List<Point> points = stablePoints(count, pitchPx);
        ArrayList<LayoutSlot> result = new ArrayList<>(points.size());
        for (Point point : points) {
            result.add(new LayoutSlot(point.x, point.y));
        }
        return result;
    }

    public static int nearestLayoutSlot(List<LayoutSlot> screenSlots,
                                        float x, float y, float radius) {
        int best = -1;
        float bestDistance = radius * radius;
        for (int index = 0; index < screenSlots.size(); index++) {
            LayoutSlot point = screenSlots.get(index);
            float dx = x - point.x;
            float dy = y - point.y;
            float distance = dx * dx + dy * dy;
            if (distance <= bestDistance) {
                best = index;
                bestDistance = distance;
            }
        }
        return best;
    }
}
