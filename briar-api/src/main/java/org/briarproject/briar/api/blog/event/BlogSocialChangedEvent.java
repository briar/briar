package org.briarproject.briar.api.blog.event;

import org.briarproject.bramble.api.event.Event;
import org.briarproject.nullsafety.NotNullByDefault;

import javax.annotation.concurrent.Immutable;

/**
 * Broadcast when a like or comment was added.
 */
@Immutable
@NotNullByDefault
public class BlogSocialChangedEvent extends Event {
}
