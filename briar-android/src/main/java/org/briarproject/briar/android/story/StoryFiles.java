package org.briarproject.briar.android.story;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;

import org.briarproject.nullsafety.NotNullByDefault;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

import javax.annotation.Nullable;

import static org.briarproject.briar.api.blog.StoryData.MAX_BYTES;

@NotNullByDefault
class StoryFiles {

	static byte[] readAll(InputStream in, int limit) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		int n;
		while ((n = in.read(buf)) != -1) {
			if (out.size() + n > limit) throw new IOException("Too large");
			out.write(buf, 0, n);
		}
		return out.toByteArray();
	}

	static File copyToCache(Context ctx, InputStream in, int limit)
			throws IOException {
		File file = File.createTempFile("story", ".tmp", ctx.getCacheDir());
		boolean copied = false;
		try (OutputStream out = new FileOutputStream(file)) {
			byte[] buf = new byte[8192];
			int n, total = 0;
			while ((n = in.read(buf)) != -1) {
				total += n;
				if (total > limit) throw new IOException("Too large");
				out.write(buf, 0, n);
			}
			copied = true;
			return file;
		} finally {
			if (!copied) //noinspection ResultOfMethodCallIgnored
				file.delete();
		}
	}

	/**
	 * Copies the MP3 frames of the chosen part of the file.
	 */
	static byte[] clipMp3(File file, int startSeconds, int seconds)
			throws IOException {
		MediaExtractor extractor = new MediaExtractor();
		try (FileInputStream in = new FileInputStream(file)) {
			extractor.setDataSource(in.getFD());
			if (extractor.getTrackCount() < 1 || !"audio/mpeg".equals(extractor
					.getTrackFormat(0).getString(MediaFormat.KEY_MIME)))
				throw new IOException("Not MP3");
			extractor.selectTrack(0);
			long start = startSeconds * 1000000L;
			long end = start + seconds * 1000000L;
			extractor.seekTo(start, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
			ByteBuffer buf = ByteBuffer.allocate(64 * 1024);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			int n;
			while ((n = extractor.readSampleData(buf, 0)) > 0) {
				if (extractor.getSampleTime() >= end) break;
				if (out.size() + n > MAX_BYTES) throw new IOException();
				out.write(buf.array(), 0, n);
				if (!extractor.advance()) break;
			}
			if (out.size() == 0) throw new IOException("Empty clip");
			return out.toByteArray();
		} finally {
			extractor.release();
		}
	}

	/**
	 * Returns the title, artist and embedded cover, any of which may be null.
	 */
	static Object[] readTags(File file) {
		MediaMetadataRetriever r = new MediaMetadataRetriever();
		try (FileInputStream in = new FileInputStream(file)) {
			r.setDataSource(in.getFD());
			return new Object[] {
					r.extractMetadata(
							MediaMetadataRetriever.METADATA_KEY_TITLE),
					r.extractMetadata(
							MediaMetadataRetriever.METADATA_KEY_ARTIST),
					r.getEmbeddedPicture()
			};
		} catch (IOException | RuntimeException e) {
			return new Object[3];
		} finally {
			try {
				r.release();
			} catch (Exception ignored) {
			}
		}
	}

	static byte[] toJpeg(Bitmap bitmap, int maxSide) {
		float scale = Math.min(1f, maxSide /
				(float) Math.max(bitmap.getWidth(), bitmap.getHeight()));
		if (scale < 1f) {
			bitmap = Bitmap.createScaledBitmap(bitmap,
					Math.max(1, (int) (bitmap.getWidth() * scale)),
					Math.max(1, (int) (bitmap.getHeight() * scale)), true);
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out);
		return out.toByteArray();
	}

	@Nullable
	static Bitmap decode(byte[] data, int maxSide) {
		BitmapFactory.Options o = new BitmapFactory.Options();
		o.inJustDecodeBounds = true;
		BitmapFactory.decodeByteArray(data, 0, data.length, o);
		if (o.outWidth <= 0 || o.outHeight <= 0) return null;
		o.inSampleSize = 1;
		while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > maxSide)
			o.inSampleSize *= 2;
		o.inJustDecodeBounds = false;
		return BitmapFactory.decodeByteArray(data, 0, data.length, o);
	}

	/**
	 * Gives the player the data without leaving a file behind.
	 */
	static void setData(Context ctx, MediaPlayer player, byte[] data)
			throws IOException {
		File path = File.createTempFile("play", ".tmp", ctx.getCacheDir());
		try (RandomAccessFile file = new RandomAccessFile(path, "rw")) {
			if (!path.delete()) throw new IOException();
			file.write(data);
			player.setDataSource(file.getFD(), 0, data.length);
		}
	}
}
