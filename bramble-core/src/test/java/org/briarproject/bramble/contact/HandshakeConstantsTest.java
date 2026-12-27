package org.briarproject.bramble.contact;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HandshakeConstantsTest {

	@Test
	public void testHandshakeLabelsUseKliqDomain() {
		assertTrue(HandshakeConstants.KLIQ_NETWORK_ID.startsWith("app.kliq.protocol/"));
		assertTrue(HandshakeConstants.MASTER_KEY_LABEL_0_0.startsWith("app.kliq.protocol/"));
		assertTrue(HandshakeConstants.MASTER_KEY_LABEL_0_1.startsWith("app.kliq.protocol/"));
		assertTrue(HandshakeConstants.ALICE_PROOF_LABEL.startsWith("app.kliq.protocol/"));
		assertTrue(HandshakeConstants.BOB_PROOF_LABEL.startsWith("app.kliq.protocol/"));
		assertFalse(HandshakeConstants.MASTER_KEY_LABEL_0_1.contains("org.briarproject"));
	}
}
