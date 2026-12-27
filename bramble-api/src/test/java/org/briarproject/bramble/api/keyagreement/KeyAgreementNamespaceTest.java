package org.briarproject.bramble.api.keyagreement;

import org.briarproject.bramble.api.mailbox.MailboxConstants;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class KeyAgreementNamespaceTest {

	@Test
	public void testKliqContactIntroductionNamespace() {
		assertEquals(2, KeyAgreementConstants.QR_FORMAT_ID);
		assertEquals(1, KeyAgreementConstants.PROTOCOL_VERSION);
		assertEquals(KeyAgreementConstants.PROTOCOL_VERSION,
				KeyAgreementConstants.QR_FORMAT_VERSION);
		assertEquals(3, MailboxConstants.QR_FORMAT_ID);
		assertTrue(KeyAgreementConstants.SHARED_SECRET_LABEL.startsWith("app.kliq.protocol/"));
		assertTrue(KeyAgreementConstants.MASTER_KEY_LABEL.startsWith("app.kliq.protocol/"));
	}
}
