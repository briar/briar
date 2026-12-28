package org.briarproject.briar.blog;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.client.BdfIncomingMessageHook;
import org.briarproject.bramble.api.cleanup.CleanupHook;
import org.briarproject.bramble.api.client.ClientHelper;
import org.briarproject.bramble.api.contact.Contact;
import org.briarproject.bramble.api.contact.ContactManager.ContactHook;
import org.briarproject.bramble.api.data.BdfDictionary;
import org.briarproject.bramble.api.data.BdfEntry;
import org.briarproject.bramble.api.data.BdfList;
import org.briarproject.bramble.api.data.MetadataParser;
import org.briarproject.bramble.api.db.DatabaseComponent;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.db.Transaction;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.bramble.api.identity.AuthorId;
import org.briarproject.bramble.api.identity.IdentityManager;
import org.briarproject.bramble.api.identity.LocalAuthor;
import org.briarproject.bramble.api.lifecycle.LifecycleManager.OpenDatabaseHook;
import org.briarproject.bramble.api.sync.Group;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.Message;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.api.system.Clock;
import org.briarproject.briar.api.blog.Blog;
import org.briarproject.briar.api.blog.BlogCommentHeader;
import org.briarproject.briar.api.blog.BlogFactory;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.BlogPost;
import org.briarproject.briar.api.blog.BlogPostFactory;
import org.briarproject.briar.api.blog.BlogPostHeader;
import org.briarproject.briar.api.blog.MessageType;
import org.briarproject.briar.api.blog.StoryData;
import org.briarproject.briar.api.blog.event.BlogPostAddedEvent;
import org.briarproject.briar.api.identity.AuthorInfo;
import org.briarproject.briar.api.identity.AuthorManager;
import org.briarproject.nullsafety.NotNullByDefault;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;
import javax.inject.Inject;

import static org.briarproject.bramble.api.sync.validation.IncomingMessageHook.DeliveryAction.ACCEPT_DO_NOT_SHARE;
import static org.briarproject.bramble.api.sync.validation.IncomingMessageHook.DeliveryAction.ACCEPT_SHARE;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_AUTHOR;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_COMMENT;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_ORIGINAL_MSG_ID;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_ORIGINAL_PARENT_MSG_ID;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_PARENT_MSG_ID;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_READ;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_RSS_FEED;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_TIMESTAMP;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_TIME_RECEIVED;
import static org.briarproject.briar.api.blog.BlogConstants.KEY_TYPE;
import static org.briarproject.briar.api.blog.MessageType.COMMENT;
import static org.briarproject.briar.api.blog.MessageType.POST;
import static org.briarproject.briar.api.blog.MessageType.WRAPPED_COMMENT;
import static org.briarproject.briar.api.blog.MessageType.WRAPPED_MEDIA_PART;
import static org.briarproject.briar.api.blog.MessageType.WRAPPED_POST;
import static org.briarproject.briar.api.identity.AuthorInfo.Status.NONE;

@NotNullByDefault
class BlogManagerImpl extends BdfIncomingMessageHook implements BlogManager,
		CleanupHook,
		OpenDatabaseHook, ContactHook {

	private final IdentityManager identityManager;
	private final AuthorManager authorManager;
	private final BlogFactory blogFactory;
	private final BlogPostFactory blogPostFactory;
	private final Clock clock;
	private final List<RemoveBlogHook> removeHooks;

	@Inject
	BlogManagerImpl(DatabaseComponent db, IdentityManager identityManager,
			AuthorManager authorManager, ClientHelper clientHelper,
			MetadataParser metadataParser, BlogFactory blogFactory,
			BlogPostFactory blogPostFactory, Clock clock) {
		super(db, clientHelper, metadataParser);
		this.identityManager = identityManager;
		this.authorManager = authorManager;
		this.blogFactory = blogFactory;
		this.blogPostFactory = blogPostFactory;
		this.clock = clock;
		removeHooks = new CopyOnWriteArrayList<>();
	}

	@Override
	public void onDatabaseOpened(Transaction txn) throws DbException {
		// Create our personal blog if necessary
		LocalAuthor a = identityManager.getLocalAuthor(txn);
		Blog b = blogFactory.createBlog(a);
		db.addGroup(txn, b.getGroup());  // does nothing, if group exists
	}

	@Override
	public void addingContact(Transaction txn, Contact c) {
	}

	@Override
	public void removingContact(Transaction txn, Contact c) throws DbException {
		Blog b = blogFactory.createBlog(c.getAuthor());
		// TODO we might want to reconsider removing b, if otherwise shared
		if (db.containsGroup(txn, b.getId())) removeBlog(txn, b);
	}

	@Override
	protected DeliveryAction incomingMessage(Transaction txn, Message m,
			BdfList list, BdfDictionary meta)
			throws DbException, FormatException {

		GroupId groupId = m.getGroupId();
		MessageType type = getMessageType(meta);

		boolean story = false;
		if ((type == POST || type == WRAPPED_POST) &&
				meta.getBoolean(MediaManifest.KEY_MEDIA, false)) {
			MediaManifest media = manifest(list);
			if (media == null) throw new FormatException();
			readParts(txn, m, media, false);
			story = type == POST && media.kind == 's';
			if (story) startExpiryTimer(txn, m);
		}
		if (type == POST || type == COMMENT) {
			BlogPostHeader h =
					getPostHeaderFromMetadata(txn, groupId, m.getId(), meta);

			// check that original message IDs match
			if (type == COMMENT) {
				MessageId parentId = h.getParentId();
				if (parentId == null) throw new FormatException();
				BdfDictionary d = clientHelper
						.getMessageMetadataAsDictionary(txn, parentId);
				byte[] original1 = d.getRaw(KEY_ORIGINAL_MSG_ID);
				byte[] original2 = meta.getRaw(KEY_ORIGINAL_PARENT_MSG_ID);
				if (!Arrays.equals(original1, original2)) {
					throw new FormatException();
				}
			}

			// broadcast event about new post or comment
			BlogPostAddedEvent event =
					new BlogPostAddedEvent(groupId, h, false, story);
			txn.attach(event);

			// shares message and its dependencies
			return ACCEPT_SHARE;
		} else if (type == WRAPPED_COMMENT) {
			// Check that the original message ID in the dependency's metadata
			// matches the original parent ID of the wrapped comment
			MessageId dependencyId =
					new MessageId(meta.getRaw(KEY_PARENT_MSG_ID));
			BdfDictionary d = clientHelper
					.getMessageMetadataAsDictionary(txn, dependencyId);
			byte[] original1 = d.getRaw(KEY_ORIGINAL_MSG_ID);
			byte[] original2 = meta.getRaw(KEY_ORIGINAL_PARENT_MSG_ID);
			if (!Arrays.equals(original1, original2)) {
				throw new FormatException();
			}
		}
		// don't share message until parent arrives
		return ACCEPT_DO_NOT_SHARE;
	}

	@Override
	public void addBlog(Blog b) throws DbException {
		Transaction txn = db.startTransaction(false);
		try {
			db.addGroup(txn, b.getGroup());
			db.commitTransaction(txn);
		} finally {
			db.endTransaction(txn);
		}
	}

	@Override
	public void addBlog(Transaction txn, Blog b) throws DbException {
		db.addGroup(txn, b.getGroup());
	}

	@Override
	public boolean canBeRemoved(Blog b) throws DbException {
		Transaction txn = db.startTransaction(true);
		try {
			boolean canBeRemoved = canBeRemoved(txn, b);
			db.commitTransaction(txn);
			return canBeRemoved;
		} finally {
			db.endTransaction(txn);
		}
	}

	private boolean canBeRemoved(Transaction txn, Blog b)
			throws DbException {
		AuthorId authorId = b.getAuthor().getId();
		LocalAuthor localAuthor = identityManager.getLocalAuthor(txn);
		return !localAuthor.getId().equals(authorId);
	}

	@Override
	public void removeBlog(Blog b) throws DbException {
		Transaction txn = db.startTransaction(false);
		try {
			removeBlog(txn, b);
			db.commitTransaction(txn);
		} finally {
			db.endTransaction(txn);
		}
	}

	@Override
	public void removeBlog(Transaction txn, Blog b) throws DbException {
		if (!canBeRemoved(txn, b))
			throw new IllegalArgumentException();
		for (RemoveBlogHook hook : removeHooks)
			hook.removingBlog(txn, b);
		db.removeGroup(txn, b.getGroup());
	}

	@Override
	public void addLocalMediaPost(GroupId group, long time, LocalAuthor author,
			String html, String mime, byte[] data) throws DbException,
			FormatException, GeneralSecurityException {
		if (data.length == 0 || data.length > MediaManifest.LIMIT)
			throw new FormatException();
		MediaManifest manifest = new MediaManifest(StoryData.MIME.equals(mime) ? 's' :
				mime.startsWith("video/") ? 'v' :
				mime.startsWith("audio/") ? 'a' : 'i', html);
		List<Message> parts = new ArrayList<>();
		int type = MessageType.MEDIA_PART.getInt();
		for (int start = 0; start < data.length; start += MediaManifest.PART) {
			int index = parts.size();
			byte[] bytes = Arrays.copyOfRange(data, start,
					Math.min(start + MediaManifest.PART, data.length));
			byte[] sig = clientHelper.sign(MediaManifest.LABEL,
					BdfList.of(group, time, index, bytes), author.getPrivateKey());
			Message part = clientHelper.createMessage(group, time,
					BdfList.of(type, index, bytes, sig));
			manifest.ids.add(part.getId());
			parts.add(part);
		}
		BlogPost post = blogPostFactory.createBlogPost(group, time, null,
				author, manifest.encode());
		Transaction txn = db.startTransaction(false);
		try {
			if (!getBlog(txn, group).getAuthor().equals(author)) throw new FormatException();
			for (Message part : parts) {
				addLocalMediaPart(txn, part, MessageType.MEDIA_PART);
			}
			addLocalPost(txn, post);
			if (manifest.kind == 's') {
				startExpiryTimer(txn, post.getMessage());
			}
			db.commitTransaction(txn);
		} finally {
			db.endTransaction(txn);
		}
	}

	private void addLocalMediaPart(Transaction txn, Message part,
			MessageType type) throws DbException, FormatException {
		BdfDictionary meta = new BdfDictionary();
		meta.put(KEY_TYPE, type.getInt());
		meta.put(KEY_READ, true);
		clientHelper.addLocalMessage(txn, part, meta, true, false);
	}

	// Stories are deleted from storage when they expire
	private void startExpiryTimer(Transaction txn, Message story)
			throws DbException {
		long remaining = story.getTimestamp() + StoryData.LIFETIME_MS
				- clock.currentTimeMillis();
		remaining = Math.max(1, Math.min(StoryData.LIFETIME_MS, remaining));
		db.setCleanupTimerDuration(txn, story.getId(), remaining);
		db.startCleanupTimer(txn, story.getId());
	}

	@Override
	public void deleteMessages(Transaction txn, GroupId g,
			Collection<MessageId> messageIds) throws DbException {
		// Only stories have cleanup timers
		for (MessageId id : messageIds) {
			try {
				MediaManifest media =
						manifest(clientHelper.getMessageAsList(txn, id));
				if (media == null) continue;
				for (MessageId part : media.ids) db.deleteMessage(txn, part);
				db.deleteMessage(txn, id);
				// Without metadata the post no longer appears in the blog
				db.deleteMessageMetadata(txn, id);
			} catch (FormatException e) {
				throw new DbException(e);
			}
		}
	}

	private boolean hasCaption(BdfList body) {
		return body.size() > 1 && body.get(1) instanceof String;
	}

	@Nullable
	private MediaManifest manifest(BdfList body) throws FormatException {
		int type = body.getInt(0);
		if (type == POST.getInt())
			return MediaManifest.parse(body.getString(1));
		if (type == WRAPPED_POST.getInt())
			return MediaManifest.parse(body.getString(3));
		return null;
	}

	@Override @Nullable
	public String getPostMediaType(MessageId id) throws DbException {
		return db.transactionWithNullableResult(true,
				txn -> getPostMediaType(txn, id));
	}

	@Override @Nullable
	public String getPostMediaType(Transaction txn, MessageId id)
			throws DbException {
		try {
			MediaManifest m = manifest(clientHelper.getMessageAsList(txn, id));
			if (m == null) return null;
			if (m.kind == 's') return StoryData.MIME;
			if (m.kind == 'v') return "video/mp4";
			return m.kind == 'a' ? "audio/mpeg" : "image/jpeg";
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	@Override @Nullable
	public byte[] getPostMedia(MessageId id) throws DbException {
		return db.transactionWithResult(true, txn -> {
			try {
				MediaManifest m = manifest(clientHelper.getMessageAsList(txn, id));
				if (m == null) return null;
				return readParts(txn, clientHelper.getMessage(txn, id), m, true);
			} catch (FormatException e) {
				throw new DbException(e);
			}
		});
	}

	private byte[] readParts(Transaction txn, Message post, MediaManifest m,
			boolean collect) throws DbException, FormatException {
		BdfList postBody = clientHelper.toList(post, true);
		boolean wrapped = postBody.getInt(0) == WRAPPED_POST.getInt();
		// A wrapped post lists the IDs of the copied parts in this group
		BdfList wrappedIds = wrapped ? postBody.getList(5) : null;
		long timestamp = wrapped ? postBody.getLong(2) : post.getTimestamp();
		MessageType partType =
				wrapped ? WRAPPED_MEDIA_PART : MessageType.MEDIA_PART;
		int indexField = wrapped ? 2 : 1;
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		for (int i = 0; i < m.ids.size(); i++) {
			MessageId id = wrappedIds == null ?
					m.ids.get(i) : new MessageId(wrappedIds.getRaw(i));
			Message part = clientHelper.getMessage(txn, id);
			if (!part.getGroupId().equals(post.getGroupId()) ||
					part.getTimestamp() != timestamp)
				throw new FormatException();
			BdfList body = clientHelper.toList(part, true);
			if (body.getInt(0) != partType.getInt() ||
					body.getInt(indexField) != i) throw new FormatException();
			// The copy must be of the part named by the signed manifest
			if (wrapped && !m.ids.get(i).equals(new MessageId(clientHelper
					.getMessageMetadataAsDictionary(txn, id)
					.getRaw(KEY_ORIGINAL_MSG_ID, m.ids.get(i).getBytes()))))
				throw new FormatException();
			byte[] bytes = body.getRaw(indexField + 1);
			if (bytes.length == 0 || bytes.length > MediaManifest.PART ||
					i * MediaManifest.PART + bytes.length > MediaManifest.LIMIT ||
					(i + 1 < m.ids.size() && bytes.length != MediaManifest.PART))
				throw new FormatException();
			if (collect) out.write(bytes, 0, bytes.length);
		}
		return out.toByteArray();
	}

	@Override
	public void addLocalPost(BlogPost p) throws DbException {
		Transaction txn = db.startTransaction(false);
		try {
			addLocalPost(txn, p);
			db.commitTransaction(txn);
		} finally {
			db.endTransaction(txn);
		}
	}

	@Override
	public void addLocalPost(Transaction txn, BlogPost p) throws DbException {
		try {
			GroupId groupId = p.getMessage().getGroupId();
			Blog b = getBlog(txn, groupId);

			BdfDictionary meta = new BdfDictionary();
			meta.put(KEY_TYPE, POST.getInt());
			meta.put(KEY_TIMESTAMP, p.getMessage().getTimestamp());
			meta.put(KEY_AUTHOR, clientHelper.toList(p.getAuthor()));
			meta.put(KEY_READ, true);
			meta.put(KEY_RSS_FEED, b.isRssFeed());
			clientHelper.addLocalMessage(txn, p.getMessage(), meta, true,
					false);

			// broadcast event about new post
			MessageId postId = p.getMessage().getId();
			BlogPostHeader h =
					getPostHeaderFromMetadata(txn, groupId, postId, meta);
			boolean local = !b.isRssFeed();
			BlogPostAddedEvent event =
					new BlogPostAddedEvent(groupId, h, local);
			txn.attach(event);
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	@Override
	public void addLocalComment(LocalAuthor author, GroupId groupId,
			@Nullable String comment, BlogPostHeader parentHeader)
			throws DbException {
		db.transaction(false, txn -> {
			addLocalComment(txn, author, groupId, comment, parentHeader);
		});
	}

	@Override
	public void addLocalComment(Transaction txn, LocalAuthor author,
			GroupId groupId, @Nullable String comment,
			BlogPostHeader parentHeader) throws DbException {
		MessageType type = parentHeader.getType();
		if (type != POST && type != COMMENT)
			throw new IllegalArgumentException("Comment on unknown type!");

		try {
			// Wrap post that we are commenting on
			MessageId parentOriginalId =
					getOriginalMessageId(txn, parentHeader);
			MessageId parentCurrentId =
					wrapMessage(txn, groupId, parentHeader, parentOriginalId);

			// Create actual comment
			Message message = blogPostFactory.createBlogComment(groupId, author,
					comment, parentOriginalId, parentCurrentId);
			BdfDictionary meta = new BdfDictionary();
			meta.put(KEY_TYPE, COMMENT.getInt());
			if (comment != null) meta.put(KEY_COMMENT, comment);
			meta.put(KEY_TIMESTAMP, message.getTimestamp());
			meta.put(KEY_ORIGINAL_MSG_ID, message.getId());
			meta.put(KEY_ORIGINAL_PARENT_MSG_ID, parentOriginalId);
			meta.put(KEY_PARENT_MSG_ID, parentCurrentId);
			meta.put(KEY_AUTHOR, clientHelper.toList(author));
			meta.put(KEY_READ, true);

			// Send comment
			clientHelper.addLocalMessage(txn, message, meta, true, false);

			// broadcast event
			BlogPostHeader h = getPostHeaderFromMetadata(txn, groupId,
					message.getId(), meta);
			BlogPostAddedEvent event = new BlogPostAddedEvent(groupId, h, true);
			txn.attach(event);
		} catch (FormatException e) {
			throw new DbException(e);
		} catch (GeneralSecurityException e) {
			throw new IllegalArgumentException("Invalid key of author", e);
		}
	}

	private MessageId getOriginalMessageId(Transaction txn, BlogPostHeader h)
			throws DbException, FormatException {
		MessageType type = h.getType();
		if (type == POST || type == COMMENT) return h.getId();
		BdfDictionary meta = clientHelper.getMessageMetadataAsDictionary(txn,
				h.getId());
		return new MessageId(meta.getRaw(KEY_ORIGINAL_MSG_ID));
	}

	private MessageId wrapMessage(Transaction txn, GroupId groupId,
			BlogPostHeader header, MessageId originalId)
			throws DbException, FormatException {

		if (groupId.equals(header.getGroupId())) {
			// We are trying to wrap a post that is already in our group.
			// This is unnecessary, so just return the post's MessageId
			return header.getId();
		}

		// Get body of message to be wrapped
		BdfList body = clientHelper.getMessageAsList(txn, header.getId());
		long timestamp = header.getTimestamp();
		Message wrappedMessage;

		BdfDictionary meta = new BdfDictionary();
		MessageType type = header.getType();
		if (type == POST) {
			// Wrap post
			Group group = db.getGroup(txn, header.getGroupId());
			byte[] descriptor = group.getDescriptor();
			MediaManifest media = hasCaption(body) ?
					MediaManifest.parse(body.getString(1)) : null;
			if (media == null) {
				wrappedMessage = blogPostFactory.wrapPost(groupId, descriptor,
						timestamp, body);
			} else {
				List<MessageId> partIds = new ArrayList<>();
				for (MessageId id : media.ids) {
					Message part = blogPostFactory.wrapMediaPart(groupId,
							descriptor, timestamp,
							clientHelper.getMessageAsList(txn, id));
					addLocalMediaPart(txn, part, WRAPPED_MEDIA_PART);
					partIds.add(part.getId());
				}
				wrappedMessage = blogPostFactory.wrapMediaPost(groupId,
						descriptor, timestamp, body, partIds);
			}
			meta.put(KEY_TYPE, WRAPPED_POST.getInt());
			meta.put(KEY_RSS_FEED, header.isRssFeed());
		} else if (type == COMMENT) {
			// Recursively wrap parent
			BlogCommentHeader commentHeader = (BlogCommentHeader) header;
			BlogPostHeader parentHeader = commentHeader.getParent();
			MessageId parentOriginalId =
					getOriginalMessageId(txn, parentHeader);
			MessageId parentCurrentId =
					wrapMessage(txn, groupId, parentHeader, parentOriginalId);
			// Wrap comment
			Group group = db.getGroup(txn, header.getGroupId());
			byte[] descriptor = group.getDescriptor();
			wrappedMessage = blogPostFactory.wrapComment(groupId, descriptor,
					timestamp, body, parentCurrentId);
			meta.put(KEY_TYPE, WRAPPED_COMMENT.getInt());
			if (commentHeader.getComment() != null)
				meta.put(KEY_COMMENT, commentHeader.getComment());
			meta.put(KEY_PARENT_MSG_ID, parentCurrentId);
		} else if (type == WRAPPED_POST) {
			// Re-wrap wrapped post without adding another wrapping layer
			if (body.size() < 6) {
				wrappedMessage =
						blogPostFactory.rewrapWrappedPost(groupId, body);
			} else {
				List<MessageId> partIds = new ArrayList<>();
				BdfList oldIds = body.getList(5);
				for (int i = 0; i < oldIds.size(); i++) {
					MessageId id = new MessageId(oldIds.getRaw(i));
					Message part = blogPostFactory.rewrapWrappedMediaPart(
							groupId, clientHelper.getMessage(txn, id)
									.getTimestamp(),
							clientHelper.getMessageAsList(txn, id));
					addLocalMediaPart(txn, part, WRAPPED_MEDIA_PART);
					partIds.add(part.getId());
				}
				wrappedMessage = blogPostFactory.rewrapWrappedMediaPost(
						groupId, body, partIds);
			}
			meta.put(KEY_TYPE, WRAPPED_POST.getInt());
			meta.put(KEY_RSS_FEED, header.isRssFeed());
		} else if (type == WRAPPED_COMMENT) {
			// Recursively wrap parent
			BlogCommentHeader commentHeader = (BlogCommentHeader) header;
			BlogPostHeader parentHeader = commentHeader.getParent();
			MessageId parentOriginalId =
					getOriginalMessageId(txn, parentHeader);
			MessageId parentCurrentId =
					wrapMessage(txn, groupId, parentHeader, parentOriginalId);
			// Re-wrap wrapped comment
			wrappedMessage = blogPostFactory.rewrapWrappedComment(groupId, body,
					parentCurrentId);
			meta.put(KEY_TYPE, WRAPPED_COMMENT.getInt());
			if (commentHeader.getComment() != null)
				meta.put(KEY_COMMENT, commentHeader.getComment());
			meta.put(KEY_PARENT_MSG_ID, parentCurrentId);
		} else {
			throw new IllegalArgumentException(
					"Unknown Message Type: " + type);
		}
		meta.put(KEY_ORIGINAL_MSG_ID, originalId);
		meta.put(KEY_AUTHOR, clientHelper.toList(header.getAuthor()));
		meta.put(KEY_TIMESTAMP, header.getTimestamp());
		meta.put(KEY_TIME_RECEIVED, header.getTimeReceived());

		// Send wrapped message and store metadata
		clientHelper.addLocalMessage(txn, wrappedMessage, meta, true, false);
		return wrappedMessage.getId();
	}

	@Override
	public Blog getBlog(GroupId g) throws DbException {
		Blog blog;
		Transaction txn = db.startTransaction(true);
		try {
			blog = getBlog(txn, g);
			db.commitTransaction(txn);
		} finally {
			db.endTransaction(txn);
		}
		return blog;
	}

	@Override
	public Blog getBlog(Transaction txn, GroupId g) throws DbException {
		try {
			Group group = db.getGroup(txn, g);
			return blogFactory.parseBlog(group);
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	@Override
	public Collection<Blog> getBlogs(LocalAuthor localAuthor)
			throws DbException {

		Collection<Blog> allBlogs = getBlogs();
		List<Blog> blogs = new ArrayList<>();
		for (Blog b : allBlogs) {
			if (b.getAuthor().equals(localAuthor)) {
				blogs.add(b);
			}
		}
		return blogs;
	}

	@Override
	public Blog getPersonalBlog(Author author) {
		return blogFactory.createBlog(author);
	}

	@Override
	public Collection<Blog> getBlogs() throws DbException {
		return db.transactionWithResult(true, this::getBlogs);
	}

	@Override
	public Collection<Blog> getBlogs(Transaction txn) throws DbException {
		try {
			List<Blog> blogs = new ArrayList<>();
			Collection<Group> groups =
					db.getGroups(txn, CLIENT_ID, MAJOR_VERSION);
			for (Group g : groups) {
				blogs.add(blogFactory.parseBlog(g));
			}
			return blogs;
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	@Override
	public Collection<GroupId> getBlogIds(Transaction txn) throws DbException {
		List<GroupId> groupIds = new ArrayList<>();
		Collection<Group> groups = db.getGroups(txn, CLIENT_ID, MAJOR_VERSION);
		for (Group g : groups) groupIds.add(g.getId());
		return groupIds;
	}

	@Override
	public BlogPostHeader getPostHeader(Transaction txn, GroupId g, MessageId m)
			throws DbException {
		try {
			BdfDictionary meta =
					clientHelper.getMessageMetadataAsDictionary(txn, m);
			return getPostHeaderFromMetadata(txn, g, m, meta);
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	@Override
	public String getPostText(MessageId m) throws DbException {
		try {
			return getPostText(clientHelper.getMessageAsList(m));
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	@Override
	public String getPostText(Transaction txn, MessageId m) throws DbException {
		try {
			return getPostText(clientHelper.getMessageAsList(txn, m));
		} catch (FormatException e) {
			throw new DbException(e);
		}
	}

	private String getPostText(BdfList message) throws FormatException {
		MessageType type = MessageType.valueOf(message.getInt(0));
		if (type == POST) {
			// Type, text, signature
			String text = message.getString(1);
			MediaManifest media = MediaManifest.parse(text);
			return media == null ? text : media.caption;
		} else if (type == WRAPPED_POST) {
			// Type, copied group descriptor, copied timestamp, copied text,
			// copied signature, optional media part IDs
			String text = message.getString(3);
			MediaManifest media = MediaManifest.parse(text);
			return media == null ? text : media.caption;
		} else {
			throw new FormatException();
		}
	}

	@Override
	public Collection<BlogPostHeader> getPostHeaders(GroupId g)
			throws DbException {
		return db.transactionWithResult(true, txn -> getPostHeaders(txn, g));
	}

	@Override
	public List<BlogPostHeader> getPostHeaders(Transaction txn, GroupId g)
			throws DbException {
		// Query for posts and comments only
		BdfDictionary query1 = BdfDictionary.of(
				new BdfEntry(KEY_TYPE, POST.getInt())
		);
		BdfDictionary query2 = BdfDictionary.of(
				new BdfEntry(KEY_TYPE, COMMENT.getInt())
		);

		List<BlogPostHeader> headers = new ArrayList<>();
		try {
			Map<MessageId, BdfDictionary> metadata1 =
					clientHelper.getMessageMetadataAsDictionary(txn, g, query1);
			Map<MessageId, BdfDictionary> metadata2 =
					clientHelper.getMessageMetadataAsDictionary(txn, g, query2);
			Map<MessageId, BdfDictionary> metadata =
					new HashMap<>(metadata1.size() + metadata2.size());
			metadata.putAll(metadata1);
			metadata.putAll(metadata2);
			// get all authors we need to get the information for
			Set<AuthorId> authors = new HashSet<>();
			for (Entry<MessageId, BdfDictionary> entry : metadata.entrySet()) {
				BdfList authorList = entry.getValue().getList(KEY_AUTHOR);
				Author a = clientHelper.parseAndValidateAuthor(authorList);
				authors.add(a.getId());
			}
			// get information for all authors
			Map<AuthorId, AuthorInfo> authorInfos = new HashMap<>();
			for (AuthorId authorId : authors) {
				authorInfos.put(authorId,
						authorManager.getAuthorInfo(txn, authorId));
			}
			// get post headers
			for (Entry<MessageId, BdfDictionary> entry : metadata.entrySet()) {
				BdfDictionary meta = entry.getValue();
				BlogPostHeader h = getPostHeaderFromMetadata(txn, g,
						entry.getKey(), meta, authorInfos);
				headers.add(h);
			}
		} catch (FormatException e) {
			throw new DbException(e);
		}
		return headers;
	}

	@Override
	public void setReadFlag(MessageId m, boolean read) throws DbException {
		db.transaction(false, txn -> {
			setReadFlag(txn, m, read);
		});
	}

	@Override
	public void setReadFlag(Transaction txn, MessageId m, boolean read)
			throws DbException {
		try {
			BdfDictionary meta = new BdfDictionary();
			meta.put(KEY_READ, read);
			clientHelper.mergeMessageMetadata(txn, m, meta);
		} catch (FormatException e) {
			throw new RuntimeException(e);
		}
	}

	@Override
	public void registerRemoveBlogHook(RemoveBlogHook hook) {
		removeHooks.add(hook);
	}

	private BlogPostHeader getPostHeaderFromMetadata(Transaction txn,
			GroupId groupId, MessageId id) throws DbException, FormatException {
		BdfDictionary meta =
				clientHelper.getMessageMetadataAsDictionary(txn, id);
		return getPostHeaderFromMetadata(txn, groupId, id, meta);
	}

	private BlogPostHeader getPostHeaderFromMetadata(Transaction txn,
			GroupId groupId, MessageId id, BdfDictionary meta)
			throws DbException, FormatException {
		return getPostHeaderFromMetadata(txn, groupId, id, meta,
				Collections.emptyMap());
	}

	private BlogPostHeader getPostHeaderFromMetadata(Transaction txn,
			GroupId groupId, MessageId id, BdfDictionary meta,
			Map<AuthorId, AuthorInfo> authorInfos)
			throws DbException, FormatException {

		MessageType type = getMessageType(meta);

		long timestamp = meta.getLong(KEY_TIMESTAMP);
		long timeReceived = meta.getLong(KEY_TIME_RECEIVED, timestamp);

		BdfList authorList = meta.getList(KEY_AUTHOR);
		Author author = clientHelper.parseAndValidateAuthor(authorList);
		boolean isFeedPost = meta.getBoolean(KEY_RSS_FEED, false);
		AuthorInfo authorInfo;
		if (isFeedPost) {
			authorInfo = new AuthorInfo(NONE);
		} else if (authorInfos.containsKey(author.getId())) {
			authorInfo = authorInfos.get(author.getId());
		} else {
			authorInfo = authorManager.getAuthorInfo(txn, author.getId());
		}

		boolean read = meta.getBoolean(KEY_READ, false);

		if (type == COMMENT || type == WRAPPED_COMMENT) {
			String comment = meta.getOptionalString(KEY_COMMENT);
			MessageId parentId = new MessageId(meta.getRaw(KEY_PARENT_MSG_ID));
			BlogPostHeader parent =
					getPostHeaderFromMetadata(txn, groupId, parentId);
			return new BlogCommentHeader(type, groupId, comment, parent, id,
					timestamp, timeReceived, author, authorInfo, read);
		} else {
			return new BlogPostHeader(type, groupId, id, timestamp,
					timeReceived, author, authorInfo, isFeedPost, read);
		}
	}

	private MessageType getMessageType(BdfDictionary d) throws FormatException {
		return MessageType.valueOf(d.getInt(KEY_TYPE));
	}
}
