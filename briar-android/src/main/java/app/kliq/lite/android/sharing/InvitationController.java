package app.kliq.lite.android.sharing;

import org.briarproject.bramble.api.db.DbException;
import app.kliq.lite.android.controller.ActivityLifecycleController;
import app.kliq.lite.android.controller.handler.ExceptionHandler;
import app.kliq.lite.android.controller.handler.ResultExceptionHandler;
import org.briarproject.briar.api.sharing.InvitationItem;
import org.briarproject.nullsafety.NotNullByDefault;

import java.util.Collection;

@NotNullByDefault
public interface InvitationController<I extends InvitationItem>
		extends ActivityLifecycleController {

	void loadInvitations(boolean clear,
			ResultExceptionHandler<Collection<I>, DbException> handler);

	void respondToInvitation(I item, boolean accept,
			ExceptionHandler<DbException> handler);

	interface InvitationListener {

		void loadInvitations(boolean clear);

	}

}
