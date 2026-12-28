package app.kliq.lite.android.contact;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.MenuItem;
import android.widget.PopupMenu;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import org.briarproject.bramble.api.contact.ContactId;
import org.briarproject.bramble.api.db.DatabaseExecutor;
import org.briarproject.bramble.api.db.DbException;
import org.briarproject.bramble.api.db.TransactionManager;
import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.contact.add.nearby.AddNearbyContactActivity;
import app.kliq.lite.android.contact.add.remote.AddContactActivity;
import app.kliq.lite.android.contact.add.remote.PendingContactListActivity;
import app.kliq.lite.android.conversation.ConversationActivity;
import app.kliq.lite.android.fragment.BaseFragment;
import app.kliq.lite.android.story.Stories;
import app.kliq.lite.android.story.StoryViewerActivity;
import app.kliq.lite.android.util.BriarSnackbarBuilder;
import app.kliq.lite.android.view.BriarRecyclerView;
import org.briarproject.briar.api.blog.BlogManager;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

import org.briarproject.bramble.api.event.Event;
import org.briarproject.bramble.api.event.EventBus;
import org.briarproject.bramble.api.event.EventListener;
import org.briarproject.bramble.api.identity.IdentityManager;
import org.briarproject.bramble.api.identity.LocalAuthor;
import app.kliq.lite.android.story.StoryComposerActivity;
import app.kliq.lite.android.view.AuthorView;
import org.briarproject.briar.api.blog.event.BlogPostAddedEvent;
import org.briarproject.briar.api.identity.AuthorInfo;
import org.briarproject.briar.api.identity.AuthorManager;
import de.hdodenhof.circleimageview.CircleImageView;
import javax.annotation.Nullable;
import javax.inject.Inject;

import androidx.annotation.UiThread;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import static com.google.android.material.snackbar.BaseTransientBottomBar.LENGTH_INDEFINITE;
import static app.kliq.lite.android.conversation.ConversationActivity.CONTACT_ID;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class ContactListFragment extends BaseFragment
		implements OnContactClickListener<ContactListItem>,
		EventListener {

	public static final String TAG = ContactListFragment.class.getName();

	private static final Logger LOG =
			Logger.getLogger(ContactListFragment.class.getName());

	@Inject
	ViewModelProvider.Factory viewModelFactory;

	@Inject
	TransactionManager db;
	@Inject
	BlogManager blogManager;
	@Inject
	@DatabaseExecutor
	Executor dbExecutor;
	@Inject
	EventBus eventBus;
	@Inject
	IdentityManager identityManager;
	@Inject
	AuthorManager authorManager;

	private CircleImageView myPicture;
	private boolean hasOwnStory;

	private ContactListViewModel viewModel;
	private final ContactListAdapter adapter = new ContactListAdapter(this,
			c -> startActivity(
					StoryViewerActivity.intent(requireContext(), c)));
	private List<ContactListItem> contacts = Collections.emptyList();
	private BriarRecyclerView list;
	private FloatingActionButton addContactButton;
	@Nullable
	private PopupMenu contactActionsMenu;

	/**
	 * The Snackbar is non-null when shown and null otherwise.
	 * Use {@link #showSnackBar()} and {@link #dismissSnackBar()} to interact.
	 */
	@Nullable
	private Snackbar snackbar = null;

	public static ContactListFragment newInstance() {
		Bundle args = new Bundle();
		ContactListFragment fragment = new ContactListFragment();
		fragment.setArguments(args);
		return fragment;
	}

	@Override
	public String getUniqueTag() {
		return TAG;
	}

	@Override
	public void injectFragment(ActivityComponent component) {
		component.inject(this);
		viewModel = new ViewModelProvider(this, viewModelFactory)
				.get(ContactListViewModel.class);
	}

	@Nullable
	@Override
	public View onCreateView(LayoutInflater inflater,
			@Nullable ViewGroup container,
			@Nullable Bundle savedInstanceState) {
		requireActivity().setTitle(R.string.contact_list_button);

		View contentView = inflater.inflate(R.layout.fragment_contact_list,
				container, false);

		addContactButton = contentView.findViewById(R.id.speedDial);
		contactActionsMenu = new PopupMenu(requireContext(), addContactButton);
		contactActionsMenu.getMenuInflater().inflate(R.menu.contact_list_actions,
				contactActionsMenu.getMenu());
		contactActionsMenu.setOnMenuItemClickListener(this::onMenuItemClick);
		addContactButton.setOnClickListener(view -> {
			if (contactActionsMenu != null) contactActionsMenu.show();
		});

		myPicture = contentView.findViewById(R.id.myStoryPicture);
		myPicture.setOnClickListener(v -> startActivity(hasOwnStory ?
				StoryViewerActivity.intent(requireContext(), null) :
				new Intent(requireContext(), StoryComposerActivity.class)));
		View.OnClickListener compose = v -> startActivity(
				new Intent(requireContext(), StoryComposerActivity.class));
		contentView.findViewById(R.id.myStoryText).setOnClickListener(compose);
		contentView.findViewById(R.id.myStoryAdd).setOnClickListener(compose);

		list = contentView.findViewById(R.id.list);
		list.setLayoutManager(new LinearLayoutManager(requireContext()));
		list.setAdapter(adapter);
		list.setEmptyImage(R.drawable.il_empty_state_contact_list);
		list.setEmptyText(getString(R.string.no_contacts));
		list.setEmptyAction(getString(R.string.no_contacts_action));

		viewModel.getContactListItems()
				.observe(getViewLifecycleOwner(), result -> {
					result.onError(this::handleException).onSuccess(items -> {
						adapter.submitList(items);
						contacts = items;
						loadStories();
					});
				});
		viewModel.getHasPendingContacts()
				.observe(getViewLifecycleOwner(), hasPending -> {
					if (hasPending) showSnackBar();
					else dismissSnackBar();
				});

		return contentView;
	}

	@Override
	public void onItemClick(View view, ContactListItem item) {
		Intent i = new Intent(getActivity(), ConversationActivity.class);
		ContactId contactId = item.getContact().getId();
		i.putExtra(CONTACT_ID, contactId.getInt());
		startActivity(i);
	}

	private boolean onMenuItemClick(MenuItem item) {
		if (item.getItemId() == R.id.action_add_contact_nearby) {
			Intent intent =
					new Intent(getContext(), AddNearbyContactActivity.class);
			startActivity(intent);
			return true;
		} else if (item.getItemId() == R.id.action_add_contact_remotely) {
			startActivity(new Intent(getContext(), AddContactActivity.class));
			return true;
		}
		return false;
	}

	@Override
	public void onStart() {
		super.onStart();
		eventBus.addListener(this);
		viewModel.clearAllContactNotifications();
		viewModel.clearAllContactAddedNotifications();
		viewModel.loadContacts();
		viewModel.checkForPendingContacts();
		list.startPeriodicUpdate();
		loadStories();
	}

	@Override
	public void eventOccurred(Event e) {
		// Show a new story's ring without leaving the screen
		if (e instanceof BlogPostAddedEvent) loadStories();
	}

	private void loadStories() {
		List<ContactListItem> items = contacts;
		dbExecutor.execute(() -> {
			Map<ContactId, Boolean> withStory = new HashMap<>();
			try {
				db.transaction(true, txn -> {
					for (ContactListItem item : items) {
						Stories.Status status = Stories.getStatus(txn,
								blogManager, item.getContact().getAuthor());
						if (status != Stories.Status.NONE) {
							withStory.put(item.getContact().getId(),
									status == Stories.Status.NEW);
						}
					}
				});
				LocalAuthor me = identityManager.getLocalAuthor();
				AuthorInfo info = authorManager.getMyAuthorInfo();
				boolean own = db.transactionWithResult(true, txn ->
						!Stories.getActive(txn, blogManager, me).isEmpty());
				Activity activity = getActivity();
				if (activity != null) activity.runOnUiThread(() -> {
					if (getView() == null) return;
					adapter.setStories(withStory);
					showOwnStory(me, info, own);
				});
			} catch (DbException e) {
				LOG.warning("Could not load stories: " + e);
			}
		});
	}

	private void showOwnStory(LocalAuthor me, AuthorInfo info, boolean story) {
		hasOwnStory = story;
		AuthorView.setAvatar(myPicture, me.getId(), info);
		float dp = getResources().getDisplayMetrics().density;
		myPicture.setBorderWidth((int) ((story ? 3 : 1) * dp));
		myPicture.setBorderColor(story ? 0xffe1306c : 0xff808080);
	}

	@Override
	public void onStop() {
		super.onStop();
		eventBus.removeListener(this);
		list.stopPeriodicUpdate();
		dismissSnackBar();
		// Dismiss the contact actions menu when leaving the screen.
		if (contactActionsMenu != null) contactActionsMenu.dismiss();
	}

	@UiThread
	private void showSnackBar() {
		if (snackbar != null) return;
		View v = requireView();
		int stringRes = R.string.pending_contact_requests_snackbar;
		snackbar = new BriarSnackbarBuilder()
				.setAction(R.string.show, view -> showPendingContactList())
				.make(v, stringRes, LENGTH_INDEFINITE);
		snackbar.show();
	}

	@UiThread
	private void dismissSnackBar() {
		if (snackbar == null) return;
		snackbar.dismiss();
		snackbar = null;
	}

	private void showPendingContactList() {
		Intent i = new Intent(getContext(), PendingContactListActivity.class);
		startActivity(i);
	}
}
