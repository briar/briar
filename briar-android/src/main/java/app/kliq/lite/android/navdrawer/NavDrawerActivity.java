package app.kliq.lite.android.navdrawer;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver.OnGlobalLayoutListener;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.navigation.NavigationView;
import com.google.android.material.navigation.NavigationView.OnNavigationItemSelectedListener;

import org.briarproject.bramble.api.lifecycle.LifecycleManager;
import org.briarproject.bramble.api.plugin.BluetoothConstants;
import org.briarproject.bramble.api.plugin.LanTcpConstants;
import org.briarproject.bramble.api.plugin.Plugin.State;
import org.briarproject.bramble.api.plugin.TorConstants;
import org.briarproject.bramble.api.plugin.TransportId;
import app.kliq.lite.BuildConfig;
import app.kliq.lite.R;
import app.kliq.lite.android.BriarApplication;
import app.kliq.lite.android.StartupFailureActivity;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.activity.BriarActivity;
import app.kliq.lite.android.blog.FeedFragment;
import app.kliq.lite.android.contact.ContactListFragment;
import app.kliq.lite.android.forum.ForumListFragment;
import app.kliq.lite.android.fragment.BaseFragment;
import app.kliq.lite.android.fragment.BaseFragment.BaseFragmentListener;
import app.kliq.lite.android.logout.SignOutFragment;
import app.kliq.lite.android.privategroup.list.GroupListFragment;
import app.kliq.lite.android.settings.SettingsActivity;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import javax.inject.Inject;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat;
import uk.co.samuelwall.materialtaptargetprompt.MaterialTapTargetPrompt;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static androidx.core.view.GravityCompat.START;
import static androidx.drawerlayout.widget.DrawerLayout.LOCK_MODE_LOCKED_CLOSED;
import static androidx.lifecycle.Lifecycle.State.STARTED;
import static java.util.logging.Logger.getLogger;
import static org.briarproject.bramble.api.lifecycle.LifecycleManager.LifecycleState.RUNNING;
import static org.briarproject.bramble.api.plugin.Plugin.State.ACTIVE;
import static org.briarproject.bramble.api.plugin.Plugin.State.ENABLING;
import static org.briarproject.bramble.api.plugin.Plugin.State.STARTING_STOPPING;
import static app.kliq.lite.android.BriarService.EXTRA_STARTUP_FAILED;
import static app.kliq.lite.android.BriarService.EXTRA_START_RESULT;
import static app.kliq.lite.android.TestingConstants.IS_DEBUG_BUILD;
import static app.kliq.lite.android.activity.RequestCodes.REQUEST_PASSWORD;
import static app.kliq.lite.android.navdrawer.IntentRouter.handleExternalIntent;
import static app.kliq.lite.android.util.UiUtils.getDaysUntilExpiry;
import static app.kliq.lite.android.util.UiUtils.observeOnce;
import static app.kliq.lite.android.util.UiUtils.resolveColorAttribute;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class NavDrawerActivity extends BriarActivity implements
		BaseFragmentListener, OnNavigationItemSelectedListener {

	private static final Logger LOG =
			getLogger(NavDrawerActivity.class.getName());

	private static final String CONTENT_SCHEME = "kliq-content";
	private static final String CONTENT_BASE =
			CONTENT_SCHEME + "://" + BuildConfig.APPLICATION_ID;

	public static final Uri CONTACT_URI =
			Uri.parse(CONTENT_BASE + "/contact");
	public static final Uri GROUP_URI =
			Uri.parse(CONTENT_BASE + "/group");
	public static final Uri FORUM_URI =
			Uri.parse(CONTENT_BASE + "/forum");
	public static final Uri BLOG_URI =
			Uri.parse(CONTENT_BASE + "/blog");
	public static final Uri CONTACT_ADDED_URI =
			Uri.parse(CONTENT_BASE + "/contact/added");
	public static final Uri SIGN_OUT_URI =
			Uri.parse(CONTENT_BASE + "/sign-out");

	private final List<Transport> transports = new ArrayList<>(3);
	private final MutableLiveData<ImageView> torIcon = new MutableLiveData<>();

	private NavDrawerViewModel navDrawerViewModel;
	private PluginViewModel pluginViewModel;
	private ActionBarDrawerToggle drawerToggle;

	@Inject
	ViewModelProvider.Factory viewModelFactory;

	@Inject
	LifecycleManager lifecycleManager;

	private DrawerLayout drawerLayout;
	private NavigationView navigation;
	private BottomNavigationView bottomNavigation;

	private BaseAdapter transportsAdapter;

	private final OnBackPressedCallback onBackPressedCallback =
			new OnBackPressedCallback(true) {
				@Override
				public void handleOnBackPressed() {
					if (drawerLayout.isDrawerOpen(START)) {
						drawerLayout.closeDrawer(START);
					} else {
						FragmentManager fm = getSupportFragmentManager();
						if (fm.findFragmentByTag(SignOutFragment.TAG) != null) {
							finish();
						} else if (fm.getBackStackEntryCount() == 0 &&
								fm.findFragmentByTag(ContactListFragment.TAG) ==
										null) {
							// don't start fragments in the wrong part of lifecycle (#1904)
							if (!getLifecycle().getCurrentState()
									.isAtLeast(STARTED)) {
								LOG.warning(
										"Tried to start contacts fragment in state " +
												getLifecycle().getCurrentState()
														.name());
								return;
							}
							/*
							 * This makes sure that the first fragment (ContactListFragment) the
							 * user sees is the same as the last fragment the user sees before
							 * exiting. This models the typical Google navigation behaviour such
							 * as in Gmail/Inbox.
							 */
							startFragment(ContactListFragment.newInstance(),
									R.id.nav_btn_contacts);
						} else {
							this.setEnabled(false);
							getOnBackPressedDispatcher().onBackPressed();
						}
					}
				}
			};

	@Override
	public void injectActivity(ActivityComponent component) {
		component.inject(this);
		ViewModelProvider provider =
				new ViewModelProvider(this, viewModelFactory);
		navDrawerViewModel = provider.get(NavDrawerViewModel.class);
		pluginViewModel = provider.get(PluginViewModel.class);
	}

	@Override
	public void onCreate(@Nullable Bundle state) {
		super.onCreate(state);
		exitIfStartupFailed(getIntent());
		setContentView(R.layout.activity_nav_drawer);

		BriarApplication app = (BriarApplication) getApplication();
		if (IS_DEBUG_BUILD && !app.isInstrumentationTest()) {
			navDrawerViewModel.showExpiryWarning()
					.observe(this, this::showExpiryWarning);
		}
		navDrawerViewModel.shouldAskForDozeWhitelisting().observe(this, ask -> {
			if (ask) showDozeDialog(R.string.dnkm_doze_intro);
		});

		Toolbar toolbar = setUpCustomToolbar(false);
		drawerLayout = findViewById(R.id.drawer_layout);
		navigation = findViewById(R.id.navigation);
		navigation.getMenu().findItem(R.id.nav_btn_social)
				.setVisible(BuildConfig.SOCIAL);
		bottomNavigation = findViewById(R.id.bottomNavigation);
		bottomNavigation.setOnItemSelectedListener(item -> {
			loadFragment(item.getItemId());
			navigation.setCheckedItem(item.getItemId());
			return true;
		});
		GridView transportsView = findViewById(R.id.transportsView);
		LinearLayout transportsLayout = findViewById(R.id.transports);
		transportsLayout.setOnClickListener(v -> {
			LOG.info("Starting transports activity");
			startActivity(new Intent(this, TransportsActivity.class));
		});

		drawerToggle = new ActionBarDrawerToggle(this, drawerLayout, toolbar,
				R.string.nav_drawer_open_description,
				R.string.nav_drawer_close_description) {
			@Override
			public void onDrawerOpened(View drawerView) {
				super.onDrawerOpened(drawerView);
				navDrawerViewModel.checkTransportsOnboarding();
			}
		};
		drawerLayout.addDrawerListener(drawerToggle);
		navigation.setNavigationItemSelectedListener(this);

		// Wait for the drawer to be laid out before trying to position the
		// onboarding tap target
		drawerLayout.getViewTreeObserver().addOnGlobalLayoutListener(
				new OnGlobalLayoutListener() {
					@Override
					public void onGlobalLayout() {
						drawerLayout.getViewTreeObserver()
								.removeOnGlobalLayoutListener(this);
						observeTransportsOnboarding();
					}
				});

		initializeTransports();
		transportsView.setAdapter(transportsAdapter);

		lockManager.isLockable().observe(this, this::setLockVisible);

		getOnBackPressedDispatcher().addCallback(this, onBackPressedCallback);

		if (lifecycleManager.getLifecycleState().isAfter(RUNNING)) {
			showSignOutFragment();
		}
		if (state == null) {
			// do not call this again when there's existing state
			onNewIntent(getIntent());
		}
	}

	private void observeTransportsOnboarding() {
		observeOnce(navDrawerViewModel.showTransportsOnboarding(), this,
				show -> {
					if (show) {
						observeOnce(torIcon, this,
								this::showTransportsOnboarding);
					}
				});
	}

	@Override
	public void onStart() {
		super.onStart();
		lockManager.checkIfLockable();
		if (IS_DEBUG_BUILD) {
			navDrawerViewModel.checkExpiryWarning();
		}
	}

	@Override
	protected void onActivityResult(int request, int result,
			@Nullable Intent data) {
		super.onActivityResult(request, result, data);
		if (request == REQUEST_PASSWORD && result == RESULT_OK) {
			navDrawerViewModel.checkDozeWhitelisting();
		}
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);

		// will call System.exit()
		exitIfStartupFailed(intent);

		if (CONTENT_SCHEME.equals(intent.getScheme())) {
			handleContentIntent(intent);
		} else {
			handleExternalIntent(this, intent);
		}
	}

	private void handleContentIntent(Intent intent) {
		Uri uri = intent.getData();
		// TODO don't create new instances if they are on the stack (#606)
		if (CONTACT_URI.equals(uri) || CONTACT_ADDED_URI.equals(uri)) {
			startFragment(ContactListFragment.newInstance(),
					R.id.nav_btn_contacts);
		} else if (GROUP_URI.equals(uri)) {
			startFragment(GroupListFragment.newInstance(), R.id.nav_btn_groups);
		} else if (FORUM_URI.equals(uri)) {
			startFragment(ForumListFragment.newInstance(), R.id.nav_btn_forums);
		} else if (BLOG_URI.equals(uri)) {
			startFragment(FeedFragment.newInstance(), R.id.nav_btn_blogs);
		} else if (SIGN_OUT_URI.equals(uri)) {
			signOut(false, false);
		}
	}

	private void exitIfStartupFailed(Intent intent) {
		if (intent.getBooleanExtra(EXTRA_STARTUP_FAILED, false)) {
			// Launch StartupFailureActivity in its own process, then exit
			Intent i = new Intent(this, StartupFailureActivity.class);
			i.putExtra(EXTRA_START_RESULT,
					intent.getSerializableExtra(EXTRA_START_RESULT));
			startActivity(i);
			finish();
			LOG.info("Exiting");
			System.exit(0);
		}
	}

	private void loadFragment(int fragmentId) {
		// TODO re-use fragments from the manager when possible (#606)
		if (fragmentId == R.id.nav_btn_contacts) {
			startFragment(ContactListFragment.newInstance());
		} else if (fragmentId == R.id.nav_btn_groups) {
			startFragment(GroupListFragment.newInstance());
		} else if (fragmentId == R.id.nav_btn_forums) {
			startFragment(ForumListFragment.newInstance());
		} else if (fragmentId == R.id.nav_btn_blogs) {
			startFragment(FeedFragment.newInstance());
		} else if (fragmentId == R.id.nav_btn_settings) {
			startActivity(new Intent(this, SettingsActivity.class));
		} else if (fragmentId == R.id.nav_btn_signout) {
			signOut();
		}
	}

	@Override
	public boolean onNavigationItemSelected(@NonNull MenuItem item) {
		drawerLayout.closeDrawer(START);
		if (item.getItemId() == R.id.nav_btn_social && BuildConfig.SOCIAL) {
			startActivity(new Intent().setClassName(this,
					"app.kliq.lite.android.social.SocialActivity"));
			return false;
		}
		if (item.getItemId() == R.id.nav_btn_lock) {
			lockManager.setLocked(true);
			ActivityCompat.finishAfterTransition(this);
			return false;
		} else {
			loadFragment(item.getItemId());
			// Don't display the Settings item as checked
			return item.getItemId() != R.id.nav_btn_settings;
		}
	}

	@Override
	public void onPostCreate(@Nullable Bundle savedInstanceState) {
		super.onPostCreate(savedInstanceState);
		drawerToggle.syncState();
	}

	@Override
	public void onConfigurationChanged(Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
		drawerToggle.onConfigurationChanged(newConfig);
	}

	private void showSignOutFragment() {
		drawerLayout.setDrawerLockMode(LOCK_MODE_LOCKED_CLOSED);
		startFragment(new SignOutFragment());
	}

	private void signOut() {
		drawerLayout.setDrawerLockMode(LOCK_MODE_LOCKED_CLOSED);
		signOut(false, false);
		finish();
	}

	private void startFragment(BaseFragment fragment, int itemId) {
		navigation.setCheckedItem(itemId);
		startFragment(fragment);
	}

	// Keeps the bottom bar in step with the screen that is shown
	private void updateBottomNavigation(BaseFragment f) {
		bottomNavigation.setVisibility(
				f instanceof SignOutFragment ? GONE : VISIBLE);
		int id = 0;
		if (f instanceof ContactListFragment) id = R.id.nav_btn_contacts;
		else if (f instanceof GroupListFragment) id = R.id.nav_btn_groups;
		else if (f instanceof ForumListFragment) id = R.id.nav_btn_forums;
		else if (f instanceof FeedFragment) id = R.id.nav_btn_blogs;
		// Checking the item doesn't call the selection listener
		if (id != 0) bottomNavigation.getMenu().findItem(id).setChecked(true);
	}

	private void startFragment(BaseFragment f) {
		updateBottomNavigation(f);
		getSupportFragmentManager().beginTransaction()
				.setCustomAnimations(R.anim.fade_in, R.anim.fade_out,
						R.anim.fade_in, R.anim.fade_out)
				.replace(R.id.fragmentContainer, f, f.getUniqueTag())
				.commit();
	}

	@Override
	public void handleException(Exception e) {
		// Do nothing for now
	}

	private void setLockVisible(boolean visible) {
		MenuItem item = navigation.getMenu().findItem(R.id.nav_btn_lock);
		if (item != null) item.setVisible(visible);
	}

	private void showExpiryWarning(boolean show) {
		long daysUntilExpiry = getDaysUntilExpiry();
		if (daysUntilExpiry < 0) {
			signOut();
			return;
		}

		ViewGroup expiryWarning = findViewById(R.id.expiryWarning);
		if (show) {
			// show expiry warning text
			TextView expiryWarningText =
					expiryWarning.findViewById(R.id.expiryWarningText);
			String text = getResources().getQuantityString(
					R.plurals.expiry_warning, (int) daysUntilExpiry,
					(int) daysUntilExpiry);
			expiryWarningText.setText(text);
			// make close button functional
			ImageView expiryWarningClose =
					expiryWarning.findViewById(R.id.expiryWarningClose);
			expiryWarningClose.setOnClickListener(v ->
					navDrawerViewModel.expiryWarningDismissed());
			expiryWarning.setVisibility(VISIBLE);
		} else {
			expiryWarning.setVisibility(GONE);
		}
	}

	private void initializeTransports() {
		transportsAdapter = new BaseAdapter() {

			@Override
			public int getCount() {
				return transports.size();
			}

			@Override
			public Transport getItem(int position) {
				return transports.get(position);
			}

			@Override
			public long getItemId(int position) {
				return 0;
			}

			@Override
			public View getView(int position, @Nullable View convertView,
					ViewGroup parent) {
				View view;
				if (convertView != null) {
					view = convertView;
				} else {
					LayoutInflater inflater = getLayoutInflater();
					view = inflater.inflate(R.layout.list_item_transport,
							parent, false);
				}

				Transport t = getItem(position);

				ImageView icon = view.findViewById(R.id.imageView);
				icon.setImageResource(t.iconDrawable);
				icon.setColorFilter(ContextCompat.getColor(
						NavDrawerActivity.this, t.iconColor));

				TextView text = view.findViewById(R.id.textView);
				text.setText(getString(t.label));

				if (t.id.equals(TorConstants.ID)) torIcon.setValue(icon);

				return view;
			}
		};

		transports.add(createTransport(TorConstants.ID,
				R.drawable.transport_tor, R.string.transport_tor));
		transports.add(createTransport(LanTcpConstants.ID,
				R.drawable.transport_lan, R.string.transport_lan));
		transports.add(createTransport(BluetoothConstants.ID,
				R.drawable.transport_bt, R.string.transport_bt));
	}

	@ColorRes
	private int getIconColor(State state) {
		if (state == ACTIVE) return R.color.briar_lime_400;
		else if (state == ENABLING) return R.color.briar_orange_500;
		else return android.R.color.tertiary_text_light;
	}

	private Transport createTransport(TransportId id,
			@DrawableRes int iconDrawable, @StringRes int label) {
		int iconColor = getIconColor(STARTING_STOPPING);
		Transport transport = new Transport(id, iconDrawable, label, iconColor);
		pluginViewModel.getPluginState(id).observe(this, state -> {
			transport.iconColor = getIconColor(state);
			transportsAdapter.notifyDataSetChanged();
		});
		return transport;
	}

	private void showTransportsOnboarding(ImageView imageView) {
		int color = resolveColorAttribute(this, R.attr.colorControlNormal);
		Drawable drawable = VectorDrawableCompat
				.create(getResources(), R.drawable.transport_tor, null);
		new MaterialTapTargetPrompt.Builder(NavDrawerActivity.this,
				R.style.OnboardingDialogTheme).setTarget(imageView)
				.setPrimaryText(R.string.network_settings_title)
				.setSecondaryText(R.string.transports_onboarding_text)
				.setIconDrawable(drawable)
				.setIconDrawableColourFilter(color)
				.setBackgroundColour(
						ContextCompat.getColor(this, R.color.briar_primary))
				.show();
		navDrawerViewModel.transportsOnboardingShown();
	}

	private static class Transport {

		private final TransportId id;
		@DrawableRes
		private final int iconDrawable;
		@StringRes
		private final int label;

		@ColorRes
		private int iconColor;

		private Transport(TransportId id, @DrawableRes int iconDrawable,
				@StringRes int label, @ColorRes int iconColor) {
			this.id = id;
			this.iconDrawable = iconDrawable;
			this.label = label;
			this.iconColor = iconColor;
		}
	}
}
