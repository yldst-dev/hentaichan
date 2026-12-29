package com.hentaichan.app.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hentaichan.app.data.repository.GalleryRepository

class TagDictionarySyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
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
