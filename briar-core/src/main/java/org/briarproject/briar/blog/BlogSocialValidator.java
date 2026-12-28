package org.briarproject.briar.blog;

import static org.briarproject.briar.blog.BlogSocialConstants.KEY_COMMENT_ID;
import static org.briarproject.briar.blog.BlogSocialConstants.TYPE_EDIT;
import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.client.BdfMessageContext;
import org.briarproject.bramble.api.client.BdfMessageValidator;
import org.briarproject.bramble.api.client.ClientHelper;
import org.briarproject.bramble.api.data.BdfDictionary;
import org.briarproject.bramble.api.data.BdfList;
import org.briarproject.bramble.api.data.MetadataEncoder;
import org.briarproject.bramble.api.identity.Author;
import org.briarproject.bramble.api.sync.Group;
import org.briarproject.bramble.api.sync.InvalidMessageException;
import org.briarproject.bramble.api.sync.Message;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.api.system.Clock;
import org.briarproject.briar.api.blog.BlogFactory;
import org.briarproject.briar.api.blog.BlogSocialManager;
import org.briarproject.nullsafety.NotNullByDefault;

import java.security.GeneralSecurityException;

import javax.annotation.concurrent.Immutable;

import static org.briarproject.bramble.api.identity.AuthorConstants.MAX_SIGNATURE_LENGTH;
import static org.briarproject.bramble.util.ValidationUtils.checkLength;
import static org.briarproject.bramble.util.ValidationUtils.checkSize;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_AUTHOR;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_LIKED;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TARGET;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TEXT;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TIMESTAMP;
import static org.briarproject.briar.blog.BlogSocialConstants.KEY_TYPE;
import static org.briarproject.briar.blog.BlogSocialConstants.SIGNING_LABEL;
import static org.briarproject.briar.blog.BlogSocialConstants.TYPE_COMMENT;
import static org.briarproject.briar.blog.BlogSocialConstants.TYPE_LIKE;

@Immutable
@NotNullByDefault
class BlogSocialValidator extends BdfMessageValidator {

	private final BlogFactory blogFactory;

	BlogSocialValidator(BlogFactory blogFactory, ClientHelper clientHelper,
			MetadataEncoder metadataEncoder, Clock clock) {
		super(clientHelper, metadataEncoder, clock);
		this.blogFactory = blogFactory;
	}

	@Override
	protected BdfMessageContext validateMessage(Message m, Group g,
			BdfList body) throws InvalidMessageException, FormatException {
		// The group must describe a blog
		blogFactory.parseBlog(g);
		// Type, target post ID, author, comment text or liked flag, signature
		checkSize(body, 5);
		int type = body.getInt(0);
		byte[] target = body.getRaw(1);
		checkLength(target, MessageId.LENGTH);
		BdfList authorList = body.getList(2);
		Author author = clientHelper.parseAndValidateAuthor(authorList);
		BdfDictionary meta = new BdfDictionary();
		Object content;
		if (type == TYPE_COMMENT) {
			String text = body.getString(3);
			checkLength(text, 1, BlogSocialManager.MAX_COMMENT_LENGTH);
			meta.put(KEY_TEXT, text);
			content = text;
		} else if (type == TYPE_LIKE) {
			boolean liked = body.getBoolean(3);
			meta.put(KEY_LIKED, liked);
			content = liked;
		} else if (type == TYPE_EDIT) {
			BdfList edit = body.getList(3);
			checkSize(edit, 2);
			byte[] commentId = edit.getRaw(0);
			checkLength(commentId, MessageId.LENGTH);
			String text = edit.getString(1);
			checkLength(text, 0, BlogSocialManager.MAX_COMMENT_LENGTH);
			meta.put(KEY_COMMENT_ID, commentId);
			meta.put(KEY_TEXT, text);
			content = edit;
		} else {
			throw new FormatException();
		}
		byte[] sig = body.getRaw(4);
		checkLength(sig, 1, MAX_SIGNATURE_LENGTH);
		BdfList signed = BdfList.of(g.getId(), m.getTimestamp(), type, target,
				authorList, content);
		try {
			clientHelper.verifySignature(sig, SIGNING_LABEL, signed,
					author.getPublicKey());
		} catch (GeneralSecurityException e) {
			throw new InvalidMessageException(e);
		}
		meta.put(KEY_TYPE, type);
		meta.put(KEY_TARGET, target);
		meta.put(KEY_AUTHOR, authorList);
		meta.put(KEY_TIMESTAMP, m.getTimestamp());
		return new BdfMessageContext(meta);
	}
}
