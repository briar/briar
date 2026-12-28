package app.kliq.lite.android.settings;

import android.app.AlertDialog;
import android.content.Intent;
import java.io.InputStream;
import java.util.Scanner;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import app.kliq.lite.BuildConfig;
import app.kliq.lite.R;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.util.logging.Logger;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import static android.content.Intent.ACTION_VIEW;
import static java.util.logging.Logger.getLogger;
import static app.kliq.lite.android.util.UiUtils.tryToStartActivity;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class AboutFragment extends Fragment {

	final static String TAG = AboutFragment.class.getName();
	private static final Logger LOG = getLogger(TAG);

	private TextView briarVersion;
	private TextView torVersion;
	private TextView briarWebsite;
	private TextView briarSourceCode;
	private TextView briarChangelog;
	private TextView briarPrivacyPolicy;

	@Nullable
	@Override
	public View onCreateView(@NonNull LayoutInflater inflater,
			@Nullable ViewGroup container,
			@Nullable Bundle savedInstanceState) {
		return inflater.inflate(R.layout.fragment_about, container,
				false);
	}

	@Override
	public void onStart() {
		super.onStart();
		requireActivity().setTitle(R.string.about_title);
		briarVersion = requireActivity().findViewById(R.id.BriarVersion);
		briarVersion.setText(
				getString(R.string.kliq_version, BuildConfig.VERSION_NAME,
						BuildConfig.GitHash));
		torVersion = requireActivity().findViewById(R.id.TorVersion);
		torVersion.setText(
				getString(R.string.tor_version, BuildConfig.TorVersion));
		briarWebsite = requireActivity().findViewById(R.id.BriarWebsite);
		briarSourceCode = requireActivity().findViewById(R.id.BriarSourceCode);
		briarChangelog = requireActivity().findViewById(R.id.BriarChangelog);
		briarPrivacyPolicy =
				requireActivity().findViewById(R.id.BriarPrivacyPolicy);
		String repo = "https://github.com/xxxxx-man99999/briar/";
		String ref = "kliq/independent-protocol-architecture";
		briarWebsite.setText(R.string.kliq_credits);
		briarWebsite.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
				.setTitle(R.string.kliq_credits).setMessage(R.string.kliq_notice)
				.setPositiveButton("GPL v3", (d, i) -> license(R.raw.kliq_gpl))
				.setNeutralButton("LGPL 2.1", (d, i) -> license(R.raw.kliq_lgpl))
				.setNegativeButton(android.R.string.cancel, null).show());
		briarSourceCode.setOnClickListener(v -> goToUrl(repo + "tree/" + ref));
		briarChangelog.setOnClickListener(v -> goToUrl(repo + "commits/" + ref));
		briarPrivacyPolicy.setText(R.string.kliq_privacy);
		briarPrivacyPolicy.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
				.setTitle(R.string.kliq_privacy).setMessage(R.string.kliq_privacy_body)
				.setPositiveButton(android.R.string.ok, null).show());
	}

	private void license(int resource) {
		InputStream stream = getResources().openRawResource(resource);
		try (Scanner reader = new Scanner(stream, "UTF-8")) {
			new AlertDialog.Builder(requireContext())
					.setMessage(reader.useDelimiter("\\A").next())
					.setPositiveButton(android.R.string.ok, null).show();
		}
	}

	private void goToUrl(String url) {
		Intent i = new Intent(ACTION_VIEW);
		i.setData(Uri.parse(url));
		tryToStartActivity(requireActivity(), i);
	}

}