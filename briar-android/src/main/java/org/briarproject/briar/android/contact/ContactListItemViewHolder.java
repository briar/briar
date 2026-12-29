package org.briarproject.briar.android.contact;

import android.view.View;
import android.widget.TextView;

import org.briarproject.briar.R;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.Locale;

import javax.annotation.Nullable;

import androidx.annotation.UiThread;
import de.hdodenhof.circleimageview.CircleImageView;

import static org.briarproject.briar.android.util.UiUtils.formatDate;

@UiThread
@NotNullByDefault
class ContactListItemViewHolder extends ContactItemViewHolder<ContactListItem> {

	private final TextView unread;
	private final TextView date;

	private final CircleImageView picture;

	ContactListItemViewHolder(View v) {
		super(v);
		picture = v.findViewById(R.id.avatarView);
		unread = v.findViewById(R.id.unreadCountView);
		date = v.findViewById(R.id.dateView);
	}

	/**
	 * A ring marks a story, grey once viewed, and tapping the picture opens
	 * it.
	 */
	void bindStory(@Nullable Runnable open, boolean unseen) {
		float dp = picture.getResources().getDisplayMetrics().density;
		if (open == null) {
			picture.setBorderWidth((int) dp);
			picture.setBorderColor(0xff808080);
			picture.setOnClickListener(null);
			picture.setClickable(false);
		} else {
			picture.setBorderWidth((int) (3 * dp));
			picture.setBorderColor(unseen ? 0xffe1306c : 0xffb0b0b0);
			picture.setOnClickListener(v -> open.run());
		}
	}

	@Override
	protected void bind(ContactListItem item, @Nullable
			OnContactClickListener<ContactListItem> listener) {
		super.bind(item, listener);

		// unread count
		int unreadCount = item.getUnreadCount();
		if (unreadCount > 0) {
			unread.setText(
					String.format(Locale.getDefault(), "%d", unreadCount));
			unread.setVisibility(View.VISIBLE);
		} else {
			unread.setVisibility(View.INVISIBLE);
		}

		// date of last message
		if (item.isEmpty()) {
			date.setText(R.string.date_no_private_messages);
		} else {
			long timestamp = item.getTimestamp();
			date.setText(formatDate(date.getContext(), timestamp));
		}
	}

}
