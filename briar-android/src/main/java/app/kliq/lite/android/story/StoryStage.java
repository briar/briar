package app.kliq.lite.android.story;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.briarproject.briar.api.blog.StoryData;
import org.briarproject.nullsafety.NotNullByDefault;

import java.io.IOException;

import javax.annotation.Nullable;

import de.hdodenhof.circleimageview.CircleImageView;

/**
 * Shows a story: the picture or video, the music sticker and the music.
 */
@NotNullByDefault
class StoryStage extends FrameLayout {

	private static final int PICTURE_MS = 7000;

	@Nullable
	private MediaPlayer music, video;
	@Nullable
	private ObjectAnimator spin;
	@Nullable
	private View sticker;
	@Nullable
	private StoryData story;
	@Nullable
	private Runnable onFinished;
	private final Runnable finish = () -> {
		if (onFinished != null) onFinished.run();
	};

	StoryStage(Context ctx) {
		super(ctx);
		setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
				new int[] {0xff0c2141, 0xff1359ae, 0xff00695f}));
		setLayoutDirection(LAYOUT_DIRECTION_LOCALE);
	}

	void show(StoryData s, boolean editable, @Nullable Runnable finished) {
		release();
		story = s;
		onFinished = finished;
		if (s.visualType == StoryData.IMAGE) {
			ImageView image = new ImageView(getContext());
			image.setBackgroundColor(Color.BLACK);
			image.setImageBitmap(StoryFiles.decode(s.visual, 1280));
			addView(image, new LayoutParams(-1, -1));
		} else if (s.visualType == StoryData.VIDEO) {
			addVideo(s);
		}
		if (s.audio.length > 0) {
			addSticker(s, editable);
			startMusic(s.audio);
		} else if (s.visualType == StoryData.IMAGE) {
			postDelayed(finish, PICTURE_MS);
		}
	}

	/** Stops the story from moving on by itself. */
	void holdOpen() {
		onFinished = null;
		if (music != null) music.setLooping(true);
		removeCallbacks(finish);
	}

	void release() {
		removeCallbacks(finish);
		if (spin != null) spin.cancel();
		if (music != null) music.release();
		if (video != null) video.release();
		spin = null;
		music = null;
		video = null;
		sticker = null;
		onFinished = null;
		removeAllViews();
	}

	private void startMusic(byte[] data) {
		MediaPlayer player = new MediaPlayer();
		try {
			StoryFiles.setData(getContext(), player, data);
			player.setOnCompletionListener(mp -> post(finish));
			player.setOnErrorListener((mp, what, extra) -> true);
			player.prepare();
			player.start();
			music = player;
		} catch (IOException | RuntimeException e) {
			player.release();
		}
	}

	private void addVideo(StoryData s) {
		TextureView texture = new TextureView(getContext());
		addView(texture, new LayoutParams(-1, -1, Gravity.CENTER));
		MediaPlayer player = new MediaPlayer();
		try {
			StoryFiles.setData(getContext(), player, s.visual);
		} catch (IOException | RuntimeException e) {
			player.release();
			return;
		}
		video = player;
		boolean hasMusic = s.audio.length > 0;
		if (hasMusic) {
			player.setVolume(0, 0);
			player.setLooping(true);
		} else {
			player.setOnCompletionListener(mp -> post(finish));
		}
		player.setOnErrorListener((mp, what, extra) -> true);
		player.setOnVideoSizeChangedListener((mp, w, h) -> {
			if (w <= 0 || h <= 0 || getWidth() == 0) return;
			float scale = Math.min(getWidth() / (float) w,
					getHeight() / (float) h);
			texture.setLayoutParams(new LayoutParams((int) (w * scale),
					(int) (h * scale), Gravity.CENTER));
		});
		player.setOnPreparedListener(mp -> {
			if (video == mp) mp.start();
		});
		texture.setSurfaceTextureListener(
				new TextureView.SurfaceTextureListener() {
					private boolean preparing;

					@Override
					public void onSurfaceTextureAvailable(SurfaceTexture t,
							int w, int h) {
						if (video != player) return;
						Surface surface = new Surface(t);
						player.setSurface(surface);
						surface.release();
						if (!preparing) {
							preparing = true;
							player.prepareAsync();
						}
					}

					@Override
					public void onSurfaceTextureSizeChanged(SurfaceTexture t,
							int w, int h) {
					}

					@Override
					public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
						if (video == player) player.setSurface(null);
						return true;
					}

					@Override
					public void onSurfaceTextureUpdated(SurfaceTexture t) {
					}
				});
	}

	private void addSticker(StoryData s, boolean editable) {
		float dp = getResources().getDisplayMetrics().density;
		LinearLayout box = new LinearLayout(getContext());
		box.setGravity(Gravity.CENTER_VERTICAL);
		int pad = (int) (8 * dp);
		box.setPadding(pad, pad, pad, pad);
		GradientDrawable background = new GradientDrawable();
		background.setColor(0xe6ffffff);
		background.setCornerRadius(14 * dp);
		box.setBackground(background);

		CircleImageView cover = new CircleImageView(getContext());
		Bitmap art = s.cover.length == 0 ? null :
				StoryFiles.decode(s.cover, 256);
		if (art != null) cover.setImageBitmap(art);
		else cover.setImageResource(android.R.drawable.ic_media_play);
		cover.setCircleBackgroundColor(Color.DKGRAY);
		box.addView(cover,
				new LinearLayout.LayoutParams((int) (48 * dp), (int) (48 * dp)));

		TextView text = new TextView(getContext());
		text.setText("♫ " + s.title + "\n" + s.artist);
		text.setTextColor(0xff102644);
		text.setTextDirection(TEXT_DIRECTION_FIRST_STRONG);
		text.setMaxLines(2);
		text.setMaxWidth((int) (170 * dp));
		text.setPadding(pad, 0, pad, 0);
		box.addView(text);

		box.setScaleX(s.scale);
		box.setScaleY(s.scale);
		addView(box, new LayoutParams(-2, -2));
		sticker = box;

		spin = ObjectAnimator.ofFloat(cover, View.ROTATION, 0f, 360f);
		spin.setDuration(4000);
		spin.setRepeatCount(ValueAnimator.INFINITE);
		spin.setInterpolator(new LinearInterpolator());
		spin.start();

		if (editable) enableEditing(box, s);
	}

	@SuppressLint("ClickableViewAccessibility")
	private void enableEditing(View box, StoryData s) {
		ScaleGestureDetector pinch = new ScaleGestureDetector(getContext(),
				new ScaleGestureDetector.SimpleOnScaleGestureListener() {
					@Override
					public boolean onScale(ScaleGestureDetector d) {
						s.scale = Math.max(0.5f, Math.min(2f,
								s.scale * d.getScaleFactor()));
						box.setScaleX(s.scale);
						box.setScaleY(s.scale);
						return true;
					}
				});
		// The whole stage handles touches, so a pinch doesn't need to start
		// on the sticker
		float[] last = new float[2];
		int[] pointer = {-1};
		setOnTouchListener((v, e) -> {
			pinch.onTouchEvent(e);
			int action = e.getActionMasked();
			if (action == MotionEvent.ACTION_DOWN) {
				getParent().requestDisallowInterceptTouchEvent(true);
			}
			int id = e.getPointerId(0);
			if (action == MotionEvent.ACTION_MOVE && !pinch.isInProgress()
					&& pointer[0] == id) {
				s.x = Math.max(0f, Math.min(1f,
						s.x + (e.getX() - last[0]) / getWidth()));
				s.y = Math.max(0f, Math.min(1f,
						s.y + (e.getY() - last[1]) / getHeight()));
				placeSticker();
			}
			pointer[0] = id;
			last[0] = e.getX();
			last[1] = e.getY();
			return true;
		});
	}

	private void placeSticker() {
		if (sticker == null || story == null) return;
		sticker.setTranslationX(
				story.x * getWidth() - sticker.getWidth() / 2f);
		sticker.setTranslationY(
				story.y * getHeight() - sticker.getHeight() / 2f);
	}

	@Override
	protected void onLayout(boolean changed, int l, int t, int r, int b) {
		super.onLayout(changed, l, t, r, b);
		placeSticker();
	}

	@Override
	protected void onMeasure(int widthSpec, int heightSpec) {
		// Same 9:16 canvas on every screen, so the sticker stays in place
		int w = MeasureSpec.getSize(widthSpec);
		int h = MeasureSpec.getSize(heightSpec);
		if (h == 0 || w * 16 < h * 9) h = w * 16 / 9;
		else w = h * 9 / 16;
		super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
				MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
	}
}
