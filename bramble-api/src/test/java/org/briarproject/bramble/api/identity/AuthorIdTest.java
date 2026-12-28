package org.briarproject.bramble.api.identity;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class AuthorIdTest {

	@Test
	public void testKliqIdentityDomainSeparation() {
		assertEquals("app.kliq.protocol/identity/AUTHOR_ID/v1", AuthorId.LABEL);
		assertFalse(AuthorId.LABEL.contains("org.briarproject"));
	}
}
