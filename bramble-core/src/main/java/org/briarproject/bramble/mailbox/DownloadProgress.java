package org.briarproject.bramble.mailbox;

import org.briarproject.bramble.mailbox.MailboxApi.ApiException;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.briarproject.bramble.api.mailbox.MailboxConstants.MAX_FILE_BYTES;

/** Owned by one queued download. Never persist an incomplete HTTP body. */
final class DownloadProgress {
	private final ByteArrayOutputStream data = new ByteArrayOutputStream();
	private String tag;
	private long total = -1;

	static final class Interrupted extends IOException {
		final DownloadProgress progress;

		Interrupted(IOException cause, DownloadProgress progress) {
			super(cause);
			this.progress = progress;
		}
	}

	void prepare(Request.Builder request) {
		if (tag != null && data.size() > 0 && data.size() < total) {
			request.header("Range", "bytes=" + data.size() + "-");
			request.header("If-Range", tag);
		} else reset();
	}

	private void reset() {
		data.reset();
		tag = null;
		total = -1;
	}

	void read(Response response, int chunkSize) throws IOException, ApiException {
		ResponseBody body = response.body();
		String etag = response.header("ETag");
		try {
			if (body == null || !"identity".equalsIgnoreCase(
					response.header("Content-Encoding", "identity"))) throw new ApiException();
			long length = body.contentLength();
			if (response.code() == 200) {
				reset();
				if (response.header("Content-Range") != null || length > MAX_FILE_BYTES)
					throw new ApiException();
				total = length;
				if (etag != null && etag.matches("\\\"[!#-~]*\\\"")) tag = etag;
			} else if (response.code() == 206) {
				String range = "bytes " + data.size() + "-" + (total - 1) + "/" + total;
				if (tag == null || !tag.equals(etag) || data.size() == 0 ||
						!range.equals(response.header("Content-Range")) ||
						(length >= 0 && length != total - data.size())) throw new ApiException();
			} else throw new ApiException();
			InputStream in = body.byteStream();
			byte[] buffer = new byte[chunkSize];
			int n;
			while ((n = in.read(buffer)) != -1) {
				if (data.size() + n > (total < 0 ? MAX_FILE_BYTES : total))
					throw new ApiException();
				data.write(buffer, 0, n);
			}
			if (total >= 0 && data.size() != total) throw new EOFException();
		} catch (ApiException e) {
			reset();
			throw e;
		} catch (IOException e) {
			if (tag != null && data.size() > 0 && data.size() < total)
				throw new Interrupted(e, this);
			reset();
			throw e;
		}
	}

	void writeTo(OutputStream out) throws IOException {
		data.writeTo(out);
	}
}
