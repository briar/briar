package app.kliq.lite.android.story;

import org.briarproject.bramble.api.network.NetworkStatus;
import org.briarproject.bramble.api.network.ResumableDownload;
import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.briarproject.nullsafety.NotNullByDefault;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Searches Audius. The client passed in must connect through Tor.
 */
@NotNullByDefault
class AudiusClient {

	private static final String BASE = "https://api.audius.co/v1/tracks/";
	private static final String APP = "kliq-stories";

	static class Track {
		final String id, title, artist, artwork;

		private Track(String id, String title, String artist, String artwork) {
			this.id = id;
			this.title = title;
			this.artist = artist;
			this.artwork = artwork;
		}
	}

	private static final Pattern RANGE =
			Pattern.compile("bytes (\\d{1,18})-\\d{1,18}/(\\d{1,18})");

	private final OkHttpClient client;

	AudiusClient(OkHttpClient torClient) {
		client = torClient.newBuilder()
				.readTimeout(90, TimeUnit.SECONDS)
				.build();
	}

	List<Track> search(String query) throws IOException {
		String clean = ArabicSearch.clean(query);
		if (clean.isEmpty()) return new ArrayList<>();
		List<Track> tracks = fetchTracks(clean);
		String folded = ArabicSearch.fold(clean);
		if (tracks.isEmpty() && !folded.equals(clean)) return fetchTracks(folded);
		return tracks;
	}

	private List<Track> fetchTracks(String query) throws IOException {
		HttpUrl url = HttpUrl.get(BASE + "search").newBuilder()
				.addQueryParameter("query", query)
				.addQueryParameter("app_name", APP)
				.build();
		try (Response r = execute(url.toString())) {
			byte[] body = StoryFiles.readAll(stream(r), 2 * 1024 * 1024);
			JSONArray data = new JSONObject(new String(body, "UTF-8"))
					.getJSONArray("data");
			List<Track> tracks = new ArrayList<>();
			for (int i = 0; i < data.length() && tracks.size() < 20; i++) {
				JSONObject t = data.getJSONObject(i);
				if (!t.optBoolean("is_streamable", true)) continue;
				JSONObject user = t.optJSONObject("user");
				JSONObject art = t.optJSONObject("artwork");
				tracks.add(new Track(t.getString("id"),
						t.optString("title"),
						user == null ? "" : user.optString("name"),
						art == null ? "" : art.optString("150x150")));
			}
			return tracks;
		} catch (JSONException e) {
			throw new IOException(e);
		}
	}

	Response stream(Track t) throws IOException {
		HttpUrl url = HttpUrl.get(BASE).newBuilder()
				.addPathSegment(t.id)
				.addPathSegment("stream")
				.addQueryParameter("app_name", APP)
				.build();
		return execute(url.toString());
	}

	void download(Track t, File file, long limit, NetworkStatus status)
			throws IOException {
		HttpUrl url = HttpUrl.get(BASE).newBuilder()
				.addPathSegment(t.id)
				.addPathSegment("stream")
				.addQueryParameter("app_name", APP)
				.build();
		ResumableDownload.download(offset -> open(url.toString(), offset),
				file, limit, status, Thread::sleep);
	}

	private ResumableDownload.Part open(String url, long offset)
			throws IOException {
		Request.Builder request = new Request.Builder().url(url)
				.header("Accept-Encoding", "identity");
		if (offset > 0) request.header("Range", "bytes=" + offset + "-");
		Response r = client.newCall(request.build()).execute();
		boolean opened = false;
		try {
			if (!r.isSuccessful()) throw new IOException("HTTP " + r.code());
			ResponseBody body = r.body();
			if (body == null) throw new IOException("Empty response");
			long start = 0, total = body.contentLength();
			if (r.code() == 206) {
				String range = r.header("Content-Range");
				Matcher m = range == null ? null : RANGE.matcher(range);
				if (m == null || !m.matches()) {
					throw new IOException("Bad Content-Range");
				}
				start = Long.parseLong(m.group(1));
				total = Long.parseLong(m.group(2));
			}
			// Closing the stream also closes the response
			ResumableDownload.Part part = new ResumableDownload.Part(
					body.byteStream(), start, total);
			opened = true;
			return part;
		} finally {
			if (!opened) r.close();
		}
	}

	Response execute(String url) throws IOException {
		if (!url.startsWith("https://")) throw new IOException("Not HTTPS");
		Response r = client.newCall(new Request.Builder().url(url).build())
				.execute();
		if (!r.isSuccessful()) {
			r.close();
			throw new IOException("HTTP " + r.code());
		}
		return r;
	}

	static InputStream stream(Response r) throws IOException {
		ResponseBody body = r.body();
		if (body == null) throw new IOException("Empty response");
		return body.byteStream();
	}
}
