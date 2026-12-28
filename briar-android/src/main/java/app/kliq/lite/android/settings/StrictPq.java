package app.kliq.lite.android.settings;

import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.settings.SettingsManager;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.logging.Logger;

import static java.util.logging.Level.WARNING;
import static java.util.logging.Logger.getLogger;
import static org.briarproject.bramble.util.LogUtils.logException;

@NotNullByDefault
public class StrictPq {

	public static final String PREF_STRICT_PQ = "pref_key_strict_pq";

	private static final Logger LOG = getLogger(StrictPq.class.getName());

	/**
	 * Must be called on a background thread. Assumes strict mode if the
	 * setting can't be read.
	 */
	public static boolean isEnabled(SettingsManager settingsManager) {
		try {
			return settingsManager
					.getSettings(SettingsFragment.SETTINGS_NAMESPACE)
					.getBoolean(PREF_STRICT_PQ, false);
		} catch (DbException e) {
			logException(LOG, WARNING, e);
			return true;
		}
	}
}
