package app.svitlograf

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import app.svitlograf.sync.FeedSynchronizer
import app.svitlograf.update.UpdateManager

class SyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val synced = FeedSynchronizer.sync(applicationContext)
        UpdateManager.checkInBackground(applicationContext)

        return if (synced) Result.success() else Result.retry()
    }
}
