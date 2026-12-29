package org.briarproject.briar.android.blog;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.Toast;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.FutureTarget;

import org.briarproject.briar.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutionException;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

final class BlogMedia {
	private static final int LIMIT = 2 * 1024 * 1024;
	final Uri uri;
	final boolean video;
	final String mime;
	final byte[] data;
	final Bitmap preview;

	private BlogMedia(Uri uri, String mime, byte[] data,
			@Nullable Bitmap preview) {
		this.uri = uri;
		this.mime = mime;
		this.video = mime.equals("video/mp4");
		this.data = data;
		this.preview = preview;
	}

	static BlogMedia read(Context ctx, Uri uri) throws IOException {
		if (!"content".equals(uri.getScheme())) throw new IOException();
		String mime = ctx.getContentResolver().getType(uri);
		if (mime == null) throw new IOException();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (mime.equals("video/mp4")) {
			try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
				if (in == null) throw new IOException();
				byte[] buf = new byte[8192];
				int n;
				while ((n = in.read(buf)) != -1) {
					if (n == 0 || out.size() + n > LIMIT) throw new IOException();
					out.write(buf, 0, n);
				}
			}
			byte[] data = out.toByteArray();
			MediaMetadataRetriever retriever = new MediaMetadataRetriever();
			try (RandomAccessFile file = videoFile(ctx, data)) {
				retriever.setDataSource(file.getFD(), 0, data.length);
				int width = Integer.parseInt(retriever.extractMetadata(
						MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
				int height = Integer.parseInt(retriever.extractMetadata(
						MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
				if (width <= 0 || height <= 0 || width > 4096 || height > 4096 ||
						width * height > 4096 * 2160) throw new IOException();
				Bitmap frame = retriever.getFrameAtTime(0);
				if (frame == null) throw new IOException();
				// A full-size frame can use over 30 MB of memory
				float scale = Math.min(1f,
						1280f / Math.max(frame.getWidth(), frame.getHeight()));
				if (scale < 1f) {
					frame = Bitmap.createScaledBitmap(frame,
							Math.max(1, (int) (frame.getWidth() * scale)),
							Math.max(1, (int) (frame.getHeight() * scale)), true);
				}
				return new BlogMedia(uri, "video/mp4", data, frame);
			} finally {
				retriever.release();
			}
		}
		if (!mime.startsWith("image/")) throw new IOException();
		Context app = ctx.getApplicationContext();
		FutureTarget<Bitmap> target = Glide.with(app).asBitmap().load(uri)
				.diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
				.fitCenter().submit(1280, 1280);
		try {
			Bitmap bitmap = target.get();
			if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out) ||
					out.size() > LIMIT) throw new IOException();
			return new BlogMedia(uri, "image/jpeg", out.toByteArray(),
					bitmap.copy(Bitmap.Config.ARGB_8888, false));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException(e);
		} catch (ExecutionException e) {
			throw new IOException(e);
		} finally {
			Glide.with(app).clear(target);
		}
	}

	// Unlink before writing any bytes. The player duplicates the descriptor.
	private static RandomAccessFile videoFile(Context ctx, byte[] data)
			throws IOException {
		if (data.length < 12 || data.length > LIMIT || data[4] != 'f' ||
				data[5] != 't' || data[6] != 'y' || data[7] != 'p')
			throw new IOException();
		File path = File.createTempFile("clip", ".mp4", ctx.getCacheDir());
		RandomAccessFile file = new RandomAccessFile(path, "rw");
		try {
			if (!path.delete()) throw new IOException();
			file.write(data);
			file.seek(0);
			return file;
		} catch (IOException e) {
			file.close();
			throw e;
		}
	}

	static final int CLIP_SECONDS = 30;

	// MP3 frames are self-contained, so copying them yields a playable clip
	static BlogMedia readAudio(Context ctx, Uri uri, int startSeconds)
			throws IOException {
		if (!"content".equals(uri.getScheme())) throw new IOException();
		MediaExtractor extractor = new MediaExtractor();
		try {
			extractor.setDataSource(ctx, uri, null);
			if (extractor.getTrackCount() < 1 || !"audio/mpeg".equals(extractor
					.getTrackFormat(0).getString(MediaFormat.KEY_MIME)))
				throw new IOException();
			extractor.selectTrack(0);
			long start = startSeconds * 1000000L;
			long end = start + CLIP_SECONDS * 1000000L;
			extractor.seekTo(start, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
			ByteBuffer buf = ByteBuffer.allocate(64 * 1024);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			int n;
			while ((n = extractor.readSampleData(buf, 0)) > 0) {
				if (extractor.getSampleTime() >= end) break;
				if (out.size() + n > LIMIT) throw new IOException();
				out.write(buf.array(), 0, n);
				if (!extractor.advance()) break;
			}
			if (out.size() == 0) throw new IOException();
			return new BlogMedia(uri, "audio/mpeg", out.toByteArray(), null);
		} finally {
			extractor.release();
		}
	}

	static void playAudio(Context ctx, byte[] data) {
		MediaPlayer player = new MediaPlayer();
		try {
			File path = File.createTempFile("clip", ".mp3", ctx.getCacheDir());
			try (RandomAccessFile file = new RandomAccessFile(path, "rw")) {
				if (!path.delete()) throw new IOException();
				file.write(data);
				player.setDataSource(file.getFD(), 0, data.length);
			}
			player.prepare();
		} catch (IOException | RuntimeException e) {
			player.release();
			Toast.makeText(ctx, R.string.blog_unavailable, Toast.LENGTH_SHORT).show();
			return;
		}
		AlertDialog dialog = new AlertDialog.Builder(ctx)
				.setMessage(R.string.blog_playing)
				.setPositiveButton(R.string.blog_stop, null).create();
		dialog.setOnDismissListener(d -> player.release());
		player.setOnCompletionListener(mp -> dialog.dismiss());
		dialog.show();
		player.start();
	}

	void show(Context ctx) {
		if (mime.startsWith("audio/")) playAudio(ctx, data);
		else if (video) play(ctx, data);
		else {
			ImageView image = new ImageView(ctx);
			image.setAdjustViewBounds(true);
			image.setImageBitmap(preview);
			AlertDialog dialog = new AlertDialog.Builder(ctx).setView(image).create();
			dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
			dialog.show();
		}
	}

	static void play(Context ctx, byte[] data) {
		SurfaceView surface = new SurfaceView(ctx);
		surface.setSecure(true);
		AlertDialog dialog = new AlertDialog.Builder(ctx).setView(surface).create();
		dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
		MediaPlayer player = new MediaPlayer();
		try (RandomAccessFile file = videoFile(ctx, data)) {
			player.setDataSource(file.getFD(), 0, data.length);
		} catch (IOException | RuntimeException e) {
			player.release();
			Toast.makeText(ctx, R.string.blog_unavailable, Toast.LENGTH_SHORT).show();
			return;
		}
		dialog.setOnDismissListener(d -> player.release());
		player.setOnErrorListener((mp, what, extra) -> {
			dialog.dismiss();
			Toast.makeText(ctx, R.string.blog_unavailable, Toast.LENGTH_SHORT).show();
			return true;
		});
		player.setOnCompletionListener(mp -> dialog.dismiss());
		player.setOnPreparedListener(mp -> {
			if (!dialog.isShowing()) return;
			int w = mp.getVideoWidth(), h = mp.getVideoHeight();
			if (w <= 0 || h <= 0) {
				dialog.dismiss();
				return;
			}
			float scale = Math.min(surface.getWidth() / (float) w,
					ctx.getResources().getDisplayMetrics().heightPixels * 0.75f / h);
			android.widget.FrameLayout.LayoutParams params = new android.widget.FrameLayout.LayoutParams(
					(int) (w * scale), (int) (h * scale), android.view.Gravity.CENTER);
			surface.setLayoutParams(params);
			mp.start();
		});
		surface.getHolder().addCallback(new SurfaceHolder.Callback() {
			private boolean preparing;
			@Override public void surfaceCreated(SurfaceHolder holder) {
				// The surface can be recreated, or arrive after the player
				// was released. Neither must crash the app.
				try {
					player.setDisplay(holder);
					if (!preparing) {
						preparing = true;
						player.prepareAsync();
					}
				} catch (RuntimeException e) {
					dialog.dismiss();
				}
			}
			@Override public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {}
			@Override public void surfaceDestroyed(SurfaceHolder holder) {
				// This can be called while the dialog is being dismissed.
				// Dismissing again from here would crash, so do it later.
				new Handler(Looper.getMainLooper()).post(dialog::dismiss);
			}
		});
		dialog.show();
	}
}
