package app.kliq.lite.android.privategroup.reveal;

import android.view.View;
import android.widget.ImageView;

import app.kliq.lite.R;
import app.kliq.lite.android.contact.OnContactClickListener;
import app.kliq.lite.android.contactselection.BaseSelectableContactHolder;
import org.briarproject.nullsafety.NotNullByDefault;

import javax.annotation.Nullable;

import androidx.annotation.UiThread;

import static app.kliq.lite.android.privategroup.VisibilityHelper.getVisibilityIcon;
import static app.kliq.lite.android.privategroup.VisibilityHelper.getVisibilityString;
import static app.kliq.lite.android.util.UiUtils.GREY_OUT;
import static app.kliq.lite.android.util.UiUtils.getContactDisplayName;

@UiThread
@NotNullByDefault
class RevealableContactViewHolder
		extends BaseSelectableContactHolder<RevealableContactItem> {

	private final ImageView icon;

	RevealableContactViewHolder(View v) {
		super(v);

		icon = v.findViewById(R.id.visibilityView);
	}

	@Override
	protected void bind(RevealableContactItem item, @Nullable
			OnContactClickListener<RevealableContactItem> listener) {
		super.bind(item, listener);

		icon.setImageResource(getVisibilityIcon(item.getVisibility()));
		info.setText(
				getVisibilityString(info.getContext(), item.getVisibility(),
						getContactDisplayName(item.getContact())));
	}

	@Override
	protected void grayOutItem(boolean gray) {
		super.grayOutItem(gray);
		float alpha = gray ? GREY_OUT : 1f;
		icon.setAlpha(alpha);
	}

}
