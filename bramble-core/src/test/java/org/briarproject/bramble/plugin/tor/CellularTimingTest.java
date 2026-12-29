package org.briarproject.bramble.plugin.tor;

import org.briarproject.bramble.api.network.CellularNetworkType;
import org.briarproject.bramble.api.network.NetworkStatus;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class CellularTimingTest {
	@Test public void adaptsToNetworkChanges() {
		NetworkStatus g2 = new NetworkStatus(true, false, false, CellularNetworkType.G2);
		NetworkStatus g3 = new NetworkStatus(true, false, false, CellularNetworkType.G3);
		NetworkStatus wifi = new NetworkStatus(true, true, false);
		assertEquals(180000, CellularTiming.readTimeout(60000, g2));
		assertEquals(120000, CellularTiming.readTimeout(60000, g3));
		assertEquals(60000, CellularTiming.readTimeout(60000, wifi));
		assertEquals(60000, CellularTiming.poll(60000, g2));
		assertEquals(180000, CellularTiming.poll(600000, g2));
		assertEquals(120000, CellularTiming.poll(600000, g3));
		assertEquals(600000, CellularTiming.poll(600000, wifi));
		assertEquals(Integer.MAX_VALUE, CellularTiming.readTimeout(Integer.MAX_VALUE, g2));
	}
}
