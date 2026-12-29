package org.briarproject.briar.api.blog.event;

import org.briarproject.bramble.api.event.Event;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.nullsafety.NotNullByDefault;

import javax.annotation.concurrent.Immutable;

/**
 * Broadcast when someone comments on our post, or on a post we commented on.
 */
@Immutable
@NotNullByDefault
public class BlogCommentReceivedEvent extends Event {

	private final GroupId blogId;
	private final MessageId postId;

	public BlogCommentReceivedEvent(GroupId blogId, MessageId postId) {
		this.blogId = blogId;
		this.postId = postId;
	}

	public GroupId getBlogId() {
		return blogId;
	}

	public MessageId getPostId() {
		return postId;
	}
}
