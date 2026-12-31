/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.neoteric.cutout;

import android.annotation.Nullable;
import android.content.Context;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.DisplayInfo;
import android.view.Surface;

/** Shared camera geometry for LivePill and its Settings entry. @hide */
public final class LivePillCutout {
    private LivePillCutout() {}

    public static boolean isSupported(Context context) {
        // Settings search can run without a window or on a different display.
        DisplayManager manager = context.getSystemService(DisplayManager.class);
        Display display = manager.getDisplay(Display.DEFAULT_DISPLAY);
        DisplayInfo info = new DisplayInfo();
        if (display == null || !display.getDisplayInfo(info) || info.displayCutout == null) {
            return false;
        }
        DisplayCutout cutout = info.displayCutout;
        Rect edge = switch (info.rotation) {
            case Surface.ROTATION_90 -> cutout.getBoundingRectLeft();
            case Surface.ROTATION_180 -> cutout.getBoundingRectBottom();
            case Surface.ROTATION_270 -> cutout.getBoundingRectRight();
            default -> cutout.getBoundingRectTop();
        };
        Rect camera = getCameraBounds(cutout, edge);
        if (camera == null) return false;
        boolean vertical = info.rotation == Surface.ROTATION_90
                || info.rotation == Surface.ROTATION_270;
        float center = vertical ? camera.exactCenterY() : camera.exactCenterX();
        // Allow one dp for scaling and rounding the OEM cutout path.
        float tolerance = Math.max(1f, (float) info.logicalDensityDpi / DisplayMetrics.DENSITY_DEFAULT);
        return Math.abs(center - info.getNaturalWidth() / 2f) <= tolerance;
    }

    /** The OEM bounding box may include the whole status bar above and below a punch hole. */
    @Nullable
    public static Rect getCameraBounds(DisplayCutout cutout, Rect edge) {
        if (edge.isEmpty()) return null;
        Path path = cutout.getCutoutPath();
        if (path == null) return edge;
        Path region = new Path();
        region.addRect(new RectF(edge), Path.Direction.CW);
        if (!region.op(path, Path.Op.INTERSECT)) return edge;
        RectF bounds = new RectF();
        region.computeBounds(bounds, false);
        if (bounds.isEmpty()) return edge;
        Rect camera = new Rect();
        bounds.roundOut(camera);
        return camera;
    }
}
