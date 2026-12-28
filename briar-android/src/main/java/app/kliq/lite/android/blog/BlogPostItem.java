package app.kliq.lite.android.blog;

import org.briarproject.briar.api.blog.PostSocial;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.briar.api.blog.BlogPostHeader;
import org.briarproject.briar.api.identity.AuthorInfo;

import javax.annotation.Nullable;
import javax.annotation.concurrent.NotThreadSafe;

import androidx.annotation.NonNull;

@NotThreadSafe
public class BlogPostItem implements Comparable<BlogPostItem> {

	interface MediaCallback {
		void loaded(@Nullable String type, @Nullable byte[] bytes);
	}

	interface MediaLoader {
		void load(boolean play, MediaCallback callback);
	}

	interface SocialCallback {
		void loaded(PostSocial social);
	}

	interface Social {
		void load(boolean toggleLike, SocialCallback callback);
	}

	@Nullable MediaLoader loader;
	@Nullable Social social;
	private final BlogPostHeader header;
	@Nullable
	protected String text;
	private final boolean read;

	BlogPostItem(BlogPostHeader header, @Nullable String text) {
		this.header = header;
		this.text = text;
		this.read = header.isRead();
	}

	public MessageId getId() {
		return header.getId();
	}

	public GroupId getGroupId() {
		return header.getGroupId();
	}

	public long getTimestamp() {
		return header.getTimestamp();
	}

	public Author getAuthor() {
		return header.getAuthor();
	}

	AuthorInfo getAuthorInfo() {
		return header.getAuthorInfo();
	}

	@Nullable
	public String getText() {
		return text;
	}

	boolean isRssFeed() {
		return header.isRssFeed();
	}

	public boolean isRead() {
		return read;
	}

	public BlogPostHeader getHeader() {
		return header;
	}

	BlogPostHeader getPostHeader() {
		return getHeader();
	}

	@Override
	public int compareTo(@NonNull BlogPostItem other) {
		if (this == other) return 0;
		return compare(getHeader(), other.getHeader());
	}

	protected static int compare(BlogPostHeader h1, BlogPostHeader h2) {
		// The newest post comes first
		return Long.compare(h2.getTimeReceived(), h1.getTimeReceived());
	}
}
