package org.briarproject.briar.api.blog;

import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.List;

import javax.annotation.concurrent.Immutable;

@Immutable
@NotNullByDefault
public class PostSocial {

	private final int likes;
	private final boolean likedByUs;
	private final List<Comment> comments;

	public PostSocial(int likes, boolean likedByUs, List<Comment> comments) {
		this.likes = likes;
		this.likedByUs = likedByUs;
		this.comments = comments;
	}

	public int getLikes() {
		return likes;
	}

	public boolean isLikedByUs() {
		return likedByUs;
	}

	/**
	 * Returns the comments, oldest first.
	 */
	public List<Comment> getComments() {
		return comments;
	}

	@Immutable
	@NotNullByDefault
	public static class Comment {

		private final MessageId id;
		private final Author author;
		private final String text;
		private final long timestamp;
		private final boolean ours, edited;

		public Comment(MessageId id, Author author, String text,
				long timestamp, boolean ours, boolean edited) {
			this.id = id;
			this.author = author;
			this.text = text;
			this.timestamp = timestamp;
			this.ours = ours;
			this.edited = edited;
		}

		public MessageId getId() {
			return id;
		}

		public boolean isOurs() {
			return ours;
		}

		public boolean isEdited() {
			return edited;
		}

		public Author getAuthor() {
			return author;
		}

		public String getText() {
			return text;
		}

		public long getTimestamp() {
			return timestamp;
		}
	}
}
