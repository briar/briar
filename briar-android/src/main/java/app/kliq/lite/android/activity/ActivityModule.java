package app.kliq.lite.android.activity;

import android.app.Activity;

import app.kliq.lite.android.controller.BriarController;
import app.kliq.lite.android.controller.BriarControllerImpl;
import app.kliq.lite.android.controller.DbController;
import app.kliq.lite.android.controller.DbControllerImpl;

import dagger.Module;
import dagger.Provides;

import static app.kliq.lite.android.BriarService.BriarServiceConnection;

@Module
public class ActivityModule {

	private final BaseActivity activity;

	public ActivityModule(BaseActivity activity) {
		this.activity = activity;
	}

	@ActivityScope
	@Provides
	BaseActivity provideBaseActivity() {
		return activity;
	}

	@ActivityScope
	@Provides
	Activity provideActivity() {
		return activity;
	}

	@ActivityScope
	@Provides
	protected BriarController provideBriarController(
			BriarControllerImpl briarController) {
		activity.addLifecycleController(briarController);
		return briarController;
	}

	@ActivityScope
	@Provides
	DbController provideDBController(DbControllerImpl dbController) {
		return dbController;
	}

	@ActivityScope
	@Provides
	BriarServiceConnection provideBriarServiceConnection() {
		return new BriarServiceConnection();
	}
}
