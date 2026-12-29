package org.briarproject.briar.android.blog;

import android.content.Intent;
import android.os.Bundle;
import android.net.Uri;
import android.view.View;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument;
import org.briarproject.bramble.api.lifecycle.IoExecutor;
import java.util.concurrent.Executor;
import java.io.IOException;
import android.text.SpannableStringBuilder;
import android.view.MenuItem;
import android.widget.ProgressBar;

import com.google.android.material.snackbar.Snackbar;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.identity.IdentityManager;
import org.briarproject.bramble.api.identity.LocalAuthor;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.briar.R;
import org.briarproject.briar.android.activity.ActivityComponent;
import org.briarproject.briar.android.activity.BriarActivity;
import org.briarproject.briar.android.view.TextInputView;
import org.briarproject.briar.android.view.TextSendController;
import org.briarproject.briar.android.view.TextSendController.SendListener;
import org.briarproject.briar.api.android.AndroidNotificationManager;
import org.briarproject.briar.api.attachment.AttachmentHeader;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.BlogPost;
import org.briarproject.briar.api.blog.BlogPostFactory;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.security.GeneralSecurityException;
import java.util.List;
import java.util.logging.Logger;

import javax.inject.Inject;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import static android.text.util.Linkify.WEB_URLS;
import static android.text.util.Linkify.addLinks;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static androidx.core.text.HtmlCompat.TO_HTML_PARAGRAPH_LINES_INDIVIDUAL;
import static androidx.core.text.HtmlCompat.toHtml;
import static com.google.android.material.snackbar.BaseTransientBottomBar.LENGTH_SHORT;
import static java.util.logging.Level.WARNING;
import static org.briarproject.bramble.util.LogUtils.logException;
import static org.briarproject.bramble.util.StringUtils.toUtf8;
import static org.briarproject.briar.android.view.TextSendController.SendState;
import static org.briarproject.briar.android.view.TextSendController.SendState.SENT;
import static org.briarproject.briar.api.blog.BlogConstants.MAX_BLOG_POST_TEXT_LENGTH;
import static org.briarproject.briar.util.HtmlUtils.cleanArticle;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class WriteBlogPostActivity extends BriarActivity
		implements SendListener {

	private static final Logger LOG =
			Logger.getLogger(WriteBlogPostActivity.class.getName());

	@Inject
	AndroidNotificationManager notificationManager;

	@Inject @IoExecutor Executor io;
	private Button pick;
	private ImageView preview;
	private View controls;
	private BlogMedia media;
	private int audioStart = -1;
	private final ActivityResultLauncher<String[]> picker =
			registerForActivityResult(new OpenDocument(), this::select);
	private TextInputView input;
	private ProgressBar progressBar;

	// Fields that are accessed from background threads must be volatile
	private volatile GroupId groupId;
	@Inject
	volatile IdentityManager identityManager;
	@Inject
	volatile BlogPostFactory blogPostFactory;
	@Inject
	volatile BlogManager blogManager;

	@Override
	public void onCreate(@Nullable Bundle state) {
		super.onCreate(state);

		Intent i = getIntent();
		byte[] b = i.getByteArrayExtra(GROUP_ID);
		if (b == null) throw new IllegalStateException("No Group in intent.");
		groupId = new GroupId(b);

		setContentView(R.layout.activity_write_blog_post);
		setUpCustomToolbar(false);

		input = findViewById(R.id.textInput);
		TextSendController sendController =
				new TextSendController(input, this, false) {
					@Override
					protected boolean canSendEmptyText() {
						return media != null;
					}
				};
		input.setSendController(sendController);
		input.setMaxTextLength(MAX_BLOG_POST_TEXT_LENGTH);
		input.setReady(true);

		progressBar = findViewById(R.id.progressBar);
		controls = findViewById(R.id.mediaControls);
		preview = findViewById(R.id.mediaPreview);
		pick = findViewById(R.id.blogPick);
		pick.setOnClickListener(v -> {
			if (media != null) showSelection(null);
			else picker.launch(new String[]{"image/*", "video/mp4", "audio/mpeg"});
		});
		if (state != null) {
			audioStart = state.getInt("audioStart", -1);
			select(state.getParcelable("mediaUri"));
		}
	}

	@Override
	protected void onSaveInstanceState(Bundle state) {
		super.onSaveInstanceState(state);
		if (media != null) {
			state.putParcelable("mediaUri", media.uri);
			state.putInt("audioStart", audioStart);
		}
	}

	private void select(@Nullable Uri uri) {
		if (uri == null) return;
		if (audioStart < 0 &&
				"audio/mpeg".equals(getContentResolver().getType(uri))) {
			chooseStart(uri);
			return;
		}
		int start = audioStart;
		pick.setEnabled(false);
		input.setReady(false);
		io.execute(() -> {
			try {
				BlogMedia selected = start < 0 ? BlogMedia.read(this, uri)
						: BlogMedia.readAudio(this, uri, start);
				runOnUiThreadUnlessDestroyed(() -> {
					showSelection(selected);
					if (selected.video) new androidx.appcompat.app.AlertDialog.Builder(this)
							.setMessage(R.string.blog_metadata)
							.setPositiveButton(android.R.string.ok, null).show();
				});
			} catch (IOException | RuntimeException e) {
				runOnUiThreadUnlessDestroyed(() -> {
					showSelection(null);
					Toast.makeText(this, R.string.blog_invalid, Toast.LENGTH_LONG).show();
				});
			}
		});
	}

	private void chooseStart(Uri uri) {
		EditText seconds = new EditText(this);
		seconds.setInputType(InputType.TYPE_CLASS_NUMBER);
		seconds.setText("0");
		new androidx.appcompat.app.AlertDialog.Builder(this)
				.setTitle(R.string.blog_clip_start)
				.setView(seconds)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					try {
						audioStart = Integer.parseInt(seconds.getText().toString());
					} catch (NumberFormatException e) {
						audioStart = 0;
					}
					select(uri);
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private void showSelection(@Nullable BlogMedia selected) {
		if (selected == null) audioStart = -1;
		media = selected;
		preview.setVisibility(media == null ? GONE : VISIBLE);
		preview.setMinimumHeight(96);
		preview.setMinimumWidth(96);
		if (media != null && media.mime.startsWith("audio/"))
			preview.setImageResource(android.R.drawable.ic_media_play);
		else preview.setImageBitmap(media == null ? null : media.preview);
		preview.setOnClickListener(media == null ? null : v -> media.show(this));
		pick.setText(media == null ? R.string.blog_pick : R.string.blog_remove);
		pick.setEnabled(true);
		input.setReady(true);
	}

	@Override
	public void onStart() {
		super.onStart();
		notificationManager.blockNotification(groupId);
	}

	@Override
	public void onStop() {
		super.onStop();
		notificationManager.unblockNotification(groupId);
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		if (item.getItemId() == android.R.id.home) {
			onBackPressed();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	@Override
	public void injectActivity(ActivityComponent component) {
		component.inject(this);
	}

	@Override
	public LiveData<SendState> onSendClick(@Nullable String text,
			List<AttachmentHeader> headers, long expectedAutoDeleteTimer) {
		if (text == null) text = "";

		SpannableStringBuilder ssb = SpannableStringBuilder.valueOf(text);
		addLinks(ssb, WEB_URLS);
		String html = cleanArticle(toHtml(ssb,
				TO_HTML_PARAGRAPH_LINES_INDIVIDUAL));

		int textLength = toUtf8(html).length;
		if (textLength > MAX_BLOG_POST_TEXT_LENGTH - (media == null ? 0 : 6000)) {
			Snackbar.make(input, R.string.text_too_long, LENGTH_SHORT).show();
			return new MutableLiveData<>(null);
		}

		// hide publish button, show progress bar
		input.hideSoftKeyboard();
		input.setVisibility(GONE);
		progressBar.setVisibility(VISIBLE);

		controls.setVisibility(GONE);
		MutableLiveData<SendState> result = new MutableLiveData<>();
		storePost(html, media, result);
		return result;
	}

	private void storePost(String text, @Nullable BlogMedia attachment,
			MutableLiveData<SendState> result) {
		runOnDbThread(() -> {
			long timestamp = System.currentTimeMillis();
			try {
				LocalAuthor author = identityManager.getLocalAuthor();
				if (attachment == null) {
					BlogPost p = blogPostFactory.createBlogPost(groupId,
							timestamp, null, author, text);
					blogManager.addLocalPost(p);
				} else {
					blogManager.addLocalMediaPost(groupId, timestamp, author,
							text, attachment.mime, attachment.data);
				}
				result.postValue(SENT);
				postPublished();
			} catch (DbException | GeneralSecurityException
					| FormatException | IllegalArgumentException e) {
				logException(LOG, WARNING, e);
				result.postValue(SendState.ERROR);
				postFailedToPublish();
			}
		});
	}

	private void postPublished() {
		runOnUiThreadUnlessDestroyed(() -> {
			setResult(RESULT_OK);
			supportFinishAfterTransition();
		});
	}

	private void postFailedToPublish() {
		runOnUiThreadUnlessDestroyed(() -> {
			// hide progress bar, show publish button
			progressBar.setVisibility(GONE);
			input.setVisibility(VISIBLE);
			controls.setVisibility(VISIBLE);
		});
	}
}
