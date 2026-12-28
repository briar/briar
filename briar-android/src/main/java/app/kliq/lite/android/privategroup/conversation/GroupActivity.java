package app.kliq.lite.android.privategroup.conversation;

import android.widget.Toast;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import app.kliq.lite.R;
import app.kliq.lite.android.activity.ActivityComponent;
import app.kliq.lite.android.privategroup.creation.GroupInviteActivity;
import app.kliq.lite.android.privategroup.memberlist.GroupMemberListActivity;
import app.kliq.lite.android.privategroup.reveal.RevealContactsActivity;
import app.kliq.lite.android.threaded.ThreadListActivity;
import app.kliq.lite.android.threaded.ThreadListViewModel;
import app.kliq.lite.android.widget.LinkDialogFragment;
import org.briarproject.nullsafety.MethodsNotNullByDefault;
import org.briarproject.nullsafety.ParametersNotNullByDefault;

import javax.annotation.Nullable;
import javax.inject.Inject;

import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModelProvider;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static app.kliq.lite.android.activity.RequestCodes.REQUEST_GROUP_INVITE;
import static app.kliq.lite.android.util.UiUtils.observeOnce;
import static org.briarproject.briar.api.privategroup.PrivateGroupConstants.MAX_GROUP_POST_TEXT_LENGTH;
import static org.briarproject.nullsafety.NullSafety.requireNonNull;

@MethodsNotNullByDefault
@ParametersNotNullByDefault
public class GroupActivity extends
		ThreadListActivity<GroupMessageItem, GroupMessageAdapter> {

	private static final int REQUEST_GROUP_PHOTO = 7201;

	@Inject
	ViewModelProvider.Factory viewModelFactory;

	private GroupViewModel viewModel;

	@Override
	public void injectActivity(ActivityComponent component) {
		component.inject(this);
		viewModel = new ViewModelProvider(this, viewModelFactory)
				.get(GroupViewModel.class);
	}

	@Override
	protected ThreadListViewModel<GroupMessageItem> getViewModel() {
		return viewModel;
	}

	@Override
	protected GroupMessageAdapter createAdapter() {
		return new GroupMessageAdapter(this);
	}

	@Override
	public void onCreate(@Nullable Bundle state) {
		super.onCreate(state);

		textInput.showVoiceButton();
		textInput.setOnVoiceClickListener(v -> toggleVoice());
		Toolbar toolbar = setUpCustomToolbar(false);
		// Open member list on Toolbar click
		toolbar.setOnClickListener(v -> {
			Intent i = new Intent(GroupActivity.this,
					GroupMemberListActivity.class);
			i.putExtra(GROUP_ID, groupId.getBytes());
			startActivity(i);
		});

		String groupName = getIntent().getStringExtra(GROUP_NAME);
		if (groupName != null) setTitle(groupName);
		observeOnce(viewModel.getPrivateGroup(), this, privateGroup ->
				setTitle(privateGroup.getName())
		);
		observeOnce(viewModel.isCreator(), this, adapter::setIsCreator);

		// start with group disabled and enable when not dissolved
		setGroupEnabled(false);
		viewModel.isDissolved().observe(this, dissolved -> {
			setGroupEnabled(!dissolved);
			// only show dialog when no prior state
			if (dissolved && state == null) onGroupDissolved();
		});
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		// Inflate the menu items for use in the action bar
		MenuInflater inflater = getMenuInflater();
		inflater.inflate(R.menu.group_actions, menu);

		// show items based on role (which will not change, so observe once)
		observeOnce(viewModel.isCreator(), this, isCreator -> {
			menu.findItem(R.id.action_group_reveal).setVisible(!isCreator);
			menu.findItem(R.id.action_group_invite).setVisible(isCreator);
			menu.findItem(R.id.action_group_leave).setVisible(!isCreator);
			menu.findItem(R.id.action_group_dissolve).setVisible(isCreator);
		});
		super.onCreateOptionsMenu(menu);
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		int itemId = item.getItemId();
		if (itemId == R.id.action_group_photo) {
			pickPhoto();
			return true;
		} else if (itemId == R.id.action_group_member_list) {
			Intent i = new Intent(this, GroupMemberListActivity.class);
			i.putExtra(GROUP_ID, groupId.getBytes());
			startActivity(i);
			return true;
		} else if (itemId == R.id.action_group_reveal) {
			if (requireNonNull(viewModel.isCreator().getValue()))
				throw new IllegalStateException();
			Intent i = new Intent(this, RevealContactsActivity.class);
			i.putExtra(GROUP_ID, groupId.getBytes());
			startActivity(i);
			return true;
		} else if (itemId == R.id.action_group_invite) {
			if (!requireNonNull(viewModel.isCreator().getValue()))
				throw new IllegalStateException();
			Intent i = new Intent(this, GroupInviteActivity.class);
			i.putExtra(GROUP_ID, groupId.getBytes());
			startActivityForResult(i, REQUEST_GROUP_INVITE);
			return true;
		} else if (itemId == R.id.action_group_leave) {
			if (requireNonNull(viewModel.isCreator().getValue()))
				throw new IllegalStateException();
			showLeaveGroupDialog();
			return true;
		} else if (itemId == R.id.action_group_dissolve) {
			if (!requireNonNull(viewModel.isCreator().getValue()))
				throw new IllegalStateException();
			showDissolveGroupDialog();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	@Override
	protected void onActivityResult(int request, int result,
			@Nullable Intent data) {
		if (request == REQUEST_GROUP_PHOTO) {
			if (result == RESULT_OK && data != null && data.getData() != null) {
				viewModel.sendPhoto(data.getData(), () -> Toast.makeText(this,
						R.string.group_photo_failed, Toast.LENGTH_LONG).show());
			}
		} else if (request == REQUEST_GROUP_INVITE && result == RESULT_OK) {
			displaySnackbar(R.string.groups_invitation_sent);
		} else super.onActivityResult(request, result, data);
	}

	private final org.briarproject.bramble.voice.AndroidVoiceRecorder recorder =
			new org.briarproject.bramble.voice.AndroidVoiceRecorder();
	@Nullable private java.io.File recording;
	@Nullable private android.media.MediaPlayer player;
	@Nullable private byte[] currentAudio;
	private boolean prepared;
	private final Runnable timeout = () -> {
		if (recording != null) stopMedia();
	};

	private void toggleVoice() {
		if (!Boolean.FALSE.equals(viewModel.isDissolved().getValue())) return;
		if (recording != null) {
			try {
				recorder.stop();
				java.io.File output = recording;
				recording = null;
				viewModel.sendVoice(output, () -> toast(R.string.kliq_voice_attach_error));
			} catch (RuntimeException e) {
				toast(R.string.kliq_voice_stop_error);
			} finally {
				stopMedia();
			}
			return;
		}
		String mic = android.Manifest.permission.RECORD_AUDIO;
		if (androidx.core.content.ContextCompat.checkSelfPermission(this, mic) !=
				android.content.pm.PackageManager.PERMISSION_GRANTED) {
			androidx.core.app.ActivityCompat.requestPermissions(this, new String[]{mic}, 7202);
			toast(R.string.kliq_voice_permission);
			return;
		}
		stopMedia();
		try {
			recording = java.io.File.createTempFile("group-", ".m4a", getCacheDir());
			recorder.start(recording);
			textInput.setVoiceRecording(true);
			textInput.postDelayed(timeout, 300000L);
			toast(R.string.kliq_voice_active);
		} catch (java.io.IOException | RuntimeException e) {
			stopMedia();
			toast(R.string.kliq_voice_start_error);
		}
	}

	private void toast(int message) {
		Toast.makeText(this, message, Toast.LENGTH_LONG).show();
	}

	@Override
	public void onVoiceClick(byte[] audio) {
		if (recording != null) return;
		if (player != null && java.util.Arrays.equals(currentAudio, audio)) {
			if (!prepared) return;
			try {
				if (player.isPlaying()) player.pause();
				else player.start();
			} catch (IllegalStateException e) {
				stopMedia();
				toast(R.string.kliq_voice_unavailable);
			}
			return;
		}
		stopMedia();
		java.io.File tmp = null;
		try {
			tmp = java.io.File.createTempFile("play-", ".m4a", getCacheDir());
			try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
				out.write(audio);
			}
			player = new android.media.MediaPlayer();
			try (java.io.FileInputStream in = new java.io.FileInputStream(tmp)) {
				player.setDataSource(in.getFD());
			}
			currentAudio = audio;
			player.setOnPreparedListener(p -> {
				if (p != player) return;
				try {
					p.start();
					prepared = true;
				} catch (IllegalStateException e) {
					stopMedia();
					toast(R.string.kliq_voice_unavailable);
				}
			});
			player.setOnCompletionListener(p -> { if (p == player) stopMedia(); });
			player.setOnErrorListener((p, what, extra) -> {
				if (p != player) return true;
				stopMedia();
				toast(R.string.kliq_voice_unavailable);
				return true;
			});
			player.prepareAsync();
		} catch (java.io.IOException | RuntimeException e) {
			stopMedia();
			toast(R.string.kliq_voice_unavailable);
		} finally {
			if (tmp != null) tmp.delete();
		}
	}

	private void stopMedia() {
		if (textInput != null) {
			textInput.removeCallbacks(timeout);
			textInput.setVoiceRecording(false);
		}
		if (player != null) {
			android.media.MediaPlayer old = player;
			player = null;
			currentAudio = null;
			prepared = false;
			old.release();
		}
		if (recording != null) {
			try { recorder.cancel(); } catch (RuntimeException ignored) {}
			recording.delete();
			recording = null;
		}
	}

	@Override
	public void onStop() {
		stopMedia();
		super.onStop();
	}

	private void pickPhoto() {
		if (!Boolean.FALSE.equals(viewModel.isDissolved().getValue())) return;
		Intent i = new Intent(Intent.ACTION_GET_CONTENT);
		i.setType("image/*");
		i.addCategory(Intent.CATEGORY_OPENABLE);
		startActivityForResult(i, REQUEST_GROUP_PHOTO);
	}

	@Override
	protected int getMaxTextLength() {
		return MAX_GROUP_POST_TEXT_LENGTH;
	}

	@Override
	public void onReplyClick(GroupMessageItem item) {
		Boolean isDissolved = viewModel.isDissolved().getValue();
		if (isDissolved != null && !isDissolved) super.onReplyClick(item);
	}

	@Override
	public void onLinkClick(String url){
		LinkDialogFragment f = LinkDialogFragment.newInstance(url);
		f.show(getSupportFragmentManager(), f.getUniqueTag());
	}

	private void setGroupEnabled(boolean enabled) {
		sendController.setReady(enabled);
		textInput.setVoiceEnabled(enabled);
		if (!enabled) stopMedia();
		list.getRecyclerView().setAlpha(enabled ? 1f : 0.5f);

		if (!enabled) {
			textInput.setVisibility(GONE);
			if (textInput.isKeyboardOpen()) textInput.hideSoftKeyboard();
		} else {
			textInput.setVisibility(VISIBLE);
		}
	}

	private void showLeaveGroupDialog() {
		MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(
				this, R.style.BriarDialogTheme);
		builder.setTitle(getString(R.string.groups_leave_dialog_title));
		builder.setMessage(getString(R.string.groups_leave_dialog_message));
		builder.setNegativeButton(R.string.dialog_button_leave,
				(d, w) -> deleteGroup());
		builder.setPositiveButton(R.string.cancel, null);
		builder.show();
	}

	private void showDissolveGroupDialog() {
		MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(
				this, R.style.BriarDialogTheme);
		builder.setTitle(getString(R.string.groups_dissolve_dialog_title));
		builder.setMessage(getString(R.string.groups_dissolve_dialog_message));
		builder.setNegativeButton(R.string.groups_dissolve_button,
				(d, w) -> deleteGroup());
		builder.setPositiveButton(R.string.cancel, null);
		builder.show();
	}

	private void deleteGroup() {
		// The activity is going to be destroyed by the
		// GroupRemovedEvent being fired
		viewModel.deletePrivateGroup();
	}

	private void onGroupDissolved() {
		MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(
				this, R.style.BriarDialogTheme);
		builder.setTitle(getString(R.string.groups_dissolved_dialog_title));
		builder.setMessage(getString(R.string.groups_dissolved_dialog_message));
		builder.setNeutralButton(R.string.ok, null);
		builder.show();
	}

}
