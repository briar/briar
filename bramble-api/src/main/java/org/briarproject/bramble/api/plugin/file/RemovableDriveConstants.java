package org.briarproject.bramble.api.plugin.file;

import org.briarproject.bramble.api.plugin.TransportId;

public interface RemovableDriveConstants {

	TransportId ID = new TransportId("app.kliq.protocol/transport/drive");

	String PROP_PATH = "path";
	String PROP_URI = "uri";
	String PROP_SUPPORTED = "supported";
}
