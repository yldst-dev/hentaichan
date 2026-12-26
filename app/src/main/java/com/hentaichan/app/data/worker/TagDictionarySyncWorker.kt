package com.hentaichan.app.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hentaichan.app.data.repository.GalleryRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class TagDictionarySyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val galleryRepository: GalleryRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            galleryRepository.syncTagDictionaryFromRemote()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
