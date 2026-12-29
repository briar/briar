package org.briarproject.bramble.keyagreement;

import org.briarproject.bramble.api.keyagreement.KeyAgreementConnection;
import org.briarproject.bramble.api.plugin.TransportId;
import org.briarproject.bramble.api.plugin.duplex.DuplexTransportConnection;
import org.briarproject.bramble.test.SettableClock;
import org.jmock.integration.junit4.JUnitRuleMockery;
import org.junit.Rule;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class ConnectionChooserImplTest {

	@Rule public final JUnitRuleMockery context = new JUnitRuleMockery();
	private final ConnectionChooser chooser = new ConnectionChooserImpl(
			new SettableClock(new AtomicLong()), Runnable::run);

	@Test(timeout = 3000)
	public void noRoutesReturnsWithoutTimeout() throws Exception {
		assertNull(chooser.poll(60000));
	}

	@Test(timeout = 3000)
	public void exhaustedRoutesReturnWithoutTimeout() throws Exception {
		chooser.submit(() -> null);
		chooser.submit(() -> { throw new IOException(); });
		assertNull(chooser.poll(60000));
	}

	@Test(timeout = 3000)
	public void keepsIncomingResultAfterOtherRouteFails() throws Exception {
		KeyAgreementConnection incoming = new KeyAgreementConnection(
				context.mock(DuplexTransportConnection.class), new TransportId("test"));
		chooser.submit(() -> incoming);
		chooser.submit(() -> null);
		assertSame(incoming, chooser.poll(60000));
	}
}
