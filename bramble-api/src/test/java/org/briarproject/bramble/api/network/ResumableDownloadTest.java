package org.briarproject.bramble.api.network;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class ResumableDownloadTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private final NetworkStatus status =
			new NetworkStatus(true, false, false, CellularNetworkType.G2);
	private final byte[] data = new byte[10000];
	private final List<Long> offsets = new ArrayList<>();

	public ResumableDownloadTest() {
		new Random(1).nextBytes(data);
	}

	// Each connection drops after the given number of bytes
	private InputStream dropping(int from, int bytes) {
		return new FilterInputStream(new ByteArrayInputStream(data, from,
				data.length - from)) {
			private int left = bytes;

			@Override
			public int read(byte[] b) throws IOException {
				if (left == 0) throw new IOException("Dropped");
				int n = super.read(b, 0, Math.min(b.length, left));
				if (n > 0) left -= n;
				return n;
			}
		};
	}

	@Test
	public void testResumesFromReceivedBytes() throws Exception {
		File file = folder.newFile();
		ResumableDownload.download(offset -> {
			offsets.add(offset);
			return new ResumableDownload.Part(
					dropping((int) offset, 4000), offset, data.length);
		}, file, data.length, status, ms -> {
		});
		assertArrayEquals(data, Files.readAllBytes(file.toPath()));
		assertEquals(Arrays.asList(0L, 4000L, 8000L), offsets);
	}

	@Test
	public void testStartsAgainIfServerIgnoresRange() throws Exception {
		File file = folder.newFile();
		ResumableDownload.download(offset -> {
			offsets.add(offset);
			int bytes = offsets.size() == 1 ? 4000 : data.length + 1;
			return new ResumableDownload.Part(dropping(0, bytes), 0,
					data.length);
		}, file, data.length, status, ms -> {
		});
		assertArrayEquals(data, Files.readAllBytes(file.toPath()));
	}

	@Test(expected = IOException.class)
	public void testGivesUpWithoutProgress() throws Exception {
		ResumableDownload.download(offset -> {
			throw new IOException("Offline");
		}, folder.newFile(), data.length, status, ms -> {
		});
	}
}
