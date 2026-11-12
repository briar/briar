package org.briarproject.briar.android.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.briarproject.briar.R;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.Locale;

import javax.annotation.Nullable;

import androidx.annotation.UiThread;

@UiThread
@NotNullByDefault
public class UnreadMessageButton extends FrameLayout {

	private final static int UP = 0, DOWN = 1;

	private final FloatingActionButton fab;
	private final TextView unread;

	public UnreadMessageButton(Context context) {
		this(context, null);
	}

	public UnreadMessageButton(Context context, @Nullable AttributeSet attrs) {
		this(context, attrs, 0);
	}

	public UnreadMessageButton(Context context, @Nullable AttributeSet attrs,
			int defStyleAttr) {
		super(context, attrs, defStyleAttr);

		LayoutInflater inflater = (LayoutInflater) context
				.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
		inflater.inflate(R.layout.unread_message_button, this, true);

		fab = findViewById(R.id.fab);
		unread = findViewById(R.id.unreadCountView);

		TypedArray attributes = context.obtainStyledAttributes(attrs,
				R.styleable.UnreadMessageButton);
		int direction = attributes
				.getInteger(R.styleable.UnreadMessageButton_direction, DOWN);
		setDirection(direction);
		attributes.recycle();

		if (!isInEditMode()) setUnreadCount(0);
	}

	private void setDirection(int direction) {
		if (direction == UP) {
			fab.setImageResource(R.drawable.chevron_up_white);
		} else if (direction == DOWN) {
			fab.setImageResource(R.drawable.chevron_down_white);
		} else {
			throw new IllegalArgumentException();
		}
	}

	@Override
	public void setOnClickListener(@Nullable OnClickListener l) {
		fab.setOnClickListener(l);
	}

	@Override
	public void setOnLongClickListener(@Nullable OnLongClickListener l) {
		fab.setOnLongClickListener(l);
	}

	public void setUnreadCount(int count) {
		setUnreadCount(count, false);
	}

	public void setUnreadCount(int count, boolean alwaysShow) {
		if (count == 0 && !alwaysShow) fab.hide();
		else fab.show();
		if (count == 0) {
			unread.setVisibility(INVISIBLE);
		} else {
			unread.setVisibility(VISIBLE);
			unread.setText(String.format(Locale.getDefault(), "%d", count));
		}
	}

}
