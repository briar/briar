package org.briarproject.briar.api.privategroup;

import org.briarproject.bramble.api.sync.Message;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.List;

import javax.annotation.concurrent.Immutable;

/**
 * A group post with an image. The image is split into parts, which the post
 * refers to and depends on.
 */
@Immutable
@NotNullByDefault
public class GroupImageMessage {

	private final GroupMessage post;
	private final List<Message> parts;

	public GroupImageMessage(GroupMessage post, List<Message> parts) {
		this.post = post;
		this.parts = parts;
	}

	public GroupMessage getPost() {
		return post;
	}

	public List<Message> getParts() {
		return parts;
	}
}
