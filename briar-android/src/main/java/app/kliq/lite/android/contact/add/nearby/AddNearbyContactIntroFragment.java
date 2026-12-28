package app.kliq.lite.android.contact.add.nearby;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.fragment.BaseFragment;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import javax.annotation.Nullable;
import javax.inject.Inject;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions;
import androidx.lifecycle.ViewModelProvider;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class AddNearbyContactIntroFragment extends BaseFragment {

	public static final String TAG =
			AddNearbyContactIntroFragment.class.getName();

	@Inject
	ViewModelProvider.Factory viewModelFactory;

	private AddNearbyContactViewModel viewModel;
	private AddNearbyContactPermissionManager permissionManager;

	private final ActivityResultLauncher<String[]> permissionLauncher =
			registerForActivityResult(new RequestMultiplePermissions(), r -> {
				permissionManager.onRequestPermissionResult(r);
				if (permissionManager.checkPermissions()) {
					viewModel.showQrCodeFragmentIfAllowed();
				}
			});

	public static AddNearbyContactIntroFragment newInstance() {
		Bundle args = new Bundle();
		AddNearbyContactIntroFragment
				fragment = new AddNearbyContactIntroFragment();
		fragment.setArguments(args);
		return fragment;
	}

	@Override
	public void injectFragment(ActivityComponent component) {
		component.inject(this);
		viewModel = new ViewModelProvider(requireActivity(), viewModelFactory)
				.get(AddNearbyContactViewModel.class);
		permissionManager = new AddNearbyContactPermissionManager(
				requireActivity(), permissionLauncher::launch,
				viewModel.isBluetoothSupported());
	}

	@Nullable
	@Override
	public View onCreateView(LayoutInflater inflater,
			@Nullable ViewGroup container,
			@Nullable Bundle savedInstanceState) {
		View v = inflater.inflate(R.layout.fragment_keyagreement_id, container,
				false);
		android.widget.CheckBox pq = v.findViewById(R.id.requirePq);
		View button = v.findViewById(R.id.continueButton);
		viewModel.getStrictPq().observe(getViewLifecycleOwner(), strict -> {
			if (strict) {
				pq.setChecked(true);
				pq.setEnabled(false);
			}
		});
		button.setOnClickListener(view -> {
			viewModel.setRequirePq(pq.isChecked());
			viewModel.stopDiscovery();
			viewModel.onContinueClicked();
			if (permissionManager.checkPermissions()) {
				viewModel.showQrCodeFragmentIfAllowed();
			}
		});
		return v;
	}

	@Override
	public void onViewCreated(View view, @Nullable Bundle savedInstanceState) {
		super.onViewCreated(view, savedInstanceState);
		// We don't do this in AddNearbyContactFragment#onDestroy()
		// because it gets called when creating AddNearbyContactFragment
		// in landscape orientation to force portrait orientation.
		viewModel.stopListening();
	}

	@Override
	public void onStart() {
		super.onStart();
		// Permissions may have been granted manually while we were stopped
		permissionManager.resetPermissions();
		// Reset plugins in case they were assigned when we weren't signed-in
		viewModel.resetPlugins();
	}

	@Override
	public String getUniqueTag() {
		return TAG;
	}

}
