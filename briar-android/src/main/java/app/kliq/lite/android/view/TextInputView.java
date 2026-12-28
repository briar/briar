package app.kliq.lite.android.view;

import android.view.View;
import android.animation.LayoutTransition;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Rect;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import app.kliq.lite.R;
import app.kliq.lite.android.view.EmojiTextInputView.OnKeyboardShownListener;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import androidx.annotation.LayoutRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.UiThread;

import static android.content.Context.LAYOUT_INFLATER_SERVICE;
import static java.util.Objects.requireNonNull;

@UiThread
@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class TextInputView extends LinearLayout {

	@Nullable TextSendController textSendController;
	final EmojiTextInputView textInput;
	private final ImageButton voiceButton;

	public TextInputView(Context context) { this(context, null); }
	public TextInputView(Context context, @Nullable AttributeSet attrs) { this(context, attrs, 0); }

	public TextInputView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
		setSaveEnabled(true);
		setOrientation(VERTICAL);
		setLayoutTransition(new LayoutTransition());
		LayoutInflater inflater = (LayoutInflater) requireNonNull(context.getSystemService(LAYOUT_INFLATER_SERVICE));
		inflater.inflate(getLayout(), this, true);
		TypedArray attributes = context.obtainStyledAttributes(attrs, R.styleable.TextInputView);
		String hint = attributes.getString(R.styleable.TextInputView_hint);
		boolean allowEmptyText = attributes.getBoolean(R.styleable.TextInputView_allowEmptyText, false);
		attributes.recycle();
		textInput = findViewById(R.id.emojiTextInput);
		voiceButton = findViewById(R.id.voiceButton);
		textInput.setAllowEmptyText(allowEmptyText);
		if (hint != null) textInput.setHint(hint);
	}

	@LayoutRes protected int getLayout() { return R.layout.text_input_view; }

	@Nullable @Override protected Parcelable onSaveInstanceState() {
		Parcelable superState = super.onSaveInstanceState();
		if (textSendController != null) superState = textSendController.onSaveInstanceState(superState);
		return superState;
	}

	@Override protected void onRestoreInstanceState(Parcelable state) {
		if (textSendController != null) super.onRestoreInstanceState(textSendController.onRestoreInstanceState(state));
		else super.onRestoreInstanceState(state);
	}

	public <T extends TextSendController> void setSendController(T controller) {
		textSendController = controller;
		textInput.setTextInputListener(textSendController);
	}
	public void setOnVoiceClickListener(@Nullable OnClickListener listener) { voiceButton.setOnClickListener(listener); }
	public void setVoiceRecording(boolean recording) {
		voiceButton.setImageResource(recording ? android.R.drawable.ic_media_pause : android.R.drawable.ic_btn_speak_now);
		voiceButton.setContentDescription(getContext().getString(recording ?
				R.string.kliq_voice_send : R.string.kliq_voice_record));
	}
	View getVoiceButton() { return voiceButton; }
	public void showVoiceButton() { voiceButton.setVisibility(VISIBLE); }
	public void setVoiceEnabled(boolean enabled) { voiceButton.setEnabled(enabled); }
	@Override public void setEnabled(boolean enabled) { throw new RuntimeException("Use controllers to enable/disable"); }
	public void setReady(boolean ready) { requireNonNull(textSendController).setReady(ready); }
	@Override public boolean requestFocus(int direction, Rect previouslyFocusedRect) { return textInput.requestFocus(direction, previouslyFocusedRect); }
	EmojiTextInputView getEmojiTextInputView() { return textInput; }
	public void clearText() { textInput.clearText(); }
	public void setHint(@StringRes int res) { textInput.setHint(getContext().getString(res)); }
	public void setMaxTextLength(int maxLength) { textInput.setMaxLength(maxLength); }
	public boolean isKeyboardOpen() { return textInput.isKeyboardOpen(); }
	public void showSoftKeyboard() { textInput.showSoftKeyboard(); }
	public void hideSoftKeyboard() { textInput.hideSoftKeyboard(); }
	public void setOnKeyboardShownListener(@Nullable OnKeyboardShownListener listener) { textInput.setOnKeyboardShownListener(listener); }
}
