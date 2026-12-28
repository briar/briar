package app.kliq.lite.android.story;

import org.briarproject.bramble.api.network.NetworkManager;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.api.WeakSingletonProvider;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.identity.IdentityManager;
import org.briarproject.bramble.api.identity.LocalAuthor;
import org.briarproject.bramble.api.lifecycle.IoExecutor;
import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.activity.BriarActivity;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.StoryData;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;

import javax.annotation.Nullable;
import javax.inject.Inject;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument;
import androidx.appcompat.app.AlertDialog;
import okhttp3.OkHttpClient;
import okhttp3.Response;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class StoryComposerActivity extends BriarActivity {

	private static final int MAX_SONG = 20 * 1024 * 1024;

	@Inject
	@IoExecutor
	Executor io;
	@Inject
	volatile IdentityManager identityManager;
	@Inject
	volatile BlogManager blogManager;
	@Inject
	WeakSingletonProvider<OkHttpClient> httpClientProvider;
	@Inject
	volatile NetworkManager networkManager;

	private final StoryData story = new StoryData();
	private final ActivityResultLauncher<String[]> visualPicker =
			registerForActivityResult(new OpenDocument(), this::pickVisual);
	private final ActivityResultLauncher<String[]> musicPicker =
			registerForActivityResult(new OpenDocument(), this::pickMusic);

	private StoryStage stage;
	private Button publish;
	private EditText title, artist, start, length;
	// The full song, kept in the cache until the activity closes
	@Nullable
	private File song;
	private boolean busy;

	@Override
	public void injectActivity(ActivityComponent component) {
		component.inject(this);
	}

	@Override
	public void onCreate(@Nullable Bundle state) {
		super.onCreate(state);
		setTitle(R.string.story_new);

		LinearLayout root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setFitsSystemWindows(true);

		FrameLayout preview = new FrameLayout(this);
		stage = new StoryStage(this);
		preview.addView(stage, new FrameLayout.LayoutParams(-1, -1,
				Gravity.CENTER));
		root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 3));

		LinearLayout form = new LinearLayout(this);
		form.setOrientation(LinearLayout.VERTICAL);
		int gap = getResources().getDimensionPixelSize(R.dimen.margin_medium);
		form.setPadding(gap * 2, gap, gap * 2, gap * 2);
		form.setBackgroundResource(R.color.card_background);
		button(form, R.string.story_add_visual, () ->
				visualPicker.launch(new String[] {"image/*", "video/mp4"}));
		button(form, R.string.story_add_music, () ->
				musicPicker.launch(new String[] {"audio/mpeg"}));
		button(form, R.string.story_search_music, this::askSearch);
		title = field(form, R.string.story_title, InputType.TYPE_CLASS_TEXT);
		artist = field(form, R.string.story_artist, InputType.TYPE_CLASS_TEXT);
		start = field(form, R.string.story_start, InputType.TYPE_CLASS_NUMBER);
		length = field(form, R.string.story_length,
				InputType.TYPE_CLASS_NUMBER);
		start.setText("0");
		length.setText("15");
		button(form, R.string.story_preview, this::updatePreview);
		publish = button(form, R.string.story_publish, this::publish);
		ScrollView scroll = new ScrollView(this);
		scroll.addView(form);
		root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 2));
		setContentView(root);
	}

	private Button button(LinearLayout parent, int text, Runnable action) {
		Button b = new Button(this);
		b.setText(text);
		b.setAllCaps(false);
		b.setMinHeight(getResources().getDimensionPixelSize(R.dimen.text_input_height));
		b.setOnClickListener(v -> {
			if (!busy) action.run();
		});
		parent.addView(b);
		return b;
	}

	private EditText field(LinearLayout parent, int hint, int inputType) {
		EditText e = new EditText(this);
		e.setHint(hint);
		e.setInputType(inputType);
		int gap = getResources().getDimensionPixelSize(R.dimen.margin_medium);
		e.setBackgroundResource(R.drawable.kliq_composer);
		e.setPaddingRelative(gap * 2, gap, gap * 2, gap);
		e.setMinHeight(getResources().getDimensionPixelSize(R.dimen.text_input_height));
		e.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.topMargin = gap;
		parent.addView(e, lp);
		return e;
	}

	private static int number(EditText e, int fallback) {
		try {
			return Integer.parseInt(e.getText().toString());
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	private interface Work {
		Runnable run() throws Exception;
	}

	// Runs the work in the background, then its result on the UI thread
	private void work(Work work) {
		busy = true;
		publish.setEnabled(false);
		io.execute(() -> {
			try {
				Runnable result = work.run();
				runOnUiThreadUnlessDestroyed(() -> {
					done();
					result.run();
				});
			} catch (Exception e) {
				runOnUiThreadUnlessDestroyed(() -> {
					done();
					toast(R.string.story_failed);
				});
			}
		});
	}

	private void done() {
		busy = false;
		publish.setEnabled(true);
	}

	private void toast(int text) {
		Toast.makeText(this, text, Toast.LENGTH_LONG).show();
	}

	private void pickVisual(@Nullable Uri uri) {
		if (uri == null || !"content".equals(uri.getScheme())) return;
		String mime = getContentResolver().getType(uri);
		if (mime == null) return;
		work(() -> {
			byte[] data;
			int type;
			if (mime.equals("video/mp4")) {
				try (InputStream in =
						getContentResolver().openInputStream(uri)) {
					if (in == null) throw new IOException();
					data = StoryFiles.readAll(in, StoryData.MAX_BYTES);
				}
				checkVideo(uri);
				type = StoryData.VIDEO;
			} else {
				data = compressImage(uri);
				type = StoryData.IMAGE;
			}
			return () -> {
				story.visual = data;
				story.visualType = type;
				updatePreview();
			};
		});
	}

	private void checkVideo(Uri uri) throws IOException {
		MediaMetadataRetriever r = new MediaMetadataRetriever();
		try {
			r.setDataSource(this, uri);
			if (r.getFrameAtTime(0) == null) throw new IOException();
		} finally {
			try {
				r.release();
			} catch (Exception ignored) {
			}
		}
	}

	private byte[] compressImage(Uri uri)
			throws ExecutionException, InterruptedException {
		// Glide applies the EXIF rotation; re-encoding drops the metadata
		Bitmap bitmap = Glide.with(getApplicationContext()).asBitmap()
				.load(uri).diskCacheStrategy(DiskCacheStrategy.NONE)
				.skipMemoryCache(true).fitCenter().submit(1080, 1920).get();
		return StoryFiles.toJpeg(bitmap, 1920);
	}

	private void pickMusic(@Nullable Uri uri) {
		if (uri == null || !"content".equals(uri.getScheme())) return;
		work(() -> {
			File file;
			try (InputStream in = getContentResolver().openInputStream(uri)) {
				if (in == null) throw new IOException();
				file = StoryFiles.copyToCache(this, in, MAX_SONG);
			}
			Object[] tags = StoryFiles.readTags(file);
			byte[] cover = cover((byte[]) tags[2]);
			return () -> useSong(file, (String) tags[0], (String) tags[1],
					cover);
		});
	}

	private static byte[] cover(@Nullable byte[] picture) {
		if (picture == null) return new byte[0];
		Bitmap b = StoryFiles.decode(picture, 512);
		return b == null ? new byte[0] : StoryFiles.toJpeg(b, 200);
	}

	private void useSong(File file, @Nullable String songTitle,
			@Nullable String songArtist, byte[] cover) {
		deleteSong();
		song = file;
		title.setText(songTitle == null ? "" : songTitle);
		artist.setText(songArtist == null ? "" : songArtist);
		story.cover = cover;
		updatePreview();
	}

	private void askSearch() {
		EditText query = new EditText(this);
		new AlertDialog.Builder(this)
				.setTitle(R.string.story_search_music)
				.setMessage(R.string.story_search_notice)
				.setView(query)
				.setPositiveButton(android.R.string.search_go, (d, w) ->
						search(query.getText().toString().trim()))
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private void search(String query) {
		if (query.isEmpty()) return;
		toast(R.string.story_loading);
		work(() -> {
			AudiusClient audius = new AudiusClient(httpClientProvider.get());
			List<AudiusClient.Track> tracks = audius.search(query);
			return () -> showResults(audius, tracks);
		});
	}

	private void showResults(AudiusClient audius,
			List<AudiusClient.Track> tracks) {
		if (tracks.isEmpty()) {
			toast(R.string.story_no_results);
			return;
		}
		String[] names = new String[tracks.size()];
		for (int i = 0; i < names.length; i++) {
			names[i] = tracks.get(i).title + " — " + tracks.get(i).artist;
		}
		new AlertDialog.Builder(this)
				.setItems(names,
						(d, i) -> download(audius, tracks.get(i)))
				.show();
	}

	private void download(AudiusClient audius, AudiusClient.Track track) {
		toast(R.string.story_loading);
		work(() -> {
			File file = File.createTempFile("story", ".tmp", getCacheDir());
			boolean downloaded = false;
			try {
				audius.download(track, file, MAX_SONG,
						networkManager.getNetworkStatus());
				downloaded = true;
			} finally {
				if (!downloaded) //noinspection ResultOfMethodCallIgnored
					file.delete();
			}
			byte[] art = new byte[0];
			if (!track.artwork.isEmpty()) {
				try (Response r = audius.execute(track.artwork)) {
					art = cover(StoryFiles.readAll(AudiusClient.stream(r),
							1024 * 1024));
				} catch (IOException ignored) {
					// The cover is optional
				}
			}
			byte[] cover = art;
			return () -> useSong(file, track.title, track.artist, cover);
		});
	}

	// Cuts the chosen part of the song, then shows the result
	private void updatePreview() {
		prepare(() -> {
			if (story.visualType != StoryData.NONE || story.audio.length > 0)
				stage.show(story, true, null);
		});
	}

	private void prepare(Runnable then) {
		story.title = limit(title.getText().toString());
		story.artist = limit(artist.getText().toString());
		File file = song;
		if (file == null) {
			then.run();
			return;
		}
		int from = Math.max(0, number(start, 0));
		int seconds = Math.max(5, Math.min(30, number(length, 15)));
		stage.release();
		work(() -> {
			byte[] clip = StoryFiles.clipMp3(file, from, seconds);
			return () -> {
				story.audio = clip;
				then.run();
			};
		});
	}

	private static String limit(String s) {
		return s.length() > 100 ? s.substring(0, 100) : s;
	}

	private void publish() {
		prepare(() -> {
			if (story.visualType == StoryData.NONE && story.audio.length == 0) {
				toast(R.string.story_empty);
				return;
			}
			byte[] data;
			try {
				data = story.encode();
			} catch (FormatException e) {
				toast(R.string.story_too_large);
				return;
			}
			busy = true;
			publish.setEnabled(false);
			runOnDbThread(() -> {
				try {
					LocalAuthor a = identityManager.getLocalAuthor();
					blogManager.addLocalMediaPost(
							blogManager.getPersonalBlog(a).getId(),
							System.currentTimeMillis(), a, "", StoryData.MIME,
							data);
					runOnUiThreadUnlessDestroyed(() -> {
						toast(R.string.story_published);
						finish();
					});
				} catch (DbException | FormatException
						| GeneralSecurityException e) {
					runOnUiThreadUnlessDestroyed(() -> {
						done();
						toast(R.string.story_failed);
					});
				}
			});
		});
	}

	@Override
	public void onStop() {
		super.onStop();
		// Stop the music when leaving the screen
		stage.release();
	}

	@Override
	protected void onDestroy() {
		deleteSong();
		super.onDestroy();
	}

	private void deleteSong() {
		if (song != null) //noinspection ResultOfMethodCallIgnored
			song.delete();
		song = null;
	}
}
