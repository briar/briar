package app.kliq.lite.android.threaded;

import androidx.annotation.Nullable;
import android.widget.ImageView;
import com.bumptech.glide.Glide;
import androidx.appcompat.app.AlertDialog;
import android.animation.Animator;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.text.util.Linkify;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.widget.TextView;

import org.briarproject.bramble.util.StringUtils;
import app.kliq.lite.R;
import app.kliq.lite.android.threaded.ThreadItemAdapter.ThreadItemListener;
import app.kliq.lite.android.view.AuthorView;
import org.briarproject.nullsafety.NotNullByDefault;

import androidx.annotation.CallSuper;
import androidx.annotation.UiThread;
import androidx.recyclerview.widget.RecyclerView;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.WindowManager.LayoutParams.FLAG_SECURE;
import static java.util.Objects.requireNonNull;
import static androidx.core.content.ContextCompat.getColor;
import static app.kliq.lite.android.util.UiUtils.makeLinksClickable;

@UiThread
@NotNullByDefault
public abstract class BaseThreadItemViewHolder<I extends ThreadItem>
		extends RecyclerView.ViewHolder {

	private final static int ANIMATION_DURATION = 5000;

	protected final TextView textView;
	// Null for layouts without images, such as join notices
	@Nullable
	private final ImageView imageView;
	private final ViewGroup layout;
	private final AuthorView author;

	public BaseThreadItemViewHolder(View v) {
		super(v);

		layout = v.findViewById(R.id.layout);
		textView = v.findViewById(R.id.text);
		imageView = v.findViewById(R.id.image);
		author = v.findViewById(R.id.author);
	}

	@CallSuper
	public void bind(I item, ThreadItemListener<I> listener) {
		textView.setText(StringUtils.trim(item.getText()));
		Linkify.addLinks(textView, Linkify.WEB_URLS);
		makeLinksClickable(textView, listener::onLinkClick);

		byte[] image = item.getImage();
		if (imageView != null) imageView.setContentDescription(
				getContext().getString(R.string.group_photo));
		if (imageView == null) {
			// Nothing to show
		} else if (image == null) {
			Glide.with(imageView).clear(imageView);
			imageView.setVisibility(GONE);
			imageView.setOnClickListener(null);
		} else if ("🎙".equals(item.getText()) && image.length >= 12 &&
				image[4] == 'f' && image[5] == 't' && image[6] == 'y' && image[7] == 'p') {
			Glide.with(imageView).clear(imageView);
			imageView.setVisibility(VISIBLE);
			imageView.setImageResource(android.R.drawable.ic_media_play);
			imageView.setContentDescription(getContext().getString(R.string.group_voice_play));
			imageView.setOnClickListener(v -> listener.onVoiceClick(image));
		} else {
			imageView.setVisibility(VISIBLE);
			Glide.with(imageView).load(image).into(imageView);
			imageView.setOnClickListener(v -> showImage(image));
		}
		author.setAuthor(item.getAuthor(), item.getAuthorInfo());
		author.setDate(item.getTimestamp());

		if (item.isHighlighted()) {
			layout.setActivated(true);
		} else if (!item.isRead()) {
			layout.setActivated(true);
			animateFadeOut();
		} else {
			layout.setActivated(false);
		}
	}

	private void showImage(byte[] image) {
		ImageView full = new ImageView(getContext());
		full.setAdjustViewBounds(true);
		AlertDialog dialog =
				new AlertDialog.Builder(getContext()).setView(full).create();
		requireNonNull(dialog.getWindow()).addFlags(FLAG_SECURE);
		Glide.with(full).load(image).into(full);
		dialog.show();
	}

	private void animateFadeOut() {
		setIsRecyclable(false);
		ValueAnimator anim = new ValueAnimator();
		int viewColor = getColor(getContext(), R.color.thread_item_highlight);
		anim.setIntValues(viewColor,
				getColor(getContext(), R.color.thread_item_background));
		anim.setEvaluator(new ArgbEvaluator());
		anim.setInterpolator(new AccelerateInterpolator());
		anim.addListener(new Animator.AnimatorListener() {
			@Override
			public void onAnimationStart(Animator animation) {
			}
			@Override
			public void onAnimationEnd(Animator animation) {
				layout.setBackgroundResource(
						R.drawable.list_item_thread_background);
				layout.setActivated(false);
				setIsRecyclable(true);
			}
			@Override
			public void onAnimationCancel(Animator animation) {
			}
			@Override
			public void onAnimationRepeat(Animator animation) {
			}
		});
		anim.addUpdateListener(valueAnimator -> layout.setBackgroundColor(
				(Integer) valueAnimator.getAnimatedValue()));
		anim.setDuration(ANIMATION_DURATION);
		anim.start();
	}

	protected Context getContext() {
		return textView.getContext();
	}

}
