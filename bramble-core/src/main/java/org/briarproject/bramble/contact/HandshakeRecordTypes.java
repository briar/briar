package org.briarproject.bramble.contact;

/**
 * Record types for the handshake protocol.
 */
interface HandshakeRecordTypes {

	byte RECORD_TYPE_EPHEMERAL_PUBLIC_KEY = 0;

	byte RECORD_TYPE_PROOF_OF_OWNERSHIP = 1;

	byte RECORD_TYPE_MINOR_VERSION = 2;

	/** First record exchanged by KLIQ peers to identify the network. */
	byte RECORD_TYPE_NETWORK_ID = 3;
}
