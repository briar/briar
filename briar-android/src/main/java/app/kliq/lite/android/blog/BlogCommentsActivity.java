package app.kliq.lite.android.blog;

import androidx.appcompat.app.AlertDialog;
import app.kliq.lite.api.android.AndroidNotificationManager;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.briarproject.bramble.api.db.DatabaseExecutor;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.event.Event;
import org.briarproject.bramble.api.event.EventBus;
import org.briarproject.bramble.api.event.EventListener;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.briar.api.blog.BlogSocialManager;
import org.briarproject.briar.api.blog.PostSocial;
import org.briarproject.briar.api.blog.event.BlogSocialChangedEvent;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.nio.charset.Charset;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

import javax.annotation.Nullable;
import javax.inject.Inject;

import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.activity.BriarActivity;

import static java.util.logging.Level.WARNING;
import static java.util.logging.Logger.getLogger;
import static org.briarproject.bramble.util.LogUtils.logException;
import static app.kliq.lite.android.blog.BlogPostFragment.POST_ID;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class BlogCommentsActivity extends BriarActivity
		implements EventListener {

	private static final Logger LOG =
			getLogger(BlogCommentsActivity.class.getName());

	@Inject
	BlogSocialManager blogSocialManager;
	@Inject
	EventBus eventBus;
	@Inject
	AndroidNotificationManager notificationManager;
	@Inject
	@DatabaseExecutor
	Executor dbExecutor;

	private GroupId blogId;
	private MessageId postId;
	private LinearLayout comments;
	// Only touch these flags on the UI thread. Keep at most one read in flight.
	private boolean active, loading, dirty;
	private EditText input;

	@Override
	public void injectActivity(ActivityComponent component) {
		component.inject(this);
	}

	@Override
	public void onCreate(@Nullable Bundle state) {
		super.onCreate(state);
		Intent intent = getIntent();
		byte[] g = intent.getByteArrayExtra(GROUP_ID);
		byte[] p = intent.getByteArrayExtra(POST_ID);
		if (g == null || p == null) throw new IllegalArgumentException();
		blogId = new GroupId(g);
		postId = new MessageId(p);
		setContentView(R.layout.activity_blog_comments);
		setTitle(R.string.blog_comments_title);
		comments = findViewById(R.id.comments);
		input = findViewById(R.id.commentInput);
		findViewById(R.id.commentSend).setOnClickListener(v -> send());
	}

	@Override
	public void onStart() {
		super.onStart();
		active = true;
		eventBus.addListener(this);
		notificationManager.blockBlogCommentNotification(postId);
		load();
	}

	@Override
	public void onStop() {
		super.onStop();
		active = false;
		eventBus.removeListener(this);
		notificationManager.unblockBlogCommentNotification(postId);
	}

	@Override
	public void eventOccurred(Event e) {
		if (e instanceof BlogSocialChangedEvent &&
				((BlogSocialChangedEvent) e).commentsChanged()) runOnUiThread(this::load);
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		if (item.getItemId() == android.R.id.home) {
			onBackPressed();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	private void load() {
		if (!active) return;
		if (loading) {
			dirty = true;
			return;
		}
		loading = true;
		dirty = false;
		dbExecutor.execute(() -> {
			try {
				PostSocial s = blogSocialManager.getPostSocial(blogId, postId);
				runOnUiThread(() -> {
					if (active) show(s);
				});
			} catch (DbException e) {
				logException(LOG, WARNING, e);
			} finally {
				runOnUiThread(() -> {
					loading = false;
					if (dirty) load();
				});
			}
		});
	}

	private void show(PostSocial social) {
		comments.removeAllViews();
		if (social.getComments().isEmpty()) {
			addLine(getString(R.string.blog_no_comments));
		}
		for (PostSocial.Comment c : social.getComments()) {
			CharSequence date =
					DateUtils.getRelativeTimeSpanString(c.getTimestamp());
			String edited = c.isEdited() ?
					" · " + getString(R.string.blog_comment_edited) : "";
			TextView v = addLine(c.getAuthor().getName() + " · " + date +
					edited + "\n" + c.getText());
			if (c.isOurs()) {
				v.setTextIsSelectable(false);
				v.setOnClickListener(view -> showActions(c));
			}
		}
	}

	private TextView addLine(String text) {
		TextView v = new TextView(this);
		int pad = getResources()
				.getDimensionPixelSize(R.dimen.listitem_vertical_margin);
		v.setPadding(pad, pad, pad, pad);
		v.setText(text);
		v.setTextIsSelectable(true);
		comments.addView(v);
		return v;
	}

	private void showActions(PostSocial.Comment c) {
		String[] actions = {getString(R.string.blog_comment_edit),
				getString(R.string.blog_comment_delete)};
		new AlertDialog.Builder(this, R.style.BriarDialogTheme)
				.setItems(actions, (d, which) -> {
					if (which == 0) edit(c);
					else confirmDelete(c);
				})
				.show();
	}

	private void edit(PostSocial.Comment c) {
		EditText field = new EditText(this);
		field.setText(c.getText());
		new AlertDialog.Builder(this, R.style.BriarDialogTheme)
				.setTitle(R.string.blog_comment_edit)
				.setView(field)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					String text = field.getText().toString().trim();
					if (!isValid(text)) return;
					change(() -> blogSocialManager.editComment(blogId, postId,
							c.getId(), text));
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private void confirmDelete(PostSocial.Comment c) {
		new AlertDialog.Builder(this, R.style.BriarDialogTheme)
				.setMessage(R.string.blog_comment_delete_confirm)
				.setPositiveButton(R.string.blog_comment_delete, (d, w) ->
						change(() -> blogSocialManager.deleteComment(blogId,
								postId, c.getId())))
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private interface Change {
		void run() throws DbException;
	}

	private void change(Change change) {
		dbExecutor.execute(() -> {
			try {
				change.run();
			} catch (DbException e) {
				logException(LOG, WARNING, e);
			}
		});
	}

	private boolean isValid(String text) {
		if (text.isEmpty()) return false;
		if (text.getBytes(Charset.forName("UTF-8")).length
				> BlogSocialManager.MAX_COMMENT_LENGTH) {
			Toast.makeText(this, R.string.blog_comment_too_long,
					Toast.LENGTH_SHORT).show();
			return false;
		}
		return true;
	}

	private void send() {
		String text = input.getText().toString().trim();
		if (!isValid(text)) return;
		input.setText("");
		dbExecutor.execute(() -> {
			try {
				blogSocialManager.addComment(blogId, postId, text);
			} catch (DbException e) {
				logException(LOG, WARNING, e);
				runOnUiThread(() -> input.setText(text));
			}
		});
	}
}
