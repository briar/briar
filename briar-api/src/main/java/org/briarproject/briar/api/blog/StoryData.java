package org.briarproject.briar.api.blog;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.nullsafety.NotNullByDefault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * The content of a story, carried as the media of a blog post.
 */
@NotNullByDefault
public class StoryData {

	public static final String MIME = "application/x-briar-story";
	public static final long LIFETIME_MS = 24 * 60 * 60 * 1000L;
	public static final int MAX_BYTES = 2 * 1024 * 1024;

	public static final int NONE = 0, IMAGE = 1, VIDEO = 2;

	private static final int MAGIC = 0x42535431;

	public String title = "", artist = "";
	/** Centre of the sticker as a fraction of the canvas, and its scale. */
	public float x = 0.5f, y = 0.7f, scale = 1f;
	public int visualType = NONE;
	public byte[] visual = new byte[0];
	public byte[] audio = new byte[0];
	public byte[] cover = new byte[0];

	public byte[] encode() throws FormatException {
		try {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			DataOutputStream out = new DataOutputStream(bytes);
			out.writeInt(MAGIC);
			out.writeUTF(title);
			out.writeUTF(artist);
			out.writeFloat(x);
			out.writeFloat(y);
			out.writeFloat(scale);
			out.writeByte(visualType);
			write(out, visual);
			write(out, audio);
			write(out, cover);
			if (bytes.size() > MAX_BYTES) throw new FormatException();
			return bytes.toByteArray();
		} catch (IOException e) {
			throw new FormatException();
		}
	}

	public static StoryData decode(byte[] data) throws FormatException {
		if (data.length > MAX_BYTES) throw new FormatException();
		try {
			DataInputStream in =
					new DataInputStream(new ByteArrayInputStream(data));
			if (in.readInt() != MAGIC) throw new FormatException();
			StoryData s = new StoryData();
			s.title = in.readUTF();
			s.artist = in.readUTF();
			s.x = clamp(in.readFloat(), 0f, 1f);
			s.y = clamp(in.readFloat(), 0f, 1f);
			s.scale = clamp(in.readFloat(), 0.5f, 2f);
			s.visualType = in.readByte();
			if (s.visualType < NONE || s.visualType > VIDEO)
				throw new FormatException();
			s.visual = read(in);
			s.audio = read(in);
			s.cover = read(in);
			if (in.available() != 0) throw new FormatException();
			return s;
		} catch (IOException e) {
			throw new FormatException();
		}
	}

	private static float clamp(float value, float min, float max) {
		if (Float.isNaN(value)) return min;
		return Math.max(min, Math.min(max, value));
	}

	private static void write(DataOutputStream out, byte[] b)
			throws IOException {
		out.writeInt(b.length);
		out.write(b);
	}

	private static byte[] read(DataInputStream in) throws IOException {
		int length = in.readInt();
		// Check before allocating: the length comes from the sender
		if (length < 0 || length > in.available()) throw new FormatException();
		byte[] b = new byte[length];
		in.readFully(b);
		return b;
	}
}
