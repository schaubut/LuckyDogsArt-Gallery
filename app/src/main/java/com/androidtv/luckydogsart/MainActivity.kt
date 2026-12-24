package com.androidtv.luckydogsart

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.androidtv.luckydogsgallery.ArtworkSyncWorker

data class ArtPiece(
    val imageUrl: String,
    val title: String,
    val artist: String
)


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Trigger background sync from GitHub
        val syncRequest = OneTimeWorkRequestBuilder<ArtworkSyncWorker>().build()
        WorkManager.getInstance(this).enqueue(syncRequest)

        setContent {
            TvArtSlideshow()
        }
    }
}



@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvArtSlideshow() {
    val baseUrl = "https://raw.githubusercontent.com/schaubut/tv-art-gallery/main/images.json?\"\n"

    var artList by remember { mutableStateOf<List<ArtPiece>>(emptyList()) }
    var statusText by remember { mutableStateOf("Loading gallery from GoDaddy...") }
    var currentIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                // Add timestamp to bypass GoDaddy CDN cache
                val freshUrl = "$baseUrl&nocache=${System.currentTimeMillis()}"

                val connection = (URL(freshUrl).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    setRequestProperty("Cache-Control", "no-cache")
                    connectTimeout = 10000
                    readTimeout = 10000
                }

                val loadedPieces = mutableListOf<ArtPiece>()

// 1. Read the full downloaded JSON text
                val jsonText = connection.inputStream.bufferedReader().use { it.readText() }

// 2. Parse the array
                val jsonArray = org.json.JSONArray(jsonText)
                val rawBaseUrl = "https://raw.githubusercontent.com/schaubut/tv-art-gallery/main/"

                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.getJSONObject(i)

                    val fileName = item.optString("file")
                    // URL-encode spaces so Android can download files with spaces in their names
                    val encodedFileName = java.net.URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
                    val imageUrl = rawBaseUrl + encodedFileName

                    // Extract title from the file name or use a fallback
                    val title = fileName.substringBeforeLast(".")
                    val artist = item.optString("artist", "Jon Schaubhut")

                    loadedPieces.add(ArtPiece(imageUrl = imageUrl, title = title, artist = artist))
                }


                withContext(Dispatchers.Main) {
                    if (loadedPieces.isNotEmpty()) {
                        artList = loadedPieces
                        statusText = ""
                    } else {
                        statusText = "List was loaded, but no artwork lines were found."
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    statusText = "Error loading from GoDaddy: ${e.localizedMessage}"
                }
            }
        }
    }

    // Auto-advance loop (slides every 7 seconds)
    LaunchedEffect(artList) {
        if (artList.isNotEmpty()) {
            while (true) {
                delay(7000)
                currentIndex = (currentIndex + 1) % artList.size
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (artList.isNotEmpty()) {
            val currentArt = artList[currentIndex]

            Crossfade(
                targetState = currentArt,
                animationSpec = tween(durationMillis = 1200),
                label = "ArtSlide"
            ) { piece ->
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Artwork Container (occupies all top space, image never gets covered)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 28.dp, start = 40.dp, end = 40.dp, bottom = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(piece.imageUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = piece.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Museum Plaque below the artwork
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 24.dp, top = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = piece.title,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = piece.artist,
                            color = Color(0xFFB0B0B0),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        } else {
            Text(
                text = statusText,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(48.dp)
            )
        }
    }
}

fun extractTitleFromUrl(url: String): String {
    return try {
        val cleanUrl = url.substringBefore("?").substringBefore("/:/")
        val filename = cleanUrl.substringAfterLast("/").trim()
        val decoded = URLDecoder.decode(filename, "UTF-8")
        val titleWithoutExtension = decoded.substringBeforeLast(".")
        if (titleWithoutExtension.isNotBlank()) titleWithoutExtension else "Artwork"
    } catch (_: Exception) {
        "Artwork"
    }
}
