package org.briarproject.briar.blog;

interface BlogSocialConstants {

	int TYPE_COMMENT = 0;
	int TYPE_LIKE = 1;
	// An edit of a comment. Empty text means the comment was deleted
	int TYPE_EDIT = 2;

	String SIGNING_LABEL = "app.kliq.lite.blog.social/MESSAGE";

	String KEY_TYPE = "type";
	String KEY_TARGET = "target";
	String KEY_AUTHOR = "author";
	String KEY_TIMESTAMP = "timestamp";
	String KEY_TEXT = "text";
	String KEY_LIKED = "liked";
	String KEY_COMMENT_ID = "commentId";
}
