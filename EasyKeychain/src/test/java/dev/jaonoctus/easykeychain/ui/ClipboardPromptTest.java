package dev.jaonoctus.easykeychain.ui;


import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.nispok.snackbar.SnackbarManager;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import dev.jaonoctus.easykeychain.KeychainTestRunner;
import dev.jaonoctus.easykeychain.R;
import dev.jaonoctus.easykeychain.daos.KeyWritableRepository;
import dev.jaonoctus.easykeychain.operations.results.OperationResult;
import dev.jaonoctus.easykeychain.operations.results.OperationResult.OperationLog;
import dev.jaonoctus.easykeychain.operations.results.SignEncryptResult;
import dev.jaonoctus.easykeychain.pgp.PgpMarkerObfuscator;
import dev.jaonoctus.easykeychain.pgp.UncachedKeyRing;
import dev.jaonoctus.easykeychain.ui.util.ClipboardChecker;
import dev.jaonoctus.easykeychain.util.Preferences;
import dev.jaonoctus.easykeychain.util.ShareKeyHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;


/** Opens the real screens to check what they offer to do with the clipboard. */
@RunWith(KeychainTestRunner.class)
public class ClipboardPromptTest {
    private static final String KEY_PROMPT = "Found key data in clipboard!";
    private static final String MESSAGE_PROMPT = "Found PGP message in clipboard!";

    private final Application application = RuntimeEnvironment.getApplication();
    private ActivityController<? extends FragmentActivity> controller;

    public static class KeyListHost extends FragmentActivity {
        @Override
        protected void onCreate(Bundle savedInstanceState) {
            setTheme(R.style.Theme_Keychain_Light);
            super.onCreate(savedInstanceState);
            getSupportFragmentManager().beginTransaction()
                    .add(android.R.id.content, new KeyListFragment()).commitNow();
        }
    }

    @Before
    public void setUp() {
        // forget the clips of the previous test
        ClipboardChecker checker = ReflectionHelpers.getStaticField(KeyListFragment.class, "clipboardChecker");
        ReflectionHelpers.setField(checker, "lastTimestamp", 0L);
        ReflectionHelpers.setField(checker, "lastTextHash", null);
        ReflectionHelpers.<Set<Integer>>getStaticField(ClipboardChecker.class, "ownTextHashes").clear();
        // a snackbar of the previous test would have to be dismissed first
        ReflectionHelpers.setStaticField(SnackbarManager.class, "snackbarReference", null);
    }

    @Test
    public void key_isOfferedOnlyOnceTheWindowHasFocus() {
        copyInOtherApp(readKey("eddsa-sample-1-pub.asc"));

        openKeyListWithoutFocus();
        assertNoPrompt();

        gainFocus();
        waitForText(KEY_PROMPT);
    }

    @Test
    public void key_isOfferedWhenComingBackFromAnotherApp() {
        openKeyList();
        assertNoPrompt();

        leaveApp();
        copyInOtherApp(readKey("eddsa-sample-1-pub.asc"));
        controller.restart().start().resume();
        idle();
        assertNoPrompt();

        gainFocus();
        waitForText(KEY_PROMPT);
    }

    @Test
    public void key_opensImportWithTheKey() {
        copyInOtherApp(readKey("eddsa-sample-1-pub.asc"));
        openKeyList();

        click(waitForText("View"));

        assertImportStarted();
    }

    @Test
    public void message_opensDecrypt() {
        assertDecryptOffered(readKey("cv25519-encrypted.asc"));
    }

    @Test
    public void obfuscatedMessage_opensDecrypt() {
        String obfuscated = PgpMarkerObfuscator.obfuscate(readKey("cv25519-encrypted.asc"));
        assertTrue(PgpMarkerObfuscator.isObfuscated(obfuscated));
        assertDecryptOffered(obfuscated);
    }

    @Test
    public void otherText_isNotOffered() {
        copyInOtherApp("just some text");
        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void sameClip_isNotOfferedAgain() {
        copyInOtherApp(readKey("eddsa-sample-1-pub.asc"));
        openKeyList();
        waitForText(KEY_PROMPT);

        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void keyCopiedFromThisApp_isNotOffered() throws Exception {
        UncachedKeyRing key = UncachedKeyRing.decodeFromData(readKey("eddsa-sample-1-pub.asc").getBytes());
        KeyWritableRepository.create(application).savePublicKeyRing(key);
        openKeyList();

        ShareKeyHelper.shareKeyToClipboard(controller.get(), key.getMasterKeyId());
        idle();
        assertTrue(getClipboardText().contains("BEGIN PGP PUBLIC KEY BLOCK"));

        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void messageCopiedFromThisApp_isNotOffered() {
        encryptAndCopy(false);
        assertTrue(getClipboardText().contains("BEGIN PGP MESSAGE"));

        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void obfuscatedMessageCopiedFromThisApp_isNotOffered() {
        encryptAndCopy(true);
        assertTrue(PgpMarkerObfuscator.isObfuscated(getClipboardText()));

        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void messageCopiedInTheShareSheet_isNotOffered() {
        String shared = encryptAndShare(false);
        copyInOtherApp(shared);

        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void obfuscatedMessageCopiedInTheShareSheet_isNotOffered() {
        String shared = encryptAndShare(true);
        assertTrue(PgpMarkerObfuscator.isObfuscated(shared));
        copyInOtherApp(shared);

        openKeyList();
        assertNoPrompt();
    }

    @Test
    public void menuButton_opensImportWithTheKey() {
        openKeyList();
        copyInOtherApp(readKey("mailvelope_07_no_key_flags.asc"));

        click(controller.get().findViewById(R.id.fab_add_clipboard));

        assertImportStarted();
    }

    @Test
    public void menuButton_withoutKeyShowsErrorAndStays() {
        openKeyList();
        copyInOtherApp("just some text");

        click(controller.get().findViewById(R.id.fab_add_clipboard));

        waitForText(application.getString(R.string.error_clipboard_bad));
        assertNull(shadowOf(application).getNextStartedActivity());
    }

    @Test
    public void importFromFileScreen_offersKey() {
        copyInOtherApp(readKey("eddsa-sample-1-pub.asc"));
        Intent intent = new Intent(application, ImportKeysActivity.class)
                .setAction(ImportKeysActivity.ACTION_IMPORT_KEY_FROM_FILE);

        controller = Robolectric.buildActivity(ImportKeysActivity.class, intent).setup();
        gainFocus();

        waitForText(KEY_PROMPT);
    }

    private void assertDecryptOffered(String message) {
        copyInOtherApp(message);
        openKeyList();
        waitForText(MESSAGE_PROMPT);
        assertNull(findText(KEY_PROMPT));

        click(waitForText("Decrypt"));

        Intent intent = shadowOf(application).getNextStartedActivity();
        assertEquals(DecryptActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals(DecryptActivity.ACTION_DECRYPT_FROM_CLIPBOARD, intent.getAction());
        ClipData clip = intent.getParcelableExtra(DecryptActivity.EXTRA_CLIPDATA);
        assertEquals(message, clip.getItemAt(0).getText().toString());
    }

    private void assertImportStarted() {
        Intent intent = shadowOf(application).getNextStartedActivity();
        assertEquals(ImportKeysActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals(ImportKeysActivity.ACTION_IMPORT_KEY_FROM_CLIPBOARD, intent.getAction());
        String keyBlocks = new String(intent.getByteArrayExtra(ImportKeysActivity.EXTRA_KEY_BYTES));
        assertTrue(keyBlocks.startsWith("-----BEGIN PGP PUBLIC KEY BLOCK-----"));
    }

    private void assertNoPrompt() {
        assertNull(findText(KEY_PROMPT));
        assertNull(findText(MESSAGE_PROMPT));
    }

    private void openKeyListWithoutFocus() {
        controller = Robolectric.buildActivity(KeyListHost.class).create().start().resume().visible();
        idle();
    }

    private void openKeyList() {
        openKeyListWithoutFocus();
        gainFocus();
    }

    private void gainFocus() {
        controller.windowFocusChanged(true);
        idle();
    }

    private void leaveApp() {
        controller.windowFocusChanged(false);
        controller.pause().stop();
    }

    private void encryptAndCopy(boolean obfuscate) {
        finishEncryption(obfuscate, false);
    }

    private String encryptAndShare(boolean obfuscate) {
        finishEncryption(obfuscate, true);
        Intent chooser = shadowOf(application).getNextStartedActivity();
        Intent sendIntent = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        return sendIntent.getStringExtra(Intent.EXTRA_TEXT);
    }

    private void finishEncryption(boolean obfuscate, boolean share) {
        Preferences.getPreferences(application).setTextObfuscatePgpMarkers(obfuscate);
        ActivityController<EncryptTextActivity> encryptController =
                Robolectric.buildActivity(EncryptTextActivity.class, new Intent()).setup();
        EncryptTextFragment fragment = null;
        for (Fragment candidate : encryptController.get().getSupportFragmentManager().getFragments()) {
            if (candidate instanceof EncryptTextFragment) {
                fragment = (EncryptTextFragment) candidate;
            }
        }
        assertNotNull(fragment);

        // skip the encryption itself, what matters is how the result leaves the app
        ReflectionHelpers.setField(fragment, "mShareAfterEncrypt", share);
        fragment.onQueuedOperationSuccess(new SignEncryptResult(OperationResult.RESULT_OK, new OperationLog(),
                new ArrayList<>(), readKey("cv25519-encrypted.asc").getBytes()));
        idle();
    }

    private void copyInOtherApp(String text) {
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 1000);
        getClipboard().setPrimaryClip(ClipData.newPlainText("", text));
    }

    private String getClipboardText() {
        return getClipboard().getPrimaryClip().getItemAt(0).getText().toString();
    }

    private ClipboardManager getClipboard() {
        return (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private void click(View view) {
        assertNotNull(view);
        view.performClick();
        idle();
    }

    /** Runs what is due on the main thread, including the results of background tasks. */
    private void idle() {
        ShadowLooper.idleMainLooper();
        CountDownLatch latch = new CountDownLatch(1);
        AsyncTask.SERIAL_EXECUTOR.execute(latch::countDown);
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
    }

    private View waitForText(String text) {
        for (int i = 0; i < 10; i++) {
            View view = findText(text);
            if (view != null) {
                return view;
            }
            ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS);
        }
        throw new AssertionError("\"" + text + "\" is not shown, but: "
                + getTexts(controller.get().getWindow().getDecorView()));
    }

    private View findText(String text) {
        return findText(controller.get().getWindow().getDecorView(), text);
    }

    private static View findText(View view, String text) {
        if (view instanceof TextView && text.equalsIgnoreCase(((TextView) view).getText().toString())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                View found = findText(((ViewGroup) view).getChildAt(i), text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static List<CharSequence> getTexts(View view) {
        List<CharSequence> texts = new ArrayList<>();
        if (view instanceof TextView) {
            texts.add(((TextView) view).getText());
        } else if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                texts.addAll(getTexts(((ViewGroup) view).getChildAt(i)));
            }
        }
        return texts;
    }

    private String readKey(String name) {
        try (Scanner scanner = new Scanner(getClass().getResourceAsStream("/test-keys/" + name), "UTF-8")) {
            return scanner.useDelimiter("\\A").next();
        }
    }
}
