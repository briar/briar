package org.briarproject.briar.api.blog;

public enum MessageType {

	POST(0),
	COMMENT(1),
	WRAPPED_POST(2),
	WRAPPED_COMMENT(3),
	MEDIA_PART(4),
	WRAPPED_MEDIA_PART(5);

	int value;

	MessageType(int value) {
		this.value = value;
	}

	public static MessageType valueOf(int value) {
		switch (value) {
			case 0:
				return POST;
			case 1:
				return COMMENT;
			case 2:
				return WRAPPED_POST;
			case 3:
				return WRAPPED_COMMENT;
			case 4:
				return MEDIA_PART;
			case 5:
				return WRAPPED_MEDIA_PART;
			default:
				throw new IllegalArgumentException();
		}
	}

	public int getInt() {
		return value;
	}
}