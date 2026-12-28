package org.briarproject.briar.blog;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.util.StringUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import javax.annotation.Nullable;

// The ordinary post signature authenticates the ordered message IDs and caption.
public final class MediaManifest {
	static final String KEY_MEDIA = "hasMedia";
	static final String LABEL = "org.briarproject.briar.blog/MEDIA_PART/1";
	public static final int PART = 24 * 1024, LIMIT = 2 * 1024 * 1024;
	public static final int COUNT = (LIMIT + PART - 1) / PART;
	private static final String PREFIX = "<!--briar-media-v1:";
	public final List<MessageId> ids = new ArrayList<>();
	public final char kind; // 'i' image, 'v' video, 'a' audio, 's' story
	public final String caption;

	public MediaManifest(char kind, String caption) {
		this.kind = kind;
		this.caption = caption;
	}

	public String encode() {
		StringBuilder s = new StringBuilder(PREFIX).append(kind);
		for (MessageId id : ids) s.append(StringUtils.toHexString(id.getBytes()));
		return s.append("-->").append(caption).toString();
	}

	@Nullable public static MediaManifest parse(String s) throws FormatException {
		if (!s.startsWith(PREFIX)) return null;
		int off = PREFIX.length() + 1, end = s.indexOf("-->", off);
		int width = MessageId.LENGTH * 2;
		if (end <= off || (end - off) % width != 0 ||
				(end - off) / width > COUNT) throw new FormatException();
		char kind = s.charAt(off - 1);
		if (kind != 'v' && kind != 'i' && kind != 'a' && kind != 's') throw new FormatException();
		MediaManifest m = new MediaManifest(kind, s.substring(end + 3));
		HashSet<MessageId> seen = new HashSet<>();
		for (int i = off; i < end; i += width) {
			MessageId id = new MessageId(StringUtils.fromHexString(s.substring(i, i + width)));
			if (!seen.add(id)) throw new FormatException();
			m.ids.add(id);
		}
		return m;
	}
}
