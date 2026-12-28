package org.briarproject.briar.blog;

import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.sync.MessageId;
import org.briarproject.bramble.test.TestDatabaseConfigModule;
import org.briarproject.briar.api.blog.Blog;
import org.briarproject.briar.api.blog.BlogPost;
import org.briarproject.briar.api.blog.BlogSocialManager;
import org.briarproject.briar.api.blog.PostSocial;
import org.briarproject.briar.test.BriarIntegrationTest;
import org.briarproject.briar.test.BriarIntegrationTestComponent;
import org.briarproject.briar.test.DaggerBriarIntegrationTestComponent;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BlogSocialIntegrationTest
		extends BriarIntegrationTest<BriarIntegrationTestComponent> {

	@Override
	protected void createComponents() {
		BriarIntegrationTestComponent component =
				DaggerBriarIntegrationTestComponent.builder().build();
		BriarIntegrationTestComponent.Helper.injectEagerSingletons(component);
		component.inject(this);

		c0 = DaggerBriarIntegrationTestComponent.builder()
				.testDatabaseConfigModule(new TestDatabaseConfigModule(t0Dir))
				.build();
		BriarIntegrationTestComponent.Helper.injectEagerSingletons(c0);

		c1 = DaggerBriarIntegrationTestComponent.builder()
				.testDatabaseConfigModule(new TestDatabaseConfigModule(t1Dir))
				.build();
		BriarIntegrationTestComponent.Helper.injectEagerSingletons(c1);

		c2 = DaggerBriarIntegrationTestComponent.builder()
				.testDatabaseConfigModule(new TestDatabaseConfigModule(t2Dir))
				.build();
		BriarIntegrationTestComponent.Helper.injectEagerSingletons(c2);
	}

	@Test
	public void testLikesAndCommentsReachOtherFollowers() throws Exception {
		Blog blog0 = blogFactory.createBlog(author0);
		BlogPost post = blogPostFactory.createBlogPost(blog0.getId(),
				c0.getClock().currentTimeMillis(), null, author0, "post");
		c0.getBlogManager().addLocalPost(post);
		sync0To1(1, true);
		sync0To2(1, true);

		BlogSocialManager social0 = c0.getBlogSocialManager();
		BlogSocialManager social1 = c1.getBlogSocialManager();
		BlogSocialManager social2 = c2.getBlogSocialManager();

		// A follower likes and comments
		social1.toggleLike(blog0.getId(), post.getMessage().getId());
		social1.addComment(blog0.getId(), post.getMessage().getId(), "hi");
		sync1To0(2, true);
		// The blog owner passes both on to the other follower
		sync0To2(2, true);

		PostSocial s =
				social2.getPostSocial(blog0.getId(), post.getMessage().getId());
		assertEquals(1, s.getLikes());
		assertFalse(s.isLikedByUs());
		assertEquals("hi", s.getComments().get(0).getText());
		assertTrue(social1.getPostSocial(blog0.getId(),
				post.getMessage().getId()).isLikedByUs());

		// Unlike
		social1.toggleLike(blog0.getId(), post.getMessage().getId());
		sync1To0(1, true);
		assertEquals(0, social0.getPostSocial(blog0.getId(),
				post.getMessage().getId()).getLikes());
	}

	@Test
	public void testEditAndDeleteComment() throws Exception {
		Blog blog0 = blogFactory.createBlog(author0);
		BlogPost post = blogPostFactory.createBlogPost(blog0.getId(),
				c0.getClock().currentTimeMillis(), null, author0, "post");
		c0.getBlogManager().addLocalPost(post);
		sync0To1(1, true);

		BlogSocialManager social0 = c0.getBlogSocialManager();
		BlogSocialManager social1 = c1.getBlogSocialManager();
		MessageId postId = post.getMessage().getId();

		social1.addComment(blog0.getId(), postId, "first");
		sync1To0(1, true);
		PostSocial.Comment c =
				social0.getPostSocial(blog0.getId(), postId).getComments()
						.get(0);
		assertFalse(c.isOurs());

		social1.editComment(blog0.getId(), postId, c.getId(), "second");
		sync1To0(1, true);
		c = social0.getPostSocial(blog0.getId(), postId).getComments().get(0);
		assertEquals("second", c.getText());
		assertTrue(c.isEdited());

		social1.deleteComment(blog0.getId(), postId, c.getId());
		sync1To0(1, true);
		assertTrue(social0.getPostSocial(blog0.getId(), postId).getComments()
				.isEmpty());
	}

	@Test(expected = DbException.class)
	public void testCannotDeleteOthersComment() throws Exception {
		Blog blog0 = blogFactory.createBlog(author0);
		BlogPost post = blogPostFactory.createBlogPost(blog0.getId(),
				c0.getClock().currentTimeMillis(), null, author0, "post");
		c0.getBlogManager().addLocalPost(post);
		sync0To1(1, true);
		MessageId postId = post.getMessage().getId();
		c1.getBlogSocialManager().addComment(blog0.getId(), postId, "mine");
		sync1To0(1, true);
		MessageId commentId = c0.getBlogSocialManager()
				.getPostSocial(blog0.getId(), postId).getComments().get(0)
				.getId();
		c0.getBlogSocialManager()
				.deleteComment(blog0.getId(), postId, commentId);
	}
}
