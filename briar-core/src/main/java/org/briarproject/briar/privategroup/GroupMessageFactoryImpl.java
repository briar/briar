package org.briarproject.briar.privategroup;

import org.briarproject.briar.api.privategroup.GroupImageMessage;
import org.briarproject.briar.blog.MediaManifest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.client.ClientHelper;
import org.briarproject.bramble.api.data.BdfList;
import org.briarproject.bramble.api.identity.LocalAuthor;
import org.briarproject.bramble.api.sync.GroupId;
import org.briarproject.bramble.api.sync.Message;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.briar.api.privategroup.GroupMessage;
import org.briarproject.briar.api.privategroup.GroupMessageFactory;
import org.briarproject.nullsafety.NotNullByDefault;

import java.security.GeneralSecurityException;

import javax.annotation.Nullable;
import javax.annotation.concurrent.Immutable;
import javax.inject.Inject;

import static org.briarproject.briar.api.privategroup.MessageType.MEDIA_PART;
import static org.briarproject.briar.api.privategroup.MessageType.JOIN;
import static org.briarproject.briar.api.privategroup.MessageType.POST;

@Immutable
@NotNullByDefault
class GroupMessageFactoryImpl implements GroupMessageFactory {

	private final ClientHelper clientHelper;

	@Inject
	GroupMessageFactoryImpl(ClientHelper clientHelper) {
		this.clientHelper = clientHelper;
	}

	@Override
	public GroupMessage createJoinMessage(GroupId groupId, long timestamp,
			LocalAuthor creator) {

		return createJoinMessage(groupId, timestamp, creator, null);
	}

	@Override
	public GroupMessage createJoinMessage(GroupId groupId, long timestamp,
			LocalAuthor member, long inviteTimestamp, byte[] creatorSignature) {

		BdfList invite = BdfList.of(inviteTimestamp, creatorSignature);
		return createJoinMessage(groupId, timestamp, member, invite);
	}

	private GroupMessage createJoinMessage(GroupId groupId, long timestamp,
			LocalAuthor member, @Nullable BdfList invite) {
		try {
			// Generate the signature
			BdfList memberList = clientHelper.toList(member);
			BdfList toSign = BdfList.of(
					groupId,
					timestamp,
					memberList,
					invite
			);
			byte[] memberSignature = clientHelper.sign(SIGNING_LABEL_JOIN,
					toSign, member.getPrivateKey());

			// Compose the message
			BdfList body = BdfList.of(
					JOIN.getInt(),
					memberList,
					invite,
					memberSignature
			);
			Message m = clientHelper.createMessage(groupId, timestamp, body);
			return new GroupMessage(m, null, member);
		} catch (GeneralSecurityException e) {
			throw new IllegalArgumentException(e);
		} catch (FormatException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public GroupMessage createGroupMessage(GroupId groupId, long timestamp,
			@Nullable MessageId parentId, LocalAuthor member, String text,
			MessageId previousMsgId) {
		try {
			// Generate the signature
			BdfList memberList = clientHelper.toList(member);
			BdfList toSign = BdfList.of(
					groupId,
					timestamp,
					memberList,
					parentId,
					previousMsgId,
					text
			);
			byte[] signature = clientHelper.sign(SIGNING_LABEL_POST, toSign,
					member.getPrivateKey());

			// Compose the message
			BdfList body = BdfList.of(
					POST.getInt(),
					memberList,
					parentId,
					previousMsgId,
					text,
					signature
			);
			Message m = clientHelper.createMessage(groupId, timestamp, body);
			return new GroupMessage(m, parentId, member);
		} catch (GeneralSecurityException e) {
			throw new IllegalArgumentException(e);
		} catch (FormatException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public GroupImageMessage createImageMessage(GroupId groupId,
			long timestamp, @Nullable MessageId parentId, LocalAuthor member,
			String caption, MessageId previousMsgId, byte[] image) {
		return createMedia(groupId, timestamp, parentId, member, caption,
				previousMsgId, image, 'i');
	}

	@Override
	public GroupImageMessage createVoiceMessage(GroupId groupId, long timestamp,
			LocalAuthor member, MessageId previousMsgId, byte[] audio) {
		return createMedia(groupId, timestamp, null, member, "🎙",
				previousMsgId, audio, 'a');
	}

	private GroupImageMessage createMedia(GroupId groupId, long timestamp,
			@Nullable MessageId parentId, LocalAuthor member, String caption,
			MessageId previousMsgId, byte[] image, char kind) {
		if (image.length == 0 || image.length > MediaManifest.LIMIT)
			throw new IllegalArgumentException();
		try {
			BdfList memberList = clientHelper.toList(member);
			MediaManifest manifest = new MediaManifest(kind, caption);
			List<Message> parts = new ArrayList<>();
			for (int start = 0; start < image.length;
					start += MediaManifest.PART) {
				int index = parts.size();
				byte[] bytes = Arrays.copyOfRange(image, start,
						Math.min(start + MediaManifest.PART, image.length));
				BdfList toSign = BdfList.of(groupId, timestamp, memberList,
						index, bytes);
				byte[] signature = clientHelper.sign(GroupMedia.LABEL_PART,
						toSign, member.getPrivateKey());
				Message part = clientHelper.createMessage(groupId, timestamp,
						BdfList.of(MEDIA_PART.getInt(), memberList, index,
								bytes, signature));
				manifest.ids.add(part.getId());
				parts.add(part);
			}
			GroupMessage post = createGroupMessage(groupId, timestamp,
					parentId, member, manifest.encode(), previousMsgId);
			return new GroupImageMessage(post, parts);
		} catch (GeneralSecurityException e) {
			throw new IllegalArgumentException(e);
		} catch (FormatException e) {
			throw new AssertionError(e);
		}
	}
}
