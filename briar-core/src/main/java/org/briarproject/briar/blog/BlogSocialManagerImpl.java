package org.briarproject.briar.blog;

import java.util.Arrays;
import org.briarproject.briar.api.blog.BlogPostHeader;
import org.briarproject.briar.api.blog.event.BlogCommentReceivedEvent;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_COMMENT_ID;
import static org.briarproject.briar.blog.BlogSocialConstants.TYPE_EDIT;
import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.client.BdfIncomingMessageHook;
import org.briarproject.bramble.api.client.ClientHelper;
import org.briarproject.bramble.api.contact.Contact;
import org.briarproject.bramble.api.contact.ContactId;
import org.briarproject.bramble.api.data.BdfDictionary;
import org.briarproject.bramble.api.data.BdfEntry;
import org.briarproject.bramble.api.data.BdfList;
import org.briarproject.bramble.api.data.MetadataParser;
import org.briarproject.bramble.api.db.DatabaseComponent;
import org.briarproject.bramble.api.db.DatabaseExecutor;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.db.Transaction;
import org.briarproject.bramble.api.event.Event;
import org.briarproject.bramble.api.event.EventListener;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.bramble.api.identity.IdentityManager;
import org.briarproject.bramble.api.identity.LocalAuthor;
import org.briarproject.bramble.api.lifecycle.LifecycleManager.LifecycleState;
import org.briarproject.bramble.api.lifecycle.event.LifecycleEvent;
import org.briarproject.bramble.api.sync.Group;
import org.briarproject.bramble.api.sync.Group.Visibility;
import org.briarproject.bramble.api.sync.GroupFactory;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.Message;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.api.sync.event.GroupAddedEvent;
import org.briarproject.bramble.api.sync.event.GroupVisibilityUpdatedEvent;
import org.briarproject.bramble.api.system.Clock;
import org.briarproject.bramble.api.versioning.ClientVersioningManager;
import org.briarproject.bramble.api.versioning.ClientVersioningManager.ClientVersioningHook;
import org.briarproject.briar.api.blog.Blog;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.BlogManager.RemoveBlogHook;
import org.briarproject.briar.api.blog.BlogSocialManager;
import org.briarproject.briar.api.blog.PostSocial;
import org.briarproject.briar.api.blog.event.BlogSocialChangedEvent;
import org.briarproject.nullsafety.NotNullByDefault;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

import javax.inject.Inject;

import static java.lang.Math.max;
import static java.util.logging.Level.WARNING;
import static java.util.logging.Logger.getLogger;
import static org.briarproject.bramble.api.sync.validation.IncomingMessageHook.DeliveryAction.ACCEPT_SHARE;
import static org.briarproject.bramble.util.LogUtils.logException;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_AUTHOR;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_LIKED;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TARGET;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TEXT;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TIMESTAMP;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TYPE;
import static org.briarproject.briar.blog.BlogSocialConstants.SIGNING_LABEL;
import static org.briarproject.briar.blog.BlogSocialConstants.TYPE_COMMENT;
import static org.briarproject.briar.blog.BlogSocialConstants.TYPE_LIKE;

@NotNullByDefault
class BlogSocialManagerImpl extends BdfIncomingMessageHook implements
		BlogSocialManager, ClientVersioningHook, RemoveBlogHook,
		EventListener {

	private static final Logger LOG =
			getLogger(BlogSocialManagerImpl.class.getName());

	private final IdentityManager identityManager;
	private final BlogManager blogManager;
	private final GroupFactory groupFactory;
	private final ClientVersioningManager clientVersioningManager;
	private final Clock clock;
	private final Executor dbExecutor;

	@Inject
	BlogSocialManagerImpl(DatabaseComponent db, ClientHelper clientHelper,
			MetadataParser metadataParser, IdentityManager identityManager,
			BlogManager blogManager, GroupFactory groupFactory,
			ClientVersioningManager clientVersioningManager, Clock clock,
			@DatabaseExecutor Executor dbExecutor) {
		super(db, clientHelper, metadataParser);
		this.identityManager = identityManager;
		this.blogManager = blogManager;
		this.groupFactory = groupFactory;
		this.clientVersioningManager = clientVersioningManager;
		this.clock = clock;
		this.dbExecutor = dbExecutor;
	}

	@Override
	protected DeliveryAction incomingMessage(Transaction txn, Message m,
			BdfList body, BdfDictionary meta)
			throws DbException, FormatException {
		txn.attach(new BlogSocialChangedEvent(meta.getInt(KEY_TYPE) != TYPE_LIKE));
		if (meta.getInt(KEY_TYPE) == TYPE_COMMENT) notifyComment(txn, m, meta);
		return ACCEPT_SHARE;
	}

	private void notifyComment(Transaction txn, Message m, BdfDictionary meta)
			throws DbException, FormatException {
		Author us = identityManager.getLocalAuthor(txn);
		Author author = clientHelper.parseAndValidateAuthor(
				meta.getList(KEY_AUTHOR));
		if (author.equals(us)) return;
		for (Blog b : blogManager.getBlogs(txn)) {
			if (!getSocialGroup(b.getGroup()).getId().equals(m.getGroupId())) {
				continue;
			}
			byte[] target = meta.getRaw(KEY_TARGET);
			boolean concernsUs = b.getAuthor().equals(us);
			if (!concernsUs) {
				BdfDictionary query = BdfDictionary.of(
						new BdfEntry(KEY_TARGET, target));
				for (BdfDictionary d : clientHelper
						.getMessageMetadataAsDictionary(txn, m.getGroupId(),
								query).values()) {
					if (d.getInt(KEY_TYPE) == TYPE_COMMENT &&
							us.equals(clientHelper.parseAndValidateAuthor(
									d.getList(KEY_AUTHOR)))) {
						concernsUs = true;
					}
				}
			}
			if (!concernsUs) return;
			// Find the post in this blog that the comment is about
			for (BlogPostHeader h : blogManager.getPostHeaders(txn, b.getId())) {
				if (Arrays.equals(target, getTarget(txn, h.getId()))) {
					txn.attach(new BlogCommentReceivedEvent(b.getId(),
							h.getId()));
					return;
				}
			}
		}
	}

	@Override
	public void eventOccurred(Event e) {
		boolean sync = false;
		if (e instanceof LifecycleEvent) {
			sync = ((LifecycleEvent) e).getLifecycleState() ==
					LifecycleState.RUNNING;
		} else if (e instanceof GroupAddedEvent) {
			sync = ((GroupAddedEvent) e).getGroup().getClientId()
					.equals(BlogManager.CLIENT_ID);
		} else if (e instanceof GroupVisibilityUpdatedEvent) {
			// Setting an unchanged visibility raises no event, so this
			// does not loop
			sync = true;
		}
		if (sync) {
			dbExecutor.execute(() -> {
				try {
					db.transaction(false, this::syncAll);
				} catch (DbException ex) {
					logException(LOG, WARNING, ex);
				}
			});
		}
	}

	private void syncAll(Transaction txn) throws DbException {
		for (Blog b : blogManager.getBlogs(txn)) {
			Group social = getSocialGroup(b.getGroup());
			db.addGroup(txn, social); // Does nothing if the group exists
			for (Contact c : db.getContacts(txn)) {
				Visibility client = clientVersioningManager.getClientVisibility(
						txn, c.getId(), CLIENT_ID, MAJOR_VERSION);
				share(txn, c.getId(), b.getId(), social.getId(), client);
			}
		}
	}

	// Share the companion group with exactly the contacts who have the blog
	private void share(Transaction txn, ContactId c, GroupId blogId,
			GroupId socialId, Visibility client) throws DbException {
		Visibility blog = db.getGroupVisibility(txn, c, blogId);
		db.setGroupVisibility(txn, c, socialId, Visibility.min(blog, client));
	}

	@Override
	public void onClientVisibilityChanging(Transaction txn, Contact c,
			Visibility v) throws DbException {
		for (Blog b : blogManager.getBlogs(txn)) {
			Group social = getSocialGroup(b.getGroup());
			db.addGroup(txn, social);
			share(txn, c.getId(), b.getId(), social.getId(), v);
		}
	}

	@Override
	public void removingBlog(Transaction txn, Blog b) throws DbException {
		Group social = getSocialGroup(b.getGroup());
		if (db.containsGroup(txn, social.getId())) db.removeGroup(txn, social);
	}

	private Group getSocialGroup(Group blogGroup) {
		return groupFactory.createGroup(CLIENT_ID, MAJOR_VERSION,
				blogGroup.getDescriptor());
	}

	// A reblogged post is identified by the ID of the original post
	private byte[] getTarget(Transaction txn, MessageId postId)
			throws DbException, FormatException {
		return clientHelper.getMessageMetadataAsDictionary(txn, postId)
				.getRaw("originalMessageId", postId.getBytes());
	}

	@Override
	public PostSocial getPostSocial(GroupId blogId, MessageId postId)
			throws DbException {
		return db.transactionWithResult(true, txn -> {
			try {
				return load(txn, blogId, postId);
			} catch (FormatException e) {
				throw new DbException(e);
			}
		});
	}

	private PostSocial load(Transaction txn, GroupId blogId, MessageId postId)
			throws DbException, FormatException {
		Group social = getSocialGroup(db.getGroup(txn, blogId));
		List<PostSocial.Comment> comments = new ArrayList<>();
		if (!db.containsGroup(txn, social.getId())) {
			return new PostSocial(0, false, comments);
		}
		BdfDictionary query = BdfDictionary.of(
				new BdfEntry(KEY_TARGET, getTarget(txn, postId)));
		// The newest like message of each author wins
		Map<Author, BdfDictionary> likes = new HashMap<>();
		Map<MessageId, BdfDictionary> added = new HashMap<>();
		List<BdfDictionary> edits = new ArrayList<>();
		for (Map.Entry<MessageId, BdfDictionary> entry : clientHelper
				.getMessageMetadataAsDictionary(txn, social.getId(), query)
				.entrySet()) {
			BdfDictionary d = entry.getValue();
			int type = d.getInt(KEY_TYPE);
			if (type == TYPE_COMMENT) {
				added.put(entry.getKey(), d);
			} else if (type == TYPE_EDIT) {
				edits.add(d);
			} else {
				Author a = clientHelper.parseAndValidateAuthor(
						d.getList(KEY_AUTHOR));
				BdfDictionary old = likes.get(a);
				if (old == null || old.getLong(KEY_TIMESTAMP) <
						d.getLong(KEY_TIMESTAMP)) {
					likes.put(a, d);
				}
			}
		}
		Author us = identityManager.getLocalAuthor(txn);
		for (Map.Entry<MessageId, BdfDictionary> entry : added.entrySet()) {
			BdfDictionary d = entry.getValue();
			Author a = clientHelper.parseAndValidateAuthor(
					d.getList(KEY_AUTHOR));
			String text = d.getString(KEY_TEXT);
			boolean edited = false, deleted = false;
			long latest = 0;
			for (BdfDictionary e : edits) {
				// Only the author of a comment can change it
				if (!entry.getKey().equals(
						new MessageId(e.getRaw(KEY_COMMENT_ID))) ||
						!a.equals(clientHelper.parseAndValidateAuthor(
								e.getList(KEY_AUTHOR)))) {
					continue;
				}
				String newText = e.getString(KEY_TEXT);
				if (newText.isEmpty()) {
					deleted = true;
				} else if (e.getLong(KEY_TIMESTAMP) > latest) {
					latest = e.getLong(KEY_TIMESTAMP);
					text = newText;
					edited = true;
				}
			}
			if (!deleted) {
				comments.add(new PostSocial.Comment(entry.getKey(), a, text,
						d.getLong(KEY_TIMESTAMP), a.equals(us), edited));
			}
		}
		int count = 0;
		boolean likedByUs = false;
		for (Map.Entry<Author, BdfDictionary> e : likes.entrySet()) {
			if (!e.getValue().getBoolean(KEY_LIKED)) continue;
			count++;
			if (e.getKey().equals(us)) likedByUs = true;
		}
		Collections.sort(comments, (a, b) ->
				Long.compare(a.getTimestamp(), b.getTimestamp()));
		return new PostSocial(count, likedByUs, comments);
	}

	@Override
	public void toggleLike(GroupId blogId, MessageId postId)
			throws DbException {
		db.transaction(false, txn -> {
			try {
				boolean liked = !load(txn, blogId, postId).isLikedByUs();
				// Must be newer than our previous like message
				add(txn, blogId, postId, TYPE_LIKE, liked);
			} catch (FormatException e) {
				throw new DbException(e);
			}
		});
	}

	@Override
	public void addComment(GroupId blogId, MessageId postId, String text)
			throws DbException {
		String trimmed = checkText(text);
		db.transaction(false, txn -> {
			try {
				add(txn, blogId, postId, TYPE_COMMENT, trimmed);
			} catch (FormatException e) {
				throw new DbException(e);
			}
		});
	}

	@Override
	public void editComment(GroupId blogId, MessageId postId,
			MessageId commentId, String text) throws DbException {
		change(blogId, postId, commentId, checkText(text));
	}

	@Override
	public void deleteComment(GroupId blogId, MessageId postId,
			MessageId commentId) throws DbException {
		change(blogId, postId, commentId, "");
	}

	private String checkText(String text) {
		String trimmed = text.trim();
		int length = trimmed.getBytes(java.nio.charset.Charset.forName("UTF-8"))
				.length;
		if (length == 0 || length > MAX_COMMENT_LENGTH) {
			throw new IllegalArgumentException();
		}
		return trimmed;
	}

	private void change(GroupId blogId, MessageId postId, MessageId commentId,
			String text) throws DbException {
		db.transaction(false, txn -> {
			try {
				boolean ours = false;
				for (PostSocial.Comment c :
						load(txn, blogId, postId).getComments()) {
					if (c.getId().equals(commentId) && c.isOurs()) ours = true;
				}
				if (!ours) throw new DbException();
				add(txn, blogId, postId, TYPE_EDIT,
						BdfList.of(commentId, text));
			} catch (FormatException e) {
				throw new DbException(e);
			}
		});
	}

	private void add(Transaction txn, GroupId blogId, MessageId postId,
			int type, Object content) throws DbException, FormatException {
		Group blog = db.getGroup(txn, blogId);
		Group social = getSocialGroup(blog);
		db.addGroup(txn, social);
		for (Contact c : db.getContacts(txn)) {
			share(txn, c.getId(), blogId, social.getId(),
					clientVersioningManager.getClientVisibility(txn, c.getId(),
							CLIENT_ID, MAJOR_VERSION));
		}
		byte[] target = getTarget(txn, postId);
		LocalAuthor author = identityManager.getLocalAuthor(txn);
		BdfList authorList = clientHelper.toList(author);
		long time = clock.currentTimeMillis();
		// A newer like or edit must have a later timestamp than older ones
		if (type != TYPE_COMMENT) {
			BdfDictionary query = BdfDictionary.of(
					new BdfEntry(KEY_TARGET, target));
			for (BdfDictionary d : clientHelper.getMessageMetadataAsDictionary(
					txn, social.getId(), query).values()) {
				if (d.getInt(KEY_TYPE) == type) {
					time = max(time, d.getLong(KEY_TIMESTAMP) + 1);
				}
			}
		}
		byte[] sig;
		try {
			sig = clientHelper.sign(SIGNING_LABEL, BdfList.of(social.getId(),
					time, type, target, authorList, content),
					author.getPrivateKey());
		} catch (GeneralSecurityException e) {
			throw new DbException(e);
		}
		Message m = clientHelper.createMessage(social.getId(), time,
				BdfList.of(type, target, authorList, content, sig));
		BdfDictionary meta = new BdfDictionary();
		meta.put(KEY_TYPE, type);
		meta.put(KEY_TARGET, target);
		meta.put(KEY_AUTHOR, authorList);
		meta.put(KEY_TIMESTAMP, time);
		if (type == TYPE_EDIT) {
			BdfList edit = (BdfList) content;
			meta.put(KEY_COMMENT_ID, edit.getRaw(0));
			meta.put(KEY_TEXT, edit.getString(1));
		} else {
			meta.put(type == TYPE_LIKE ? KEY_LIKED : KEY_TEXT, content);
		}
		clientHelper.addLocalMessage(txn, m, meta, true, false);
		txn.attach(new BlogSocialChangedEvent(type != TYPE_LIKE));
	}
}
