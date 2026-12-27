package app.kliq.lite.android.reporting;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.fragment.BaseFragment;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import java.util.logging.Logger;

import javax.inject.Inject;

import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import static android.view.View.GONE;
import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;
import static java.util.logging.Logger.getLogger;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class ReportFormFragment extends BaseFragment {

	public final static String TAG = ReportFormFragment.class.getName();
	private static final Logger LOG = getLogger(TAG);

	@Inject
	ViewModelProvider.Factory viewModelFactory;

	private ReportViewModel viewModel;

	private EditText userCommentView;
	private EditText userEmailView;
	private TextView privacyPolicy;
	private CheckBox includeDebugReport;
	private Button chevron;
	private RecyclerView list;
	private View progress;

	@Override
	public void injectFragment(ActivityComponent component) {
		component.inject(this);
		viewModel = new ViewModelProvider(requireActivity(), viewModelFactory)
				.get(ReportViewModel.class);
	}

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setHasOptionsMenu(false);
	}

	@Nullable
	@Override
	public View onCreateView(LayoutInflater inflater,
			@Nullable ViewGroup container,
			@Nullable Bundle savedInstanceState) {
		View v = inflater.inflate(R.layout.fragment_report_form, container,
				false);

		userCommentView = v.findViewById(R.id.user_comment);
		userEmailView = v.findViewById(R.id.user_email);
		privacyPolicy = v.findViewById(R.id.PrivacyPolicy);
		includeDebugReport = v.findViewById(R.id.include_debug_report);
		chevron = v.findViewById(R.id.chevron);
		list = v.findViewById(R.id.list);
		progress = v.findViewById(R.id.progress_wheel);

		if (viewModel.getInitialComment() != null)
			userCommentView.setText(viewModel.getInitialComment());

		if (viewModel.isFeedback()) {
			includeDebugReport
					.setText(getString(R.string.include_debug_report_feedback));
			userCommentView.setHint(R.string.enter_feedback);
		} else {
			includeDebugReport.setChecked(true);
			userCommentView.setHint(R.string.describe_crash);
		}

		privacyPolicy.setText(R.string.kliq_no_reports);
		userCommentView.setEnabled(false);
		userEmailView.setEnabled(false);
		includeDebugReport.setChecked(false);
		includeDebugReport.setEnabled(false);
		viewModel.getReportData().observe(getViewLifecycleOwner(), data -> {
			list.setAdapter(new ReportDataAdapter(data.getItems()));
			progress.setVisibility(INVISIBLE);
		});

		chevron.setOnClickListener(view -> {
			boolean show = chevron.getText().equals(getString(R.string.show));
			viewModel.showReportData(show);
		});

		viewModel.getShowReportData().observe(getViewLifecycleOwner(), show -> {
			if (show) {
				chevron.setText(R.string.hide);
				list.setVisibility(VISIBLE);
				if (list.getAdapter() == null) {
					progress.setVisibility(VISIBLE);
				} else {
					progress.setVisibility(INVISIBLE);
				}
			} else {
				chevron.setText(R.string.show);
				list.setVisibility(GONE);
				progress.setVisibility(INVISIBLE);
			}
		});
		return v;
	}

	@Override
	public String getUniqueTag() {
		return TAG;
	}
}
