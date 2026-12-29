package app.kliq.lite.android.privategroup.invitation;

import app.kliq.lite.android.sharing.InvitationController;
import org.briarproject.briar.api.privategroup.invitation.GroupInvitationItem;
import org.briarproject.nullsafety.NotNullByDefault;

@NotNullByDefault
interface GroupInvitationController
		extends InvitationController<GroupInvitationItem> {
}
