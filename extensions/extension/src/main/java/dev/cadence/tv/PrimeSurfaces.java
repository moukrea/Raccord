package dev.cadence.tv;

import android.app.Activity;
import android.content.res.Resources;
import android.graphics.Rect;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;

/** Prime sometimes keeps a small trailer view attached, even after its trailer has ended. */
final class PrimeSurfaces {
    private PrimeSurfaces() {}

    static boolean ignite(Activity host) {
        String name = host.getApplicationInfo().packageName;
        if (!"dev.cadence.alt.prime".equals(name) && !"com.amazon.amazonvideo.livingroom".equals(name)) return false;
        String activity = host.getClass().getName();
        return "com.amazon.ignition.IgnitionActivity".equals(activity)
                || "com.amazon.ignitionshared.MainActivity".equals(activity);
    }

    // Both the menu and the decoder can have full-window bounds. Only the decoder counts.
    static boolean fullscreen(View root, Surface target) {
        ViewGroup group = player(root);
        if (group == null || !retained(group, root)) return false;
        SurfaceView child = (SurfaceView) group.getChildAt(0);
        return covers(root, child, target == null ? child.getHolder().getSurface() : target);
    }

    static boolean disney(View root, View v, Surface target) {
        if (v instanceof SurfaceView) {
            return "surfaceView".equals(id(v)) && covers(root, (SurfaceView) v,
                    target == null ? ((SurfaceView) v).getHolder().getSurface() : target);
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (disney(root, group.getChildAt(i), target)) return true;
            }
        }
        return false;
    }

    private static boolean covers(View root, SurfaceView child, Surface target) {
        Rect bounds = new Rect();
        return child.getHolder().getSurface() == target && target.isValid() && child.isShown()
                && child.getAlpha() > 0 && child.getGlobalVisibleRect(bounds)
                && bounds.width() == root.getWidth() && bounds.height() == root.getHeight();
    }

    static ViewGroup player(View v) {
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) v;
        if ("playback_surfaces_container".equals(id(g))) return g;
        for (int i = 0; i < g.getChildCount(); i++) {
            ViewGroup group = player(g.getChildAt(i));
            if (group != null) return group;
        }
        return null;
    }

    static String id(View v) {
        if (v.getId() != View.NO_ID) {
            try {
                return v.getResources().getResourceEntryName(v.getId());
            } catch (Resources.NotFoundException ignored) {}
        }
        return "";
    }

    // Reject unknown hierarchies. Read only the bounds of player views, never their buffers.
    static boolean previews(ViewGroup player, View root) {
        if (player.getChildCount() == 0 || root.getWidth() == 0 || root.getHeight() == 0) return false;
        for (int i = 0; i < player.getChildCount(); i++) {
            View v = player.getChildAt(i);
            if (!(v instanceof SurfaceView) || v.getWidth() <= 0 || v.getHeight() <= 0
                    || v.getWidth() > root.getWidth() * .85f || v.getHeight() > root.getHeight() * .85f) {
                return false;
            }
        }
        return true;
    }

    // Some menus keep a single full-size preview surface attached after the preview has ended.
    // Its geometry is useful. Its pixels are never a source for the menu filter.
    static boolean retained(ViewGroup player, View root) {
        if (player.getChildCount() != 1 || root.getWidth() == 0 || root.getHeight() == 0) return false;
        View v = player.getChildAt(0);
        return v instanceof SurfaceView && v.getLeft() == 0 && v.getTop() == 0
                && v.getWidth() == root.getWidth() && v.getHeight() == root.getHeight();
    }

    // Prime renders a trailer behind a title's controls, even after it has stopped.
    // This allows inspection of the sibling menu only. It never authorizes a display change.
    static boolean backdrop(ViewGroup player, View root) {
        if (player == null || player.getChildCount() != 1 || root.getHeight() <= 0) return false;
        View v = player.getChildAt(0);
        return v instanceof SurfaceView && v.getLeft() == 0 && v.getWidth() == root.getWidth()
                && v.getTop() > 0 && Math.abs(root.getHeight() - v.getBottom() - v.getTop()) <= 2
                && v.getHeight() * 3 >= root.getHeight() * 2;
    }

    static boolean previewPage(View v) {
        if (!(v instanceof ViewGroup)) return false;
        ViewGroup group = (ViewGroup) v;
        if ("playback_surfaces_container".equals(id(group))) return previews(group, v.getRootView());
        for (int i = 0; i < group.getChildCount(); i++) {
            if (previewPage(group.getChildAt(i))) return true;
        }
        return false;
    }
}
