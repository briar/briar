package app.kliq.lite.android.blog;

import java.util.List;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import app.kliq.lite.R;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
class BlogPostAdapter extends ListAdapter<BlogPostItem, BlogPostViewHolder> {

	private static final Object SOCIAL = new Object();

	private final boolean authorClickable;
	private final OnBlogPostClickListener listener;

	BlogPostAdapter(boolean authorClickable, OnBlogPostClickListener listener) {
		super(new DiffUtil.ItemCallback<BlogPostItem>() {
			@Override
			public boolean areItemsTheSame(BlogPostItem a, BlogPostItem b) {
				return a.getId().equals(b.getId());
			}

			@Override
			public boolean areContentsTheSame(BlogPostItem a, BlogPostItem b) {
				return a.isRead() == b.isRead();
			}
		});
		this.authorClickable = authorClickable;
		this.listener = listener;
	}

	@Override
	public BlogPostViewHolder onCreateViewHolder(ViewGroup parent,
			int viewType) {
		View v = LayoutInflater.from(parent.getContext()).inflate(
				R.layout.list_item_blog_post, parent, false);
		return new BlogPostViewHolder(v, false, listener, authorClickable);
	}

	void refreshSocial() {
		notifyItemRangeChanged(0, getItemCount(), SOCIAL);
	}

	@Override
	public void onBindViewHolder(BlogPostViewHolder ui, int position,
			List<Object> payloads) {
		if (payloads.contains(SOCIAL)) ui.bindSocial(getItem(position));
		else super.onBindViewHolder(ui, position, payloads);
	}

	@Override
	public void onViewRecycled(BlogPostViewHolder holder) {
		holder.clearMedia();
		super.onViewRecycled(holder);
	}

	@Override
	public void onBindViewHolder(BlogPostViewHolder ui, int position) {
		ui.bindItem(getItem(position));
	}

}
