package com.vpnclient.app.data.local

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class GeoUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()

            val dir = AssetManagerHelper.getAssetDir(applicationContext)
            val urls = mapOf(
                "geoip.dat" to "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geoip.dat",
                "geosite.dat" to "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geosite.dat"
            )

            for ((fileName, url) in urls) {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body ?: return@use
                        val tempFile = File(dir, "$fileName.dl")
                        FileOutputStream(tempFile).use { out ->
                            body.byteStream().copyTo(out)
                        }
                        if (tempFile.length() > 5_000_000L) {
                            val target = File(dir, fileName)
                            if (target.exists()) target.delete()
                            tempFile.renameTo(target)
                            Log.i(TAG, "Updated $fileName via WorkManager (${target.length()} bytes)")
                        } else {
                            tempFile.delete()
                        }
                    }
                }
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Geo update skipped/failed: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "GeoUpdateWorker"
        private const val WORK_NAME = "vline_geo_periodic_update"

        fun scheduleWhenConnected(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<GeoUpdateWorker>(7, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
