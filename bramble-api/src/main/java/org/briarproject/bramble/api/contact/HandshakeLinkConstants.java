package org.briarproject.bramble.api.contact;

import java.util.regex.Pattern;

public interface HandshakeLinkConstants {

	/**
	 * The current version of the handshake link format.
	 */
	int FORMAT_VERSION = 1;

	/**
	 * The length of a base32-encoded handshake link in bytes, excluding the
	 * 'kliq://' prefix.
	 */
	int BASE32_LINK_BYTES = 53;

	/**
	 * The length of a raw handshake link in bytes, before base32 encoding.
	 */
	int RAW_LINK_BYTES = 33;

	/**
	 * Regular expression for matching handshake links, including or excluding
	 * the 'kliq://' prefix.
	 */
	Pattern LINK_REGEX =
			Pattern.compile("(?<![a-zA-Z0-9_:/.-])(kliq://)?([a-z2-7]{" +
					BASE32_LINK_BYTES + "})(?![a-zA-Z0-9_])");

	/**
	 * Label for hashing handshake public keys to calculate their identifiers.
	 */
	String ID_LABEL = "app.kliq.protocol/contact/HANDSHAKE_KEY_ID/v1";
}
