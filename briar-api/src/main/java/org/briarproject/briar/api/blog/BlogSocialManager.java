package org.briarproject.briar.api.blog;

import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.sync.ClientId;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.nullsafety.NotNullByDefault;

/**
 * Likes and comments on blog posts. Each blog has a companion group that is
 * shared with the same contacts as the blog. A separate client keeps these
 * messages away from older app versions.
 */
@NotNullByDefault
public interface BlogSocialManager {

	ClientId CLIENT_ID = new ClientId("app.kliq.lite.blog.social");

	int MAJOR_VERSION = 0;

	int MINOR_VERSION = 1;

	int MAX_COMMENT_LENGTH = 4000;

	/**
	 * Returns the likes and comments of a post shown in the given blog.
	 */
	PostSocial getPostSocial(GroupId blogId, MessageId postId)
			throws DbException;

	/**
	 * Likes the post, or removes our like if we already like it.
	 */
	void toggleLike(GroupId blogId, MessageId postId) throws DbException;

	void addComment(GroupId blogId, MessageId postId, String text)
			throws DbException;

	/**
	 * Changes the text of one of our comments.
	 */
	void editComment(GroupId blogId, MessageId postId, MessageId commentId,
			String text) throws DbException;

	/**
	 * Deletes one of our comments. Followers hide it when the deletion
	 * reaches them.
	 */
	void deleteComment(GroupId blogId, MessageId postId, MessageId commentId)
			throws DbException;

}
