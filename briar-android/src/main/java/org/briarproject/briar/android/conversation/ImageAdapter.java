package org.briarproject.briar.android.conversation;

import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import org.briarproject.briar.R;
import org.briarproject.briar.android.attachment.AttachmentItem;
import org.briarproject.briar.android.conversation.glide.Radii;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.ArrayList;
import java.util.List;

import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.RecyclerView.Adapter;

import static android.content.Context.WINDOW_SERVICE;
import static java.util.Objects.requireNonNull;
import static org.briarproject.briar.android.util.UiUtils.isRtl;

@NotNullByDefault
class ImageAdapter extends Adapter<RecyclerView.ViewHolder> {
	private static final int TYPE_IMAGE = 0;
	private static final int TYPE_VOICE = 1;

	private final List<AttachmentItem> items = new ArrayList<>();
	private final ConversationListener listener;
	private final int imageSize;
	private final int radiusBig, radiusSmall;
	private final boolean isRtl;
	private ConversationMessageItem conversationItem;

	ImageAdapter(Context ctx, ConversationListener listener) {
		this.listener = listener;
		imageSize = getImageSize(ctx);
		Resources res = ctx.getResources();
		radiusBig = res.getDimensionPixelSize(R.dimen.message_bubble_radius_big);
		radiusSmall = res.getDimensionPixelSize(R.dimen.message_bubble_radius_small);
		isRtl = isRtl(ctx);
	}

	static boolean isReadyVoice(AttachmentItem item) {
		return item.getState() == AttachmentItem.State.AVAILABLE &&
				item.getMimeType().regionMatches(true, 0, "audio/", 0, 6);
	}

	@Override public int getItemViewType(int position) {
		return items.size() == 1 && isReadyVoice(items.get(position))
				? TYPE_VOICE : TYPE_IMAGE;
	}

	@Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup viewGroup, int type) {
		requireNonNull(conversationItem);
		if (type == TYPE_VOICE) {
			View v = LayoutInflater.from(viewGroup.getContext())
					.inflate(R.layout.list_item_voice, viewGroup, false);
			return new VoiceViewHolder(v);
		}
		View v = LayoutInflater.from(viewGroup.getContext())
				.inflate(R.layout.list_item_image, viewGroup, false);
		return new ImageViewHolder(v, imageSize, conversationItem.getId());
	}

	@Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
		requireNonNull(conversationItem);
		AttachmentItem item = items.get(position);
		View.OnClickListener clickListener = v -> {
			if (isReadyVoice(item)) {
				Intent intent = new Intent(v.getContext(), VoiceActivity.class);
				intent.putExtra(VoiceActivity.ATTACHMENT, item);
				v.getContext().startActivity(intent);
			} else {
				listener.onAttachmentClicked(v, conversationItem, item);
			}
		};
		if (holder instanceof VoiceViewHolder) {
			((VoiceViewHolder) holder).bind(clickListener);
			return;
		}
		ImageViewHolder imageHolder = (ImageViewHolder) holder;
		int size = items.size();
		boolean isIncoming = conversationItem.isIncoming();
		boolean hasText = conversationItem.getText() != null;
		Radii r = getRadii(position, size, isIncoming, hasText);
		imageHolder.itemView.setOnClickListener(clickListener);
		imageHolder.bind(item, r, size == 1, singleInRow(position, size));
	}

	@Override public int getItemCount() { return items.size(); }

	void setConversationItem(ConversationMessageItem item) {
		this.conversationItem = item;
		items.clear();
		items.addAll(item.getAttachments());
		notifyDataSetChanged();
	}

	private int getImageSize(Context ctx) {
		Resources res = ctx.getResources();
		WindowManager windowManager = (WindowManager) ctx.getSystemService(WINDOW_SERVICE);
		DisplayMetrics displayMetrics = new DisplayMetrics();
		if (windowManager == null)
			return res.getDimensionPixelSize(R.dimen.message_bubble_image_default);
		windowManager.getDefaultDisplay().getMetrics(displayMetrics);
		int imageSize = displayMetrics.widthPixels / 3;
		int maxSize = res.getDimensionPixelSize(R.dimen.message_bubble_image_max_width);
		return Math.min(imageSize, maxSize);
	}

	private Radii getRadii(int pos, int num, boolean isIncoming, boolean hasText) {
		boolean left = isLeft(pos);
		boolean single = num == 1;
		int topLeft;
		int topRight;
		if (single) {
			topLeft = isIncoming ? radiusSmall : radiusBig;
			topRight = !isIncoming ? radiusSmall : radiusBig;
		} else if (isTopRow(pos)) {
			topLeft = left ? (isIncoming ? radiusSmall : radiusBig) : 0;
			topRight = !left ? (!isIncoming ? radiusSmall : radiusBig) : 0;
		} else {
			topLeft = 0;
			topRight = 0;
		}
		boolean singleInRow = singleInRow(pos, num);
		int bottomLeft;
		int bottomRight;
		if (!hasText && isBottomRow(pos, num)) {
			bottomLeft = singleInRow || left ? radiusBig : 0;
			bottomRight = singleInRow || !left ? radiusBig : 0;
		} else {
			bottomLeft = 0;
			bottomRight = 0;
		}
		if (isRtl) return new Radii(topRight, topLeft, bottomRight, bottomLeft);
		return new Radii(topLeft, topRight, bottomLeft, bottomRight);
	}

	void clear() { items.clear(); notifyDataSetChanged(); }
	static boolean isTopRow(int pos) { return pos < 2; }
	static boolean isLeft(int pos) { return pos % 2 == 0; }
	static boolean isBottomRow(int pos, int num) { return num % 2 == 0 ? pos >= num - 2 : pos > num - 2; }
	static boolean singleInRow(int pos, int num) { return num % 2 != 0 && pos == num - 1; }
}
