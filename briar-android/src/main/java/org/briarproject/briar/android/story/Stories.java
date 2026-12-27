package org.briarproject.briar.android.story;

import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.db.Transaction;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.BlogPostHeader;
import org.briarproject.briar.api.blog.MessageType;
import org.briarproject.briar.api.blog.StoryData;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@NotNullByDefault
public class Stories {

	public enum Status {NONE, SEEN, NEW}

	/**
	 * Returns whether the author has stories, and any not yet viewed.
	 */
	public static Status getStatus(Transaction txn, BlogManager blogManager,
			Author author) throws DbException {
		List<MessageId> active = getActive(txn, blogManager, author);
		if (active.isEmpty()) return Status.NONE;
		for (BlogPostHeader h : blogManager.getPostHeaders(txn,
				blogManager.getPersonalBlog(author).getId())) {
			if (!h.isRead() && active.contains(h.getId())) return Status.NEW;
		}
		return Status.SEEN;
	}

	/**
	 * Returns the author's stories from the last 24 hours, oldest first.
	 */
	public static List<MessageId> getActive(Transaction txn,
			BlogManager blogManager, Author author) throws DbException {
		List<BlogPostHeader> headers = new ArrayList<>(blogManager
				.getPostHeaders(txn,
						blogManager.getPersonalBlog(author).getId()));
		Collections.sort(headers, (a, b) ->
				Long.compare(a.getTimestamp(), b.getTimestamp()));
		long oldest = System.currentTimeMillis() - StoryData.LIFETIME_MS;
		List<MessageId> stories = new ArrayList<>();
		for (BlogPostHeader h : headers) {
			if (h.getType() == MessageType.POST && h.getTimestamp() > oldest
					&& StoryData.MIME.equals(
					blogManager.getPostMediaType(txn, h.getId()))) {
				stories.add(h.getId());
			}
		}
		return stories;
	}
}
