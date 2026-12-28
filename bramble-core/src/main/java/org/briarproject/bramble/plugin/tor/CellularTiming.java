package org.briarproject.bramble.plugin.tor;

import org.briarproject.bramble.api.network.CellularNetworkType;
import org.briarproject.bramble.api.network.NetworkStatus;

final class CellularTiming {
	private CellularTiming() {}

	private static boolean slow(NetworkStatus s) {
		return s.isConnected() && !s.isWifi() && s.isLowBandwidthCellular();
	}

	static int readTimeout(int normal, NetworkStatus s) {
		if (!slow(s) || normal == 0) return normal;
		return Math.max(normal, s.getCellularNetworkType() ==
				CellularNetworkType.G2 ? 180000 : 120000);
	}

	// Retain initial backoff, but do not wait ten minutes after repeated failures.
	static int poll(int normal, NetworkStatus s) {
		if (!slow(s)) return normal;
		return Math.min(normal, s.getCellularNetworkType() ==
				CellularNetworkType.G2 ? 180000 : 120000);
	}
}
