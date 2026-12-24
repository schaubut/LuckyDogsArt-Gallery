package com.androidtv.luckydogsgallery

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.URL

class ArtworkSyncWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            // REPLACE "YOUR_USERNAME" and "tv-art-gallery" with your actual GitHub username and repository name
            val baseUrl = "https://raw.githubusercontent.com/schaubut/tv-art-gallery/main/images.json?\"\n"

            val manifestUrl = "${baseUrl}images.json"

            val artDir = File(context.filesDir, "artwork").apply { mkdirs() }

            // 1. Fetch the JSON manifest listing all files and artists
            val jsonText = URL(manifestUrl).readText()
            val jsonArray = JSONArray(jsonText)

            // 2. Save metadata locally so the TV can display artist names offline
            val localMetaFile = File(artDir, "metadata.json")
            localMetaFile.writeText(jsonText)

            // 3. Download any new artwork files
            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                val fileName = item.getString("file")
                val fileUrl = "$baseUrl$fileName"
                val destination = File(artDir, fileName)

                // Only download if the image is not already on the TV
                if (!destination.exists()) {
                    URL(fileUrl).openStream().use { input ->
                        FileOutputStream(destination).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }
}
