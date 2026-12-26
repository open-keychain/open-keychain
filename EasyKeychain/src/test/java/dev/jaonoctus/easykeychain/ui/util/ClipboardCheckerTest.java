package dev.jaonoctus.easykeychain.ui.util;


import java.util.Scanner;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import dev.jaonoctus.easykeychain.KeychainTestRunner;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;


@RunWith(KeychainTestRunner.class)
public class ClipboardCheckerTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final ClipboardChecker finder = new ClipboardChecker();
    private ClipboardManager clipboard;

    @Before
    public void setUp() {
        clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    @Test
    public void clipIsReturnedOnlyOnce() {
        clipboard.setPrimaryClip(ClipData.newPlainText("", "one"));
        assertEquals("one", finder.getNewClipboardText(context));
        assertNull(finder.getNewClipboardText(context));

        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 1000);
        clipboard.setPrimaryClip(ClipData.newPlainText("", "two"));
        assertEquals("two", finder.getNewClipboardText(context));
        assertNull(finder.getNewClipboardText(context));
    }

    @Test
    public void clipIsReturnedOncePerInstance() {
        clipboard.setPrimaryClip(ClipData.newPlainText("", "one"));
        assertEquals("one", finder.getNewClipboardText(context));
        assertEquals("one", new ClipboardChecker().getNewClipboardText(context));
    }

    @Test
    public void unusableClipsAreIgnored() {
        assertNull(finder.getNewClipboardText(context));
        clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
        assertNull(finder.getNewClipboardText(context));
        clipboard.setPrimaryClip(ClipData.newIntent("", new Intent("some.action")));
        assertNull(finder.getNewClipboardText(context));
    }

    @Test
    public void clipMadeByThisAppIsIgnored() {
        ClipData clip = ClipData.newPlainText("", "key");
        ClipboardChecker.markAsOwn(clip);
        clipboard.setPrimaryClip(clip);
        assertNull(finder.getNewClipboardText(context));
    }

    @Test
    public void textSharedByThisAppIsIgnored() {
        ClipboardChecker.rememberOwnText("shared message");
        clipboard.setPrimaryClip(ClipData.newPlainText("", "shared message"));
        assertNull(finder.getNewClipboardText(context));
    }

    @Test
    public void readableKeysAreFound() {
        assertNotNull(ClipboardChecker.getReadableKeyBlocks(readKey("mailvelope_07_no_key_flags.asc")));
        assertNotNull(ClipboardChecker.getReadableKeyBlocks(readKey("eddsa-sample-1-pub.asc")));
        assertNotNull(ClipboardChecker.getReadableKeyBlocks(readKey("cv25519-key.sec.asc")));
        assertNotNull(ClipboardChecker.getReadableKeyBlocks(
                "Hi, here is my key:\n" + readKey("eddsa-sample-1-pub.asc") + "\nBye"));
    }

    @Test
    public void otherTextIsNoKey() {
        assertNull(ClipboardChecker.getReadableKeyBlocks("alice@example.com"));
        assertNull(ClipboardChecker.getReadableKeyBlocks("Look for -----BEGIN PGP PUBLIC KEY BLOCK-----"));
        assertNull(ClipboardChecker.getReadableKeyBlocks(
                "-----BEGIN PGP PUBLIC KEY BLOCK-----\n\nnot a key\n-----END PGP PUBLIC KEY BLOCK-----"));
    }

    private String readKey(String name) {
        try (Scanner scanner = new Scanner(getClass().getResourceAsStream("/test-keys/" + name), "UTF-8")) {
            return scanner.useDelimiter("\\A").next();
        }
    }
}
