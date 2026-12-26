/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package dev.jaonoctus.easykeychain.ui.util;


import android.view.View;
import android.view.ViewTreeObserver.OnWindowFocusChangeListener;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;


/**
 * Runs an action whenever the fragment is resumed and its window has focus.
 * <p>
 * Since Android 10, the clipboard can only be read while a window of the app has focus. When the user
 * comes from another app, that is not the case yet in onStart() and onResume().
 */
public class WindowFocusObserver implements LifecycleEventObserver, OnWindowFocusChangeListener {
    private final Fragment fragment;
    private final Runnable action;

    /** Call this once per fragment, in onCreate(). */
    public static void observe(@NonNull Fragment fragment, @NonNull Runnable action) {
        fragment.getLifecycle().addObserver(new WindowFocusObserver(fragment, action));
    }

    private WindowFocusObserver(Fragment fragment, Runnable action) {
        this.fragment = fragment;
        this.action = action;
    }

    @Override
    public void onStateChanged(@NonNull LifecycleOwner source, @NonNull Lifecycle.Event event) {
        if (event == Lifecycle.Event.ON_RESUME) {
            View decorView = fragment.requireActivity().getWindow().getDecorView();
            decorView.getViewTreeObserver().addOnWindowFocusChangeListener(this);
            if (decorView.hasWindowFocus()) {
                action.run();
            }
        } else if (event == Lifecycle.Event.ON_PAUSE) {
            View decorView = fragment.requireActivity().getWindow().getDecorView();
            decorView.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) {
            action.run();
        }
    }
}
