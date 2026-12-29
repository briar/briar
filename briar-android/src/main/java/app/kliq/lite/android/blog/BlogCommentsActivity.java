package app.kliq.lite.android.blog;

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
	@DatabaseExecutor
	Executor dbExecutor;

	private GroupId blogId;
	private MessageId postId;
	private LinearLayout comments;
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
		eventBus.addListener(this);
		load();
	}

	@Override
	public void onStop() {
		super.onStop();
		eventBus.removeListener(this);
	}

	@Override
	public void eventOccurred(Event e) {
		if (e instanceof BlogSocialChangedEvent) load();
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
		dbExecutor.execute(() -> {
			try {
				PostSocial s = blogSocialManager.getPostSocial(blogId, postId);
				runOnUiThread(() -> show(s));
			} catch (DbException e) {
				logException(LOG, WARNING, e);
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
			addLine(c.getAuthor().getName() + " · " + date + "\n"
					+ c.getText());
		}
	}

	private void addLine(String text) {
		TextView v = new TextView(this);
		int pad = getResources()
				.getDimensionPixelSize(R.dimen.listitem_vertical_margin);
		v.setPadding(pad, pad, pad, pad);
		v.setText(text);
		v.setTextIsSelectable(true);
		comments.addView(v);
	}

	private void send() {
		String text = input.getText().toString().trim();
		if (text.isEmpty()) return;
		if (text.getBytes(Charset.forName("UTF-8")).length
				> BlogSocialManager.MAX_COMMENT_LENGTH) {
			Toast.makeText(this, R.string.blog_comment_too_long,
					Toast.LENGTH_SHORT).show();
			return;
		}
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
