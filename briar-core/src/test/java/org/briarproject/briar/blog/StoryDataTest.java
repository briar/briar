package org.briarproject.briar.blog;

import org.briarproject.bramble.api.FormatException;
import org.briarproject.bramble.test.BrambleTestCase;
import org.briarproject.briar.api.blog.StoryData;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class StoryDataTest extends BrambleTestCase {

	@Test
	public void testRoundTrip() throws Exception {
		StoryData s = new StoryData();
		s.title = "أغنية";
		s.artist = "artist";
		s.x = 0.25f;
		s.visualType = StoryData.IMAGE;
		s.visual = new byte[] {1, 2, 3};
		s.audio = new byte[] {4, 5};
		StoryData t = StoryData.decode(s.encode());
		assertEquals(s.title, t.title);
		assertEquals(s.artist, t.artist);
		assertEquals(0.25f, t.x, 0f);
		assertEquals(StoryData.IMAGE, t.visualType);
		assertArrayEquals(s.visual, t.visual);
		assertArrayEquals(s.audio, t.audio);
		assertEquals(0, t.cover.length);
	}

	@Test(expected = FormatException.class)
	public void testRejectsTruncatedData() throws Exception {
		StoryData s = new StoryData();
		s.audio = new byte[100];
		byte[] data = s.encode();
		byte[] truncated = new byte[data.length - 50];
		System.arraycopy(data, 0, truncated, 0, truncated.length);
		StoryData.decode(truncated);
	}
}
