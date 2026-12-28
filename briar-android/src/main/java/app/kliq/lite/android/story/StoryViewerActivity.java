package app.kliq.lite.android.story;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.contact.Contact;
import org.briarproject.bramble.api.contact.ContactId;
import org.briarproject.bramble.api.contact.ContactManager;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.db.TransactionManager;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.bramble.api.identity.IdentityManager;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.MessageId;
import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.activity.BriarActivity;
import org.briarproject.briar.api.autodelete.AutoDeleteManager;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.StoryData;
import org.briarproject.briar.api.conversation.ConversationManager;
import org.briarproject.briar.api.messaging.MessagingManager;
import org.briarproject.briar.api.messaging.PrivateMessageFactory;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;
import javax.inject.Inject;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class StoryViewerActivity extends BriarActivity {

	private static final String EXTRA_CONTACT = "briar.STORY_CONTACT";
	private static final String[] REACTIONS = {"❤️", "😂", "😮", "😢", "🔥"};

	@Inject
	volatile IdentityManager identityManager;
	@Inject
	volatile ContactManager contactManager;
	@Inject
	volatile BlogManager blogManager;
	@Inject
	volatile TransactionManager db;
	@Inject
	volatile MessagingManager messagingManager;
	@Inject
	volatile PrivateMessageFactory privateMessageFactory;
	@Inject
	volatile ConversationManager conversationManager;
	@Inject
	volatile AutoDeleteManager autoDeleteManager;

	private StoryStage stage;
	private TextView header;
	private List<MessageId> stories = Collections.emptyList();
	private int index = 0;
	// -1 means my own stories
	private int contact;
	@Nullable
	private StoryData current;
	private boolean started;

	/**
	 * @param c the contact whose stories to show, or null for your own
	 */
	public static Intent intent(Context ctx, @Nullable ContactId c) {
		Intent i = new Intent(ctx, StoryViewerActivity.class);
		i.putExtra(EXTRA_CONTACT, c == null ? -1 : c.getInt());
		return i;
	}

	@Override
	public void injectActivity(ActivityComponent component) {
		component.inject(this);
	}

	@Override
	public void onCreate(@Nullable Bundle state) {
		super.onCreate(state);
		contact = getIntent().getIntExtra(EXTRA_CONTACT, -1);
		if (state != null) index = state.getInt("index");

		LinearLayout root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setBackgroundColor(0xff0d141f);
		root.setFitsSystemWindows(true);

		header = new TextView(this);
		header.setTextColor(0xffffffff);
		int gap = getResources().getDimensionPixelSize(R.dimen.margin_medium);
		header.setTextSize(17);
		header.setBackgroundResource(R.drawable.klio_gradient);
		header.setPaddingRelative(2 * gap, 2 * gap, 2 * gap, 2 * gap);
		root.addView(header);

		FrameLayout frame = new FrameLayout(this);
		stage = new StoryStage(this);
		// Use the leading third for back in either layout direction.
		float[] downX = new float[1];
		stage.setOnTouchListener((v, e) -> {
			downX[0] = e.getX();
			return false;
		});
		stage.setOnClickListener(v -> {
			boolean rtl = v.getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL;
			float fromStart = rtl ? v.getWidth() - downX[0] : downX[0];
			move(fromStart < v.getWidth() / 3f ? -1 : 1);
		});
		frame.addView(stage, new FrameLayout.LayoutParams(-1, -1,
				Gravity.CENTER));
		root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
		if (contact != -1) addReplyBar(root);
		setContentView(root);
	}

	private void addReplyBar(LinearLayout root) {
		LinearLayout reactions = new LinearLayout(this);
		for (String emoji : REACTIONS) {
			Button b = new Button(this);
			b.setText(emoji);
			b.setBackgroundResource(android.R.color.transparent);
			b.setPadding(0, 0, 0, 0);
			b.setTextSize(22);
			b.setOnClickListener(v -> reply(emoji));
			reactions.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
		}
		root.addView(reactions);

		LinearLayout bar = new LinearLayout(this);
		EditText text = new EditText(this);
		text.setHint(R.string.story_reply);
		text.setTextColor(0xffffffff);
		text.setHintTextColor(0xffc1cfe3);
		int gap = getResources().getDimensionPixelSize(R.dimen.margin_medium);
		bar.setPadding(gap, 0, gap, gap);
		bar.setGravity(Gravity.CENTER_VERTICAL);
		text.setBackgroundResource(R.drawable.kliq_story_reply);
		text.setPaddingRelative(gap * 2, gap, gap * 2, gap);
		text.setMinHeight(getResources().getDimensionPixelSize(R.dimen.text_input_height));
		text.setMaxLines(4);
		text.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
		// Don't advance while typing
		text.setOnFocusChangeListener((v, focused) -> {
			if (focused) stage.holdOpen();
		});
		bar.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
		Button send = new Button(this);
		send.setText(R.string.send);
		send.setOnClickListener(v -> {
			String s = text.getText().toString().trim();
			if (s.isEmpty() || s.length() > 1000) return;
			text.setText("");
			reply(s);
		});
		bar.addView(send);
		root.addView(bar);
	}

	@Override
	public void onStart() {
		super.onStart();
		started = true;
		runOnDbThread(() -> {
			try {
				Author author = contact == -1 ?
						identityManager.getLocalAuthor() :
						contactManager.getContact(new ContactId(contact))
								.getAuthor();
				List<MessageId> ids = db.transactionWithResult(true,
						txn -> Stories.getActive(txn, blogManager, author));
				runOnUiThreadUnlessDestroyed(() -> {
					stories = ids;
					if (ids.isEmpty()) {
						toast(R.string.story_none);
						finish();
					} else {
						load(Math.min(index, ids.size() - 1));
					}
				});
			} catch (DbException e) {
				runOnUiThreadUnlessDestroyed(this::finish);
			}
		});
	}

	@Override
	public void onStop() {
		super.onStop();
		started = false;
		stage.release();
	}

	@Override
	protected void onSaveInstanceState(Bundle state) {
		super.onSaveInstanceState(state);
		state.putInt("index", index);
	}

	private void move(int step) {
		int next = index + step;
		if (next >= stories.size()) finish();
		else load(Math.max(0, next));
	}

	private void load(int i) {
		index = i;
		current = null;
		stage.release();
		MessageId id = stories.get(i);
		runOnDbThread(() -> {
			try {
				byte[] data = blogManager.getPostMedia(id);
				if (data == null) throw new FormatException();
				StoryData story = StoryData.decode(data);
				blogManager.setReadFlag(id, true);
				runOnUiThreadUnlessDestroyed(() -> {
					// The user may have moved on or left meanwhile
					if (index != i || !started) return;
					current = story;
					header.setText((i + 1) + " / " + stories.size());
					stage.show(story, false, () -> move(1));
				});
			} catch (DbException | FormatException e) {
				runOnUiThreadUnlessDestroyed(() ->
						toast(R.string.story_failed));
			}
		});
	}

	// Replies and reactions are private messages to the story's author
	private void reply(String text) {
		StoryData s = current;
		if (s == null) return;
		String about = s.title.isEmpty() ? "" : " (" + s.title + ")";
		String message = getString(R.string.story_reply_prefix) + about
				+ ": " + text;
		ContactId c = new ContactId(contact);
		runOnDbThread(() -> {
			try {
				db.transaction(false, txn -> {
					Contact to = contactManager.getContact(txn, c);
					GroupId g = messagingManager.getContactGroup(to).getId();
					long time = conversationManager
							.getTimestampForOutgoingMessage(txn, c);
					long timer = autoDeleteManager
							.getAutoDeleteTimer(txn, c, time);
					try {
						messagingManager.addLocalMessage(txn,
								privateMessageFactory.createPrivateMessage(g,
										time, message, Collections.emptyList(),
										timer));
					} catch (FormatException e) {
						throw new DbException(e);
					}
				});
				runOnUiThreadUnlessDestroyed(() ->
						toast(R.string.story_reply_sent));
			} catch (DbException e) {
				runOnUiThreadUnlessDestroyed(() ->
						toast(R.string.story_failed));
			}
		});
	}

	private void toast(int text) {
		Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
	}
}
