package app.kliq.lite.android.blog;

import android.content.Context;
import android.content.Intent;
import android.text.Spanned;
import android.text.util.Linkify;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Button;
import android.widget.Toast;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import android.widget.TextView;

import org.briarproject.bramble.api.sync.MessageId;
import app.kliq.lite.R;
import app.kliq.lite.android.view.AuthorView;
import org.briarproject.briar.api.blog.BlogCommentHeader;
import org.briarproject.briar.api.blog.BlogPostHeader;
import org.briarproject.nullsafety.NotNullByDefault;

import androidx.annotation.UiThread;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static app.kliq.lite.android.activity.BriarActivity.GROUP_ID;
import static app.kliq.lite.android.blog.BlogPostFragment.POST_ID;
import static app.kliq.lite.android.util.UiUtils.TEASER_LENGTH;
import static app.kliq.lite.android.util.UiUtils.getSpanned;
import static app.kliq.lite.android.util.UiUtils.getTeaser;
import static app.kliq.lite.android.util.UiUtils.makeLinksClickable;
import static app.kliq.lite.android.view.AuthorView.COMMENTER;
import static app.kliq.lite.android.view.AuthorView.REBLOGGER;
import static app.kliq.lite.android.view.AuthorView.RSS_FEED_REBLOGGED;

@UiThread
@NotNullByDefault
class BlogPostViewHolder extends RecyclerView.ViewHolder {

	private final Context ctx;
	private final ViewGroup layout;
	private final AuthorView reblogger;
	private final AuthorView author;
	private final View actions;
	private final Button likeButton, commentButton, reblogButton;
	private int socialBinding;
	private final ImageView image;
	private final Button play;
	private int binding;
	private final TextView text;
	private final ViewGroup commentContainer;
	private final boolean fullText, authorClickable;
	private final int padding;

	private final OnBlogPostClickListener listener;

	BlogPostViewHolder(View v, boolean fullText,
			OnBlogPostClickListener listener, boolean authorClickable) {
		super(v);
		this.fullText = fullText;
		this.listener = listener;
		this.authorClickable = authorClickable;

		ctx = v.getContext();
		layout = v.findViewById(R.id.postLayout);
		reblogger = v.findViewById(R.id.rebloggerView);
		author = v.findViewById(R.id.authorView);
		actions = v.findViewById(R.id.postActions);
		likeButton = v.findViewById(R.id.likeButton);
		commentButton = v.findViewById(R.id.postCommentButton);
		reblogButton = v.findViewById(R.id.shareButton);
		image = v.findViewById(R.id.blogImage);
		play = v.findViewById(R.id.blogPlay);
		text = v.findViewById(R.id.textView);
		commentContainer = v.findViewById(R.id.commentContainer);
		padding = ctx.getResources()
				.getDimensionPixelSize(R.dimen.listitem_vertical_margin);
	}

	void hideReblogButton() {
		actions.setVisibility(GONE);
	}

	void updateDate(long time) {
		author.setDate(time);
	}

	void setTransitionName(MessageId id) {
		ViewCompat.setTransitionName(layout, getTransitionName(id));
	}

	private String getTransitionName(MessageId id) {
		return "blogPost" + id.hashCode();
	}

	void bindItem(BlogPostItem item) {
		setTransitionName(item.getId());
		bindMedia(item);
		bindSocial(item);
		if (!fullText) {
			layout.setClickable(true);
			layout.setOnClickListener(v -> listener.onBlogPostClick(item));
		}

		boolean isReblog = item instanceof BlogCommentItem;

		// author and date
		BlogPostHeader post = item.getPostHeader();
		author.setAuthor(post.getAuthor(), post.getAuthorInfo());
		author.setDate(post.getTimestamp());
		author.setPersona(
				item.isRssFeed() ? AuthorView.RSS_FEED : AuthorView.NORMAL);
		// TODO make author clickable more often #624
		if (authorClickable && !isReblog) {
			author.setAuthorClickable(v -> listener.onAuthorClick(item));
		} else {
			author.setAuthorNotClickable();
		}

		// post text
		Spanned postText = getSpanned(item.getText());
		if (fullText) {
			text.setText(postText);
			text.setTextIsSelectable(true);
			makeLinksClickable(text, listener::onLinkClick);
		} else {
			text.setTextIsSelectable(false);
			if (postText.length() > TEASER_LENGTH)
				postText = getTeaser(ctx, postText);
			text.setText(postText);
		}

		// reblog button
		reblogButton.setOnClickListener(v -> {
			Intent i = new Intent(ctx, ReblogActivity.class);
			i.putExtra(GROUP_ID, item.getGroupId().getBytes());
			i.putExtra(POST_ID, item.getId().getBytes());
			ctx.startActivity(i);
		});

		commentButton.setOnClickListener(v -> {
			Intent i = new Intent(ctx, BlogCommentsActivity.class);
			i.putExtra(GROUP_ID, item.getGroupId().getBytes());
			i.putExtra(POST_ID, item.getPostHeader().getId().getBytes());
			ctx.startActivity(i);
		});

		// comments
		commentContainer.removeAllViews();
		if (isReblog) {
			onBindComment((BlogCommentItem) item, authorClickable);
		} else {
			reblogger.setVisibility(GONE);
		}
	}

	void bindSocial(BlogPostItem item) {
		int token = ++socialBinding;
		likeButton.setText(R.string.blog_like);
		likeButton.setSelected(false);
		commentButton.setText(R.string.blog_comment);
		BlogPostItem.Social social = item.social;
		if (social == null) return;
		BlogPostItem.SocialCallback callback = result -> likeButton.post(() -> {
			if (socialBinding != token) return;
			likeButton.setEnabled(true);
			likeButton.setSelected(result.isLikedByUs());
			likeButton.setText(ctx.getString(result.isLikedByUs() ?
					R.string.blog_liked_count : R.string.blog_like_count,
					result.getLikes()));
			commentButton.setText(ctx.getString(R.string.blog_comment_count,
					result.getComments().size()));
		});
		likeButton.setEnabled(true);
		likeButton.setOnClickListener(v -> {
			likeButton.setEnabled(false);
			social.load(true, callback);
		});
		social.load(false, callback);
	}

	void clearMedia() {
		binding++;
		Glide.with(image).clear(image);
		image.setImageDrawable(null);
		image.setVisibility(GONE);
		play.setVisibility(GONE);
		play.setOnClickListener(null);
	}

	private void bindMedia(BlogPostItem item) {
		clearMedia();
		BlogPostItem.MediaLoader loader = item.loader;
		if (loader == null) return;
		int token = binding;
		loader.load(false, (type, data) -> image.post(() -> {
			if (binding != token || !image.isAttachedToWindow()) return;
			boolean audio = "audio/mpeg".equals(type);
			play.setText(audio ? R.string.blog_play_music : R.string.blog_play);
			if (audio || "video/mp4".equals(type)) {
				play.setEnabled(true);
				play.setVisibility(VISIBLE);
				play.setOnClickListener(v -> {
					play.setEnabled(false);
					loader.load(true, (clipType, bytes) -> play.post(() -> {
						if (binding != token || !play.isAttachedToWindow()) return;
						play.setEnabled(true);
						if (bytes != null && audio) BlogMedia.playAudio(ctx, bytes);
						else if (bytes != null) BlogMedia.play(ctx, bytes);
						else Toast.makeText(ctx, R.string.blog_unavailable,
								Toast.LENGTH_SHORT).show();
					}));
				});
			} else if (data != null) {
				image.setVisibility(VISIBLE);
				Glide.with(image).asBitmap().load(data).override(1280, 1280)
						.fitCenter().diskCacheStrategy(DiskCacheStrategy.NONE)
						.skipMemoryCache(true).into(image);
			}
		}));
	}

	private void onBindComment(BlogCommentItem item, boolean authorClickable) {
		// reblogger
		reblogger.setAuthor(item.getAuthor(), item.getAuthorInfo());
		reblogger.setDate(item.getTimestamp());
		if (authorClickable) {
			reblogger.setAuthorClickable(v -> listener.onAuthorClick(item));
		} else {
			reblogger.setAuthorNotClickable();
		}
		reblogger.setVisibility(VISIBLE);
		reblogger.setPersona(REBLOGGER);

		author.setPersona(item.getHeader().getRootPost().isRssFeed() ?
				RSS_FEED_REBLOGGED : COMMENTER);

		// comments
		// TODO use nested RecyclerView instead like we do for Image Attachments
		for (BlogCommentHeader c : item.getComments()) {
			View v = LayoutInflater.from(ctx).inflate(
					R.layout.list_item_blog_comment, commentContainer, false);

			AuthorView author = v.findViewById(R.id.authorView);
			TextView text = v.findViewById(R.id.textView);

			author.setAuthor(c.getAuthor(), c.getAuthorInfo());
			author.setDate(c.getTimestamp());
			// TODO make author clickable #624

			text.setText(c.getComment());
			Linkify.addLinks(text, Linkify.WEB_URLS);
			text.setMovementMethod(null);
			if (fullText) {
				text.setTextIsSelectable(true);
				makeLinksClickable(text, listener::onLinkClick);
			}

			commentContainer.addView(v);
		}
	}
}
