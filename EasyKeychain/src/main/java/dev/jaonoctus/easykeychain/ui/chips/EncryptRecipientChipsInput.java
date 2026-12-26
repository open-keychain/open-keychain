package dev.jaonoctus.easykeychain.ui.chips;


import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import android.content.Context;
import android.text.InputFilter;
import android.util.AttributeSet;

import org.sufficientlysecure.materialchips.ChipsInput;
import org.sufficientlysecure.materialchips.adapter.FilterableAdapter.FilterableItem;
import dev.jaonoctus.easykeychain.model.UnifiedKeyInfo;
import dev.jaonoctus.easykeychain.pgp.PgpHelper;
import dev.jaonoctus.easykeychain.ui.chips.EncryptRecipientChipsInput.EncryptRecipientChip;


public class EncryptRecipientChipsInput extends ChipsInput<EncryptRecipientChip> {
    // keys to select as soon as they show up in the data
    private final Set<Long> pendingKeyIds = new LinkedHashSet<>();
    private EncryptRecipientChipAdapter chipsAdapter;
    private OnKeyBlockEnteredListener onKeyBlockEnteredListener;

    public EncryptRecipientChipsInput(Context context) {
        super(context);
        init();
    }

    public EncryptRecipientChipsInput(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        chipsAdapter = new EncryptRecipientChipAdapter(getContext(), this);
        setChipsAdapter(chipsAdapter);
        interceptKeyBlocks();
    }

    /**
     * Hands armored keys to the listener instead of entering them as text. This is an input filter because
     * those see everything that is inserted, whether by a paste or by the keyboard. It must come first:
     * Android cuts the text of single line fields to 5000 characters with a filter of its own.
     */
    private void interceptKeyBlocks() {
        InputFilter[] filters = getEditText().getFilters();
        InputFilter[] newFilters = new InputFilter[filters.length + 1];
        newFilters[0] = (source, start, end, dest, dstart, dend) -> {
            if (onKeyBlockEnteredListener == null) {
                return null;
            }
            String keyBlocks = PgpHelper.getArmoredKeyBlocks(source.subSequence(start, end));
            if (keyBlocks == null) {
                return null;
            }
            post(() -> onKeyBlockEnteredListener.onKeyBlockEntered(keyBlocks));
            return "";
        };
        System.arraycopy(filters, 0, newFilters, 1, filters.length);
        getEditText().setFilters(newFilters);
    }

    public void setOnKeyBlockEnteredListener(OnKeyBlockEnteredListener listener) {
        this.onKeyBlockEnteredListener = listener;
    }

    public void setData(List<EncryptRecipientChip> keyInfoChips) {
        EncryptRecipientDropdownAdapter chipDropdownAdapter = new EncryptRecipientDropdownAdapter(getContext(), keyInfoChips);
        setChipDropdownAdapter(chipDropdownAdapter);

        for (EncryptRecipientChip keyInfoChip : keyInfoChips) {
            if (pendingKeyIds.remove(keyInfoChip.getId())) {
                chipsAdapter.addChip(keyInfoChip);
            }
        }
    }

    /**
     * Selects the given keys the next time {@link #setData} is called with them.
     */
    public void setPreSelectedKeyIds(long[] preselectedEncryptionKeyIds) {
        for (long keyId : preselectedEncryptionKeyIds) {
            pendingKeyIds.add(keyId);
        }
    }

    public interface OnKeyBlockEnteredListener {
        void onKeyBlockEntered(String keyBlocks);
    }

    public static class EncryptRecipientChip implements FilterableItem {
        public final UnifiedKeyInfo keyInfo;

        EncryptRecipientChip(UnifiedKeyInfo keyInfo) {
            this.keyInfo = keyInfo;
        }

        @Override
        public long getId() {
            return keyInfo.master_key_id();
        }

        @Override
        public boolean isKeptForConstraint(CharSequence constraint) {
            return keyInfo.uidSearchString().contains(constraint);
        }

        // the same key is a different object after the data was reloaded
        @Override
        public boolean equals(Object o) {
            return o instanceof EncryptRecipientChip && ((EncryptRecipientChip) o).getId() == getId();
        }

        @Override
        public int hashCode() {
            return Long.hashCode(getId());
        }
    }

    public static EncryptRecipientChip chipFromUnifiedKeyInfo(UnifiedKeyInfo keyInfo) {
        return new EncryptRecipientChip(keyInfo);
    }
}
