package app.morphe.extension.reddit.patches;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.lang.ref.WeakReference;
import java.util.List;

import app.morphe.extension.reddit.settings.Settings;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

@SuppressWarnings("unused")
public final class HideMediaViewerStatusBarPatch {
    private static volatile WeakReference<Activity> viewer = new WeakReference<>(null);

    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false;  // Modified during patching.
    }

    public static void onViewerResumed(Activity activity) {
        if (!Settings.HIDE_MEDIA_VIEWER_STATUS_BAR.get() || ImmersiveModePatch.isEnabled() || viewer.get() == activity
                || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }

        try {
            Window window = activity.getWindow();
            View content = activity.findViewById(android.R.id.content);
            // Keep the viewer's padding constant during and after the system fade.
            content.setOnApplyWindowInsetsListener((view, insets) ->
                    view.onApplyWindowInsets(withStableStatusBarInsets(insets)));
            content.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(
                    WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                @Override
                public WindowInsets onProgress(WindowInsets insets, List<WindowInsetsAnimation> animations) {
                    return withStableStatusBarInsets(insets);
                }
            });
            content.requestApplyInsets();

            // Android's default behavior fades the bar in place.
            WindowCompat.getInsetsController(window, window.getDecorView())
                    .setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_DEFAULT);
            viewer = new WeakReference<>(activity);
        } catch (Exception ex) {
            Logger.printException(() -> "onViewerResumed failure", ex);
        }
    }

    private static WindowInsets withStableStatusBarInsets(WindowInsets insets) {
        final int statusBars = WindowInsets.Type.statusBars();
        Insets stable = insets.getInsetsIgnoringVisibility(statusBars);
        return stable.equals(insets.getInsets(statusBars))
                ? insets
                : new WindowInsets.Builder(insets).setInsets(statusBars, stable).build();
    }

    public static void onOverlayToggled(boolean visible) {
        if (!Settings.HIDE_MEDIA_VIEWER_STATUS_BAR.get() || ImmersiveModePatch.isEnabled()) {
            return;
        }

        Activity activity = viewer.get();
        if (activity == null) {
            return;
        }

        Utils.runOnMainThread(() -> {
            try {
                Window window = activity.getWindow();
                View decor = window.getDecorView();
                if (activity == viewer.get() && !activity.isFinishing() && decor.hasWindowFocus()) {
                    WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, decor);
                    final int statusBars = WindowInsetsCompat.Type.statusBars();
                    if (visible) {
                        controller.show(statusBars);
                    } else {
                        controller.hide(statusBars);
                    }
                }
            } catch (Exception ex) {
                Logger.printException(() -> "onOverlayToggled failure", ex);
            }
        });
    }
}
