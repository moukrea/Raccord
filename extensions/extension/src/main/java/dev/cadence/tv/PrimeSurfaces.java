package dev.cadence.tv;

import android.content.res.Resources;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;

/** Prime sometimes keeps a small trailer view attached, even after its trailer has ended. */
final class PrimeSurfaces {
    private PrimeSurfaces() {}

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
