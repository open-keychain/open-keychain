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


import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import dev.jaonoctus.easykeychain.R;
import dev.jaonoctus.easykeychain.compatibility.ClipboardReflection;
import dev.jaonoctus.easykeychain.pgp.PgpHelper;
import dev.jaonoctus.easykeychain.pgp.UncachedKeyRing;
import dev.jaonoctus.easykeychain.pgp.exception.PgpGeneralException;
import dev.jaonoctus.easykeychain.ui.util.Notify.Style;


/**
 * Reads the clipboard to find keys and messages. An instance remembers the last clip it looked at, so that the
 * user is asked about each clip only once.
 */
public class ClipboardChecker {
    private static final String EXTRA_OWN = "dev.jaonoctus.easykeychain.OWN";

    // hashes of texts that this app made, but that other apps may put into the clipboard
    private static final Set<Integer> ownTextHashes = Collections.synchronizedSet(new HashSet<>());

    private long lastTimestamp;
    private Integer lastTextHash;

    /** Marks a key or message made by this app, there is no point in offering to import or decrypt it. */
    public static void markAsOwn(@NonNull ClipData clip) {
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(EXTRA_OWN, true);
        clip.getDescription().setExtras(extras);
    }

    /** Like {@link #markAsOwn}, for a text that is handed to other apps. Lasts until the app is closed. */
    public static void rememberOwnText(@NonNull String text) {
        ownTextHashes.add(text.hashCode());
    }

    /**
     * Returns the key blocks in the clipboard, or shows an error and returns null if there are none.
     */
    @Nullable
    public static String getKeyBlocksOrNotify(@NonNull Activity activity) {
        String clipboardText = ClipboardReflection.getClipboardText(activity);
        if (TextUtils.isEmpty(clipboardText)) {
            Notify.create(activity, R.string.error_clipboard_empty, Style.ERROR).show();
            return null;
        }

        String keyBlocks = PgpHelper.getArmoredKeyBlocks(clipboardText);
        if (keyBlocks == null) {
            Notify.create(activity, R.string.error_clipboard_bad, Style.ERROR).show();
        }
        return keyBlocks;
    }

    /**
     * Returns the text in the clipboard if this instance has not returned it before. The window must have
     * focus, see {@link WindowFocusObserver}.
     * <p>
     * Android 12 tells the user when an app reads a clip, but not when it reads only the description. So
     * everything that can be ruled out by the description is.
     */
    @Nullable
    public String getNewClipboardText(@NonNull Context context) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipDescription description = clipboard == null ? null : clipboard.getPrimaryClipDescription();
        if (description == null || !(description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)
                || description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML))) {
            return null;
        }
        PersistableBundle extras = description.getExtras();
        if (extras != null && extras.getBoolean(EXTRA_OWN)) {
            return null;
        }

        long timestamp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? description.getTimestamp() : 0;
        if (timestamp != 0 && timestamp == lastTimestamp) {
            return null;
        }

        String text = ClipboardReflection.getClipboardText(context);
        if (TextUtils.isEmpty(text)) {
            return null;
        }
        // without a timestamp, the text is all there is to recognize a clip
        boolean isSameText = lastTextHash != null && lastTextHash == text.hashCode();
        if (timestamp == 0 && isSameText) {
            return null;
        }

        lastTimestamp = timestamp;
        lastTextHash = text.hashCode();
        return ownTextHashes.contains(lastTextHash) ? null : text;
    }

    /**
     * Returns the key blocks in the text, or null if there are none or if they can't be read as keys.
     */
    @Nullable
    @WorkerThread
    public static String getReadableKeyBlocks(@NonNull String text) {
        String keyBlocks = PgpHelper.getArmoredKeyBlocks(text);
        if (keyBlocks == null) {
            return null;
        }
        try {
            UncachedKeyRing.decodeFromData(keyBlocks.getBytes());
            return keyBlocks;
        } catch (PgpGeneralException | IOException e) {
            return null;
        }
    }
}
