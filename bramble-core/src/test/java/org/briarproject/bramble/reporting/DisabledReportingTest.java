package org.briarproject.bramble.reporting;

import org.briarproject.bramble.api.crypto.CryptoComponent;
import org.briarproject.bramble.api.plugin.TorConstants;
import org.briarproject.bramble.api.plugin.event.TransportActiveEvent;
import org.briarproject.bramble.api.reporting.DevConfig;
import org.briarproject.bramble.test.BrambleMockTestCase;
import org.jmock.Expectations;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.concurrent.Executor;

import javax.net.SocketFactory;

import static org.junit.Assert.assertEquals;

public class DisabledReportingTest extends BrambleMockTestCase {

	private final DevConfig config = context.mock(DevConfig.class);
	private final DevReporterImpl reporter = new DevReporterImpl(
			context.mock(Executor.class), context.mock(CryptoComponent.class),
			config, SocketFactory.getDefault());

	@Before
	public void disableReports() {
		context.checking(new Expectations() {{
			oneOf(config).getDevOnionAddress();
			will(returnValue(""));
		}});
	}

	@Test
	public void torDoesNotScheduleWork() {
		reporter.eventOccurred(new TransportActiveEvent(TorConstants.ID));
	}

	@Test
	public void doesNotReadReportDirectory() {
		assertEquals(0, reporter.sendReports());
	}

	@Test(expected = FileNotFoundException.class)
	public void rejectsWriteBeforeKeyLookup() throws Exception {
		reporter.encryptReportToFile(new File("."), "unused", "test");
	}
}
