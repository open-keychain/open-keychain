/*
 * Copyright (C) 2017 Schürmann & Breitmoser GbR
 *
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

package dev.jaonoctus.easykeychain.ui;


import java.io.IOException;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import dev.jaonoctus.easykeychain.R;
import dev.jaonoctus.easykeychain.keyimport.processing.BytesLoaderState;
import dev.jaonoctus.easykeychain.keyimport.processing.ImportKeysListener;
import dev.jaonoctus.easykeychain.ui.util.ClipboardChecker;
import dev.jaonoctus.easykeychain.ui.util.Notify;
import dev.jaonoctus.easykeychain.ui.util.Notify.Style;
import dev.jaonoctus.easykeychain.ui.util.PermissionsUtil;
import dev.jaonoctus.easykeychain.ui.util.WindowFocusObserver;
import dev.jaonoctus.easykeychain.util.FileHelper;
import timber.log.Timber;

public class ImportKeysFileFragment extends Fragment {

    private Activity mActivity;
    private ImportKeysListener mCallback;

    private final ClipboardChecker clipboardChecker = new ClipboardChecker();

    private Uri mCurrentUri;

    private static final int REQUEST_CODE_FILE = 0x00007003;

    /**
     * Creates new instance of this fragment
     */
    public static ImportKeysFileFragment newInstance() {
        ImportKeysFileFragment frag = new ImportKeysFileFragment();

        Bundle args = new Bundle();

        frag.setArguments(args);
        return frag;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowFocusObserver.observe(this, this::checkClipboardForKeys);
    }

    @Override
    public View onCreateView(LayoutInflater i, ViewGroup c, Bundle savedInstanceState) {
        setHasOptionsMenu(true);
        return null;
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);

        try {
            mCallback = (ImportKeysListener) context;
        } catch (ClassCastException e) {
            throw new ClassCastException(context.toString()
                    + " must implement ImportKeysListener");
        }

        mActivity = (Activity) context;
    }

    @Override
    public void onCreateOptionsMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.import_keys_file_fragment, menu);

        super.onCreateOptionsMenu(menu, inflater);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.menu_import_keys_file_open) {
            // open .asc or .gpg files
            // setting it to text/plain prevents Cyanogenmod's file manager from selecting asc
            // or gpg types!
            FileHelper.openDocument(ImportKeysFileFragment.this, "*/*", false, REQUEST_CODE_FILE);
            return true;
        } else if (itemId == R.id.menu_import_keys_file_paste) {
            importFromClipboard();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    private void importFromClipboard() {
        String keyBlocks = ClipboardChecker.getKeyBlocksOrNotify(mActivity);
        if (keyBlocks != null) {
            loadKeyBlocks(keyBlocks);
        }
    }

    private void loadKeyBlocks(String keyBlocks) {
        mCallback.loadKeys(new BytesLoaderState(keyBlocks.getBytes(), null));
    }

    private void checkClipboardForKeys() {
        String clipboardText = clipboardChecker.getNewClipboardText(mActivity);
        if (clipboardText == null) {
            return;
        }

        new AsyncTask<Void, Void, String>() {
            @Override
            protected String doInBackground(Void... voids) {
                return ClipboardChecker.getReadableKeyBlocks(clipboardText);
            }

            @Override
            protected void onPostExecute(String keyBlocks) {
                if (keyBlocks != null && isAdded()) {
                    Notify.create(mActivity, R.string.snack_keylist_clipboard_title, Notify.LENGTH_INDEFINITE,
                            Style.OK, () -> loadKeyBlocks(keyBlocks),
                            R.string.snack_keylist_clipboard_action).show();
                }
            }
        }.execute();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        switch (requestCode) {
            case REQUEST_CODE_FILE: {
                if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                    mCurrentUri = data.getData();

                    if (PermissionsUtil.checkAndRequestReadPermission(this, mCurrentUri)) {
                        startImportingKeys();
                    }
                }
                break;
            }
            default:
                super.onActivityResult(requestCode, resultCode, data);
        }
    }

    private void startImportingKeys() {
        boolean isEncrypted;
        try {
            isEncrypted = FileHelper.isEncryptedFile(mActivity, mCurrentUri);
        } catch (IOException e) {
            Timber.e(e, "Error opening file");

            Notify.create(mActivity, R.string.error_bad_data, Style.ERROR).show();
            return;
        }

        if (isEncrypted) {
            Intent intent = new Intent(mActivity, DecryptActivity.class);
            intent.setAction(Intent.ACTION_VIEW);
            intent.setData(mCurrentUri);
            startActivity(intent);
        } else {
            mCallback.loadKeys(new BytesLoaderState(null, mCurrentUri));
        }
    }


    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {

        if (PermissionsUtil.checkReadPermissionResult(mActivity, requestCode, grantResults)) {
            startImportingKeys();
        } else {
            mActivity.setResult(Activity.RESULT_CANCELED);
            mActivity.finish();
        }
    }

}
