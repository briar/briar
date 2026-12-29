package org.briarproject.briar.blog;

import org.briarproject.bramble.api.db.MessageDeletedException;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.system.TimeTravelModule;
import org.briarproject.bramble.test.TestDatabaseConfigModule;
import org.briarproject.briar.api.blog.Blog;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.briar.api.blog.StoryData;
import org.briarproject.briar.test.BriarIntegrationTest;
import org.briarproject.briar.test.BriarIntegrationTestComponent;
import org.briarproject.briar.test.DaggerBriarIntegrationTestComponent;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.ExpectedException;

import java.io.File;

import static org.briarproject.bramble.api.cleanup.CleanupManager.BATCH_DELAY_MS;
import static org.briarproject.bramble.test.TestUtils.getRandomBytes;
import static org.junit.Assert.assertEquals;

public class StoryExpiryIntegrationTest
		extends BriarIntegrationTest<BriarIntegrationTestComponent> {

	private BlogManager blogManager0, blogManager1;
	private Blog blog0;

	@Rule
	public ExpectedException thrown = ExpectedException.none();

	@Before
	@Override
	public void setUp() throws Exception {
		super.setUp();
		blogManager0 = c0.getBlogManager();
		blogManager1 = c1.getBlogManager();
		blog0 = blogFactory.createBlog(author0);
	}

	@Override
	protected void createComponents() {
		BriarIntegrationTestComponent component =
				DaggerBriarIntegrationTestComponent.builder().build();
		BriarIntegrationTestComponent.Helper.injectEagerSingletons(component);
		component.inject(this);

		c0 = createComponent(t0Dir);
		c1 = createComponent(t1Dir);
		c2 = createComponent(t2Dir);
	}

	private BriarIntegrationTestComponent createComponent(File dir) {
		BriarIntegrationTestComponent c =
				DaggerBriarIntegrationTestComponent.builder()
						.testDatabaseConfigModule(
								new TestDatabaseConfigModule(dir))
						.timeTravelModule(new TimeTravelModule(true))
						.build();
		BriarIntegrationTestComponent.Helper.injectEagerSingletons(c);
		return c;
	}

	@Test
	public void testStoryIsDeletedAfter24Hours() throws Exception {
		StoryData story = new StoryData();
		story.audio = getRandomBytes(40 * 1024);
		blogManager0.addLocalMediaPost(blog0.getId(),
				c0.getClock().currentTimeMillis(), author0, "",
				StoryData.MIME, story.encode());
		sync0To1(3, true);
		MessageId id = blogManager1.getPostHeaders(blog0.getId())
				.iterator().next().getId();
		waitForEvents(c0);
		waitForEvents(c1);

		// An hour before expiry both still have the story
		long hour = 60 * 60 * 1000L;
		c0.getTimeTravel().addCurrentTimeMillis(
				StoryData.LIFETIME_MS - hour);
		c1.getTimeTravel().addCurrentTimeMillis(
				StoryData.LIFETIME_MS - hour);
		assertEquals(1, blogManager0.getPostHeaders(blog0.getId()).size());
		assertEquals(1, blogManager1.getPostHeaders(blog0.getId()).size());

		c0.getTimeTravel().addCurrentTimeMillis(hour + BATCH_DELAY_MS);
		c1.getTimeTravel().addCurrentTimeMillis(hour + BATCH_DELAY_MS);
		assertEquals(0, blogManager0.getPostHeaders(blog0.getId()).size());
		assertEquals(0, blogManager1.getPostHeaders(blog0.getId()).size());
		// The content is gone too
		thrown.expect(MessageDeletedException.class);
		db1.transactionWithResult(true, txn -> db1.getMessage(txn, id));
	}
}
