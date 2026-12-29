package `in`.campusone.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.appcompat.app.AppCompatDelegate
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import `in`.campusone.app.worker.CampusSyncAndReminderWorker
import javax.inject.Inject

@HiltAndroidApp
class CampusOneApp : Application(), Configuration.Provider, ImageLoaderFactory {
    private val budget by lazy { DeviceBudget.from(this) }
    @Volatile private var cacheAllowed = false

    override fun newImageLoader(): ImageLoader {
        val builder = ImageLoader.Builder(this)
            .memoryCache { MemoryCache.Builder(this).maxSizeBytes(budget.memoryBytes).build() }
            .crossfade(!budget.compact)
        if (cacheAllowed) {
            builder.diskCache {
                DiskCache.Builder().directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(budget.diskBytes).build()
            }
        } else {
            builder.diskCache(null)
        }
        return builder.build()
    }


    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // Unknown or low storage means no optional image cache. Keep Room and user files intact.
        CoroutineScope(Dispatchers.IO).launch {
            cacheAllowed = cacheDir.usableSpace > DeviceBudget.FREE_RESERVE
        }
        // Compose owns the palette. AppCompat keeps the light default at launch.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        CampusSyncAndReminderWorker.schedule(this)
    }
}
