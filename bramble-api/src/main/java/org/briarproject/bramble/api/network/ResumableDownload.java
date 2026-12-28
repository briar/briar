package org.briarproject.bramble.api.network;

import org.briarproject.nullsafety.NotNullByDefault;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;

/**
 * Downloads into a file, continuing from the bytes already received when the
 * connection drops.
 */
@NotNullByDefault
public final class ResumableDownload {

	public interface Source {
		/**
		 * Opens the data, if possible starting at the given offset.
		 */
		Part open(long offset) throws IOException;
	}

	public static final class Part {

		private final InputStream in;
		private final long start, total;

		/**
		 * @param start The offset of the first byte of the stream
		 * @param total The size of the whole file, or -1 if unknown
		 */
		public Part(InputStream in, long start, long total) {
			this.in = in;
			this.start = start;
			this.total = total;
		}
	}

	public interface Sleeper {
		void sleep(long ms) throws InterruptedException;
	}

	private ResumableDownload() {
	}

	public static void download(Source source, File file, long limit,
			NetworkStatus status, Sleeper sleeper) throws IOException {
		ResumableTransfer transfer = null;
		long offset = 0, furthest = 0;
		int failures = 0;
		try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
			out.setLength(0);
			while (true) {
				try {
					Part part = source.open(offset);
					try (InputStream in = part.in) {
						if (part.start != offset) {
							// The server can't resume, so start again
							if (part.start != 0) {
								throw new IOException("Wrong range");
							}
							offset = 0;
							transfer = null;
							out.setLength(0);
						}
						if (part.total > limit) throw new TooLargeException();
						if (part.total >= 0) {
							if (transfer == null ||
									transfer.getTotalBytes() != part.total) {
								if (offset > part.total) {
									throw new IOException("Size changed");
								}
								transfer = new ResumableTransfer(part.total,
										status);
								transfer.resumeFrom(offset);
							}
						}
						out.seek(offset);
						byte[] buf = new byte[AdaptiveTransfer.chunkSize(status)];
						int n;
						while ((n = in.read(buf)) != -1) {
							if (offset + n > limit) throw new TooLargeException();
							if (transfer != null) {
								if (offset + n > transfer.getTotalBytes()) {
									throw new IOException("Too much data");
								}
								transfer.acknowledge(n);
							}
							out.write(buf, 0, n);
							offset += n;
						}
						if (transfer == null || transfer.isComplete()) return;
						throw new IOException("Incomplete");
					}
				} catch (TooLargeException e) {
					throw e;
				} catch (IOException e) {
					// The connection may drop after the last byte
					if (transfer != null && transfer.isComplete()) return;
					// Only progress beyond the furthest point resets the count
					if (offset > furthest) {
						furthest = offset;
						failures = 0;
					}
					if (++failures > AdaptiveTransfer.maxRetries(status)) throw e;
					try {
						sleeper.sleep(AdaptiveTransfer.retryDelayMs(status,
								failures - 1));
					} catch (InterruptedException i) {
						Thread.currentThread().interrupt();
						throw new InterruptedIOException();
					}
				}
			}
		}
	}

	private static final class TooLargeException extends IOException {
		private TooLargeException() {
			super("Too large");
		}
	}
}
