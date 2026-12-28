package org.briarproject.bramble.api.plugin;

import org.briarproject.bramble.api.mailbox.MailboxConstants;
import org.briarproject.bramble.api.plugin.file.RemovableDriveConstants;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TransportNamespaceTest {

	@Test
	public void testTransportIdsUseKliqNamespace() {
		assertEquals("app.kliq.protocol/transport/bluetooth",
				BluetoothConstants.ID.getString());
		assertEquals("app.kliq.protocol/transport/lan",
				LanTcpConstants.ID.getString());
		assertEquals("app.kliq.protocol/transport/tor",
				TorConstants.ID.getString());
		assertEquals("app.kliq.protocol/transport/wan",
				WanTcpConstants.ID.getString());
		assertEquals("app.kliq.protocol/transport/drive",
				RemovableDriveConstants.ID.getString());
		assertEquals("app.kliq.protocol/transport/mailbox",
				MailboxConstants.ID.getString());
	}
}
