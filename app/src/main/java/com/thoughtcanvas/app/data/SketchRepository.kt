package com.thoughtcanvas.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.thoughtcanvas.app.model.LayerInfo
import com.thoughtcanvas.app.model.PaperTemplate
import com.thoughtcanvas.app.model.SketchMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Persists sketches, transparent PNG layers, thumbnails, Gallery exports, and share intents.
 * Uses org.json and scoped MediaStore to avoid unnecessary third-party dependencies.
 */
class SketchRepository(private val context: Context) {

    private val sketchesRoot: File
        get() = File(context.filesDir, "sketches").apply { mkdirs() }

    private val indexFile: File
        get() = File(sketchesRoot, "index.json")

    private val exportsCacheDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun newSketchId(): String = "sketch_${UUID.randomUUID().toString().take(12)}"

    suspend fun listSketches(): List<SketchMeta> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val raw = indexFile.readText()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val sketchDir = File(sketchesRoot, id)
                    val thumb = File(sketchDir, "thumb.png")
                    val layersArray = obj.optJSONArray("layers") ?: JSONArray()
                    val layers = buildList {
                        for (j in 0 until layersArray.length()) {
                            val l = layersArray.getJSONObject(j)
                            add(
                                LayerInfo(
                                    id = l.getString("id"),
                                    name = l.optString("name", "Layer ${j + 1}"),
                                    isVisible = l.optBoolean("isVisible", true),
                                    opacity = l.optDouble("opacity", 1.0).toFloat()
                                )
                            )
                        }
                    }.ifEmpty { listOf(LayerInfo("layer_1", "Layer 1")) }

                    val templateName = obj.optString("paperTemplate", PaperTemplate.BLANK.name)
                    val template = runCatching { PaperTemplate.valueOf(templateName) }
                        .getOrDefault(PaperTemplate.BLANK)

                    add(
                        SketchMeta(
                            id = id,
                            title = obj.optString("title", "Untitled Thought"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                            width = obj.optInt("width", 1080),
                            height = obj.optInt("height", 1600),
                            paperColor = obj.optInt("paperColor", 0xFFFFFFFF.toInt()),
                            paperTemplate = template,
                            layers = layers,
                            activeLayerId = obj.optString("activeLayerId", layers.last().id),
                            thumbnailPath = thumb.absolutePath
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    suspend fun saveSketch(
        meta: SketchMeta,
        layerBitmaps: List<Pair<String, Bitmap>>,
        thumbnail: Bitmap
    ) = withContext(Dispatchers.IO) {
        val dir = File(sketchesRoot, meta.id).apply { mkdirs() }

        // Save each layer losslessly preserving full alpha channel
        val activeIds = layerBitmaps.map { it.first }.toSet()
        for ((layerId, bmp) in layerBitmaps) {
            val file = File(dir, "layer_$layerId.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
        }
        // Clean up deleted layer files
        dir.listFiles()?.forEach { file ->
            if (file.name.startsWith("layer_") && file.name.endsWith(".png")) {
                val id = file.name.removePrefix("layer_").removeSuffix(".png")
                if (id !in activeIds) file.delete()
            }
        }

        // Save gallery thumbnail
        val thumbFile = File(dir, "thumb.png")
        FileOutputStream(thumbFile).use { out ->
            thumbnail.compress(Bitmap.CompressFormat.PNG, 90, out)
        }
        thumbnail.recycle()

        // Update index atomically
        val current = listSketches().filterNot { it.id == meta.id }.toMutableList()
        current.add(0, meta.copy(thumbnailPath = thumbFile.absolutePath))
        writeIndex(current)
    }

    suspend fun loadLayerBitmaps(meta: SketchMeta): List<Pair<LayerInfo, Bitmap?>> =
        withContext(Dispatchers.IO) {
            val dir = File(sketchesRoot, meta.id)
            meta.layers.map { info ->
                val f = File(dir, "layer_${info.id}.png")
                val bmp = if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                info to bmp
            }
        }

    suspend fun renameSketch(sketchId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val clean = newTitle.trim().ifEmpty { "Untitled Thought" }
        val updated = listSketches().map {
            if (it.id == sketchId) it.copy(title = clean, updatedAt = System.currentTimeMillis()) else it
        }
        writeIndex(updated)
    }

    suspend fun deleteSketch(sketchId: String) = withContext(Dispatchers.IO) {
        File(sketchesRoot, sketchId).deleteRecursively()
        val updated = listSketches().filterNot { it.id == sketchId }
        writeIndex(updated)
    }

    suspend fun saveToGallery(bitmap: Bitmap, title: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = title
                    .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                    .trim()
                    .replace(" ", "_")
                    .ifEmpty { "ThoughtCanvas" }
                val fileName = "${safeName}_${System.currentTimeMillis()}.png"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ThoughtCanvas")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create MediaStore entry")
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: error("Could not open output stream")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } else {
                    @Suppress("DEPRECATION")
                    val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    val outDir = File(pictures, "ThoughtCanvas").apply { mkdirs() }
                    val outFile = File(outDir, fileName)
                    FileOutputStream(outFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    Uri.fromFile(outFile)
                }
            }.also {
                bitmap.recycle()
            }
        }

    suspend fun prepareShareIntent(bitmap: Bitmap, title: String): Result<Intent> =
        withContext(Dispatchers.IO) {
            runCatching {
                // Keep cache clean from old temp exports
                exportsCacheDir.listFiles()?.forEach { file ->
                    if (System.currentTimeMillis() - file.lastModified() > 3600_000L) {
                        file.delete()
                    }
                }
                val safeName = title
                    .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    .ifEmpty { "ThoughtCanvas" }
                val file = File(exportsCacheDir, "${safeName}_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.also {
                bitmap.recycle()
            }
        }

    private fun writeIndex(list: List<SketchMeta>) {
        val array = JSONArray()
        for (item in list.sortedByDescending { it.updatedAt }) {
            val layersArr = JSONArray()
            for (l in item.layers) {
                layersArr.put(
                    JSONObject()
                        .put("id", l.id)
                        .put("name", l.name)
                        .put("isVisible", l.isVisible)
                        .put("opacity", l.opacity.toDouble())
                )
            }
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("createdAt", item.createdAt)
                    .put("updatedAt", item.updatedAt)
                    .put("width", item.width)
                    .put("height", item.height)
                    .put("paperColor", item.paperColor)
                    .put("paperTemplate", item.paperTemplate.name)
                    .put("activeLayerId", item.activeLayerId)
                    .put("layers", layersArr)
            )
        }
        val tmp = File(sketchesRoot, "index.json.tmp")
        tmp.writeText(array.toString(2))
        tmp.renameTo(indexFile)
    }
}
