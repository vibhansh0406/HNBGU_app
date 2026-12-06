package `in`.campusone.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import `in`.campusone.app.worker.CampusSyncAndReminderWorker
import javax.inject.Inject

@HiltAndroidApp
class CampusOneApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // CampusOne is light-only; ignore the phone's dark mode for every AppCompat/Material view.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        CampusSyncAndReminderWorker.schedule(this)
    }
}
