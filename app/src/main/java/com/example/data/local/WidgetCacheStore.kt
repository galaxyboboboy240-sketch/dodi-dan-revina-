package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.data.model.Album
import com.example.data.model.Memory
import com.example.data.model.StreakState
import com.example.data.model.WidgetNote
import com.example.data.util.StreakMood
import com.example.data.util.computeAnniversaryStats
import com.example.data.util.evaluateStreak
import com.example.data.util.formatMemoryDate
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

data class WidgetSnapshot(
    val albumId: String = "",
    val albumTitle: String = "Our Memories",
    val anniversaryDate: String = "2025-02-14",
    val ownerNickname: String = "Aku",
    val partnerNickname: String = "Dia",
    val streakCount: Int = 0,
    val streakMood: String = StreakMood.BROKEN.name,
    val noteMessage: String = "",
    val noteSenderName: String = "",
    val noteSenderUid: String = "",
    val noteMode: String = "memory", // "note" | "memory"
    val noteHasPhoto: Boolean = false,
    val noteUpdatedAtMs: Long = 0L,
    val activeMemoryTitle: String = "",
    val activeMemoryDate: String = "",
    val activeMemoryIsOnThisDay: Boolean = false,
    val activeMemoryYearsAgo: Int = 0,
    val activePoolIndex: Int = 0,
    val poolCount: Int = 0,
    val currentUserId: String = "",
) {
    /** True only when the active widget note was sent by the partner (not the current device user). */
    val isNoteFromPartner: Boolean
        get() = noteSenderUid.isNotBlank() && currentUserId.isNotBlank() && noteSenderUid != currentUserId
}

data class WidgetMemoryItem(
    val index: Int,
    val title: String,
    val dateLabel: String,
    val isOnThisDay: Boolean,
    val yearsAgo: Int,
)

/**
 * Ultra-lightweight cache backing the native Home Screen widget.
 * Uses SharedPreferences for tiny text metadata and a bounded folder of small JPEG files
 * (max 320px for carousel slides, ~25KB each) so the launcher never loads full-size photos or wakes Compose.
 */
object WidgetCacheStore {
    private const val PREFS_NAME = "our_memories_widget_cache"
    private const val DIR_NAME = "widget_photos"
    private const val NOTE_PHOTO_FILE = "note_photo.jpg"
    private const val POOL_PREFIX = "pool_"
    private const val POOL_META_PREFIX = "pool_meta_"
    private const val MAX_POOL_SIZE = 20
    private const val POOL_PHOTO_MAX_DIM = 320
    private const val WIDGET_MAX_DIM = 480
    private const val UPLOAD_NOTE_MAX_DIM = 560
    private const val UPLOAD_NOTE_MAX_BYTES = 135_000 // ~180KB base64, well below 260KB rule cap

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun photoDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun readSnapshot(context: Context): WidgetSnapshot {
        val p = prefs(context)
        return WidgetSnapshot(
            albumId = p.getString("albumId", "").orEmpty(),
            albumTitle = p.getString("albumTitle", "Our Memories").orEmpty(),
            anniversaryDate = p.getString("anniversaryDate", "2025-02-14").orEmpty(),
            ownerNickname = p.getString("ownerNickname", "Aku").orEmpty(),
            partnerNickname = p.getString("partnerNickname", "Dia").orEmpty(),
            streakCount = p.getInt("streakCount", 0),
            streakMood = p.getString("streakMood", StreakMood.BROKEN.name).orEmpty(),
            noteMessage = p.getString("noteMessage", "").orEmpty(),
            noteSenderName = p.getString("noteSenderName", "").orEmpty(),
            noteSenderUid = p.getString("noteSenderUid", "").orEmpty(),
            noteMode = p.getString("noteMode", "memory").orEmpty(),
            noteHasPhoto = p.getBoolean("noteHasPhoto", false),
            noteUpdatedAtMs = p.getLong("noteUpdatedAtMs", 0L),
            activeMemoryTitle = p.getString("activeMemoryTitle", "").orEmpty(),
            activeMemoryDate = p.getString("activeMemoryDate", "").orEmpty(),
            activeMemoryIsOnThisDay = p.getBoolean("activeMemoryIsOnThisDay", false),
            activeMemoryYearsAgo = p.getInt("activeMemoryYearsAgo", 0),
            activePoolIndex = p.getInt("activePoolIndex", 0),
            poolCount = p.getInt("poolCount", 0),
            currentUserId = p.getString("currentUserId", "").orEmpty(),
        )
    }

    fun syncFromAppState(
        context: Context,
        album: Album,
        memories: List<Memory>,
        streak: StreakState?,
        widgetNote: WidgetNote?,
        currentUserId: String,
    ) {
        val evaluatedStreak = evaluateStreak(streak, album.isPartnerJoined)
        val dir = photoDir(context)

        // Update tiny note photo file if present
        val notePhotoFile = File(dir, NOTE_PHOTO_FILE)
        val noteDataUrl = widgetNote?.photoDataUrl.orEmpty()
        val noteHasPhoto = if (noteDataUrl.isNotBlank()) {
            writeDataUrlAsCompactJpeg(noteDataUrl, notePhotoFile, WIDGET_MAX_DIM)
        } else {
            if (notePhotoFile.exists()) notePhotoFile.delete()
            false
        }

        // Cache up to 20 lightweight memory thumbnails (prioritize On This Day first, then recent)
        val now = Calendar.getInstance()
        val todayDay = now.get(Calendar.DAY_OF_MONTH)
        val todayMonth = now.get(Calendar.MONTH) + 1
        val currentYear = now.get(Calendar.YEAR)

        val onThisDay = memories.filter {
            it.day == todayDay && it.month == todayMonth && it.year < currentYear
        }
        val orderedPool = (onThisDay + memories.filterNot { m -> onThisDay.any { it.id == m.id } })
            .filter { it.thumbDataUrl.isNotBlank() }
            .take(MAX_POOL_SIZE)

        val existingPrefs = prefs(context)
        val editor = existingPrefs.edit()
        orderedPool.forEachIndexed { idx, mem ->
            val target = File(dir, "$POOL_PREFIX$idx.jpg")
            val cachedId = existingPrefs.getString("${POOL_META_PREFIX}${idx}_id", "")
            // Skip re-decoding & rewriting JPEG when the exact same memory already lives in this slot
            if (cachedId != mem.id || !target.exists() || target.length() <= 0L) {
                writeDataUrlAsCompactJpeg(mem.thumbDataUrl, target, POOL_PHOTO_MAX_DIM)
            }
            val isOtd = mem.day == todayDay && mem.month == todayMonth && mem.year < currentYear
            val yearsAgo = if (isOtd) (currentYear - mem.year).coerceAtLeast(1) else 0
            val dateLabel = formatMemoryDate(mem.day, mem.month, mem.year, shortMonth = true)
            editor.putString("${POOL_META_PREFIX}${idx}_id", mem.id)
            editor.putString("${POOL_META_PREFIX}${idx}_title", mem.title.take(40))
            editor.putString("${POOL_META_PREFIX}${idx}_date", dateLabel)
            editor.putBoolean("${POOL_META_PREFIX}${idx}_otd", isOtd)
            editor.putInt("${POOL_META_PREFIX}${idx}_yearsAgo", yearsAgo)
        }
        // Clean stale pool files
        for (idx in orderedPool.size until MAX_POOL_SIZE) {
            val stale = File(dir, "$POOL_PREFIX$idx.jpg")
            if (stale.exists()) stale.delete()
            editor.remove("${POOL_META_PREFIX}${idx}_id")
            editor.remove("${POOL_META_PREFIX}${idx}_title")
            editor.remove("${POOL_META_PREFIX}${idx}_date")
            editor.remove("${POOL_META_PREFIX}${idx}_otd")
            editor.remove("${POOL_META_PREFIX}${idx}_yearsAgo")
        }

        val currentIdx = prefs(context).getInt("activePoolIndex", 0)
            .let { if (orderedPool.isEmpty()) 0 else it % orderedPool.size }
        val activeMem = orderedPool.getOrNull(currentIdx)
        val activeIsOtd = activeMem != null &&
            activeMem.day == todayDay && activeMem.month == todayMonth && activeMem.year < currentYear
        val activeYearsAgo = if (activeIsOtd && activeMem != null) {
            (currentYear - activeMem.year).coerceAtLeast(1)
        } else {
            0
        }

        editor
            .putString("albumId", album.id)
            .putString("albumTitle", album.title.take(40))
            .putString("anniversaryDate", album.anniversaryDate)
            .putString("ownerNickname", album.ownerNickname.take(24))
            .putString("partnerNickname", album.partnerNickname.take(24))
            .putInt("streakCount", evaluatedStreak.activeCount)
            .putString("streakMood", evaluatedStreak.mood.name)
            .putString("noteMessage", widgetNote?.message.orEmpty().take(220))
            .putString("noteSenderName", widgetNote?.senderName.orEmpty().take(40))
            .putString("noteSenderUid", widgetNote?.senderUid.orEmpty())
            .putString("noteMode", widgetNote?.mode.orEmpty().ifBlank { "memory" })
            .putBoolean("noteHasPhoto", noteHasPhoto)
            .putLong("noteUpdatedAtMs", widgetNote?.updatedAt?.toDate()?.time ?: 0L)
            .putString("activeMemoryTitle", activeMem?.title.orEmpty().take(40))
            .putString(
                "activeMemoryDate",
                activeMem?.let { formatMemoryDate(it.day, it.month, it.year, shortMonth = true) }.orEmpty(),
            )
            .putBoolean("activeMemoryIsOnThisDay", activeIsOtd)
            .putInt("activeMemoryYearsAgo", activeYearsAgo)
            .putInt("activePoolIndex", currentIdx)
            .putInt("poolCount", orderedPool.size)
            .putString("currentUserId", currentUserId)
            .apply()
    }

    fun updateNoteOnlyFromSync(
        context: Context,
        note: WidgetNote,
        streakCount: Int? = null,
        streakMood: String? = null,
        currentUserId: String? = null,
    ) {
        val dir = photoDir(context)
        val notePhotoFile = File(dir, NOTE_PHOTO_FILE)
        val hasPhoto = if (note.photoDataUrl.isNotBlank()) {
            writeDataUrlAsCompactJpeg(note.photoDataUrl, notePhotoFile, WIDGET_MAX_DIM)
        } else {
            if (notePhotoFile.exists()) notePhotoFile.delete()
            false
        }
        val editor = prefs(context).edit()
            .putString("noteMessage", note.message.take(220))
            .putString("noteSenderName", note.senderName.take(40))
            .putString("noteSenderUid", note.senderUid)
            .putString("noteMode", note.mode.ifBlank { "memory" })
            .putBoolean("noteHasPhoto", hasPhoto)
            .putLong("noteUpdatedAtMs", note.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
        if (streakCount != null) {
            editor.putInt("streakCount", streakCount)
        }
        if (!streakMood.isNullOrBlank()) {
            editor.putString("streakMood", streakMood)
        }
        if (!currentUserId.isNullOrBlank()) {
            editor.putString("currentUserId", currentUserId)
        }
        editor.apply()
    }

    fun rotateToNextMemory(context: Context, random: Boolean = true) {
        val p = prefs(context)
        val count = p.getInt("poolCount", 0)
        if (count <= 0) return
        val current = p.getInt("activePoolIndex", 0).coerceIn(0, count - 1)
        val next = when {
            count == 1 -> 0
            random -> {
                var candidate = Random.nextInt(count)
                if (candidate == current) candidate = (current + 1) % count
                candidate
            }
            else -> (current + 1) % count
        }
        p.edit()
            .putInt("activePoolIndex", next)
            .putString("activeMemoryTitle", p.getString("${POOL_META_PREFIX}${next}_title", "").orEmpty())
            .putString("activeMemoryDate", p.getString("${POOL_META_PREFIX}${next}_date", "").orEmpty())
            .putBoolean("activeMemoryIsOnThisDay", p.getBoolean("${POOL_META_PREFIX}${next}_otd", false))
            .putInt("activeMemoryYearsAgo", p.getInt("${POOL_META_PREFIX}${next}_yearsAgo", 0))
            .apply()
    }

    fun streakPillText(streakCount: Int, streakMood: String): String {
        return when (streakMood) {
            StreakMood.COMPLETED.name -> "🔥 $streakCount · Menyala"
            StreakMood.HALF_LIT.name -> "🔥 $streakCount · 1/2"
            StreakMood.AT_RISK.name -> "⚠️ $streakCount · Segera!"
            StreakMood.WAITING_JOIN.name -> "🔥 $streakCount · Menunggu"
            else -> "🔥 $streakCount hr"
        }
    }

    /**
     * Returns metadata for all cached carousel memories ordered from the current rotation offset.
     */
    fun readMemoryPool(context: Context): List<WidgetMemoryItem> {
        val p = prefs(context)
        val count = p.getInt("poolCount", 0).coerceIn(0, MAX_POOL_SIZE)
        if (count == 0) return emptyList()
        val offset = p.getInt("activePoolIndex", 0).coerceIn(0, count - 1)
        val dir = photoDir(context)
        return buildList(count) {
            for (step in 0 until count) {
                val idx = (offset + step) % count
                val file = File(dir, "$POOL_PREFIX$idx.jpg")
                if (!file.exists() || file.length() <= 0L) continue
                add(
                    WidgetMemoryItem(
                        index = idx,
                        title = p.getString("${POOL_META_PREFIX}${idx}_title", "").orEmpty()
                            .ifBlank { "Kenangan Kita" },
                        dateLabel = p.getString("${POOL_META_PREFIX}${idx}_date", "").orEmpty(),
                        isOnThisDay = p.getBoolean("${POOL_META_PREFIX}${idx}_otd", false),
                        yearsAgo = p.getInt("${POOL_META_PREFIX}${idx}_yearsAgo", 0),
                    ),
                )
            }
        }
    }

    /**
     * Loads a single carousel thumbnail bitmap in RGB_565 (~half the RAM of ARGB_8888).
     */
    fun loadPoolBitmap(context: Context, index: Int): Bitmap? {
        val file = File(photoDir(context), "$POOL_PREFIX$index.jpg")
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Loads the active bitmap in RGB_565 (~half the RAM of ARGB_8888) bounded to WIDGET_MAX_DIM.
     */
    fun loadActiveBitmap(context: Context, preferNote: Boolean): Bitmap? {
        val dir = photoDir(context)
        val file = if (preferNote) {
            File(dir, NOTE_PHOTO_FILE)
        } else {
            val idx = prefs(context).getInt("activePoolIndex", 0)
            File(dir, "$POOL_PREFIX$idx.jpg")
        }
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    fun anniversaryBadgeText(anniversaryDate: String): String {
        val stats = computeAnniversaryStats(anniversaryDate)
        return when {
            stats.isTodayAnniversary -> "Anniversary!"
            stats.daysUntilNext == 1 -> "Besok Anniv"
            else -> "${stats.daysUntilNext} hr lagi"
        }
    }

    /**
     * Compresses a picked Uri into a tiny JPEG data URL suitable for a single Firestore document
     * (max 560px, ~60-130KB) off the Main thread so partner widgets stay blazing fast.
     */
    suspend fun prepareCompactNotePhotoDataUrl(context: Context, uri: Uri): String? =
        withContext(Dispatchers.Default) {
            try {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                val srcW = bounds.outWidth
                val srcH = bounds.outHeight
                if (srcW <= 0 || srcH <= 0) return@withContext null

                var sample = 1
                while (max(srcW / sample, srcH / sample) > UPLOAD_NOTE_MAX_DIM * 2) {
                    sample *= 2
                }
                val decoded = BitmapFactory.decodeByteArray(
                    rawBytes,
                    0,
                    rawBytes.size,
                    BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    },
                ) ?: return@withContext null

                val rotation = readExifRotation(rawBytes)
                val rotated = rotateIfNeeded(decoded, rotation)
                val scaled = scaleDownToMax(rotated, UPLOAD_NOTE_MAX_DIM)

                var quality = 78
                val out = ByteArrayOutputStream()
                while (quality >= 42) {
                    out.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    if (out.size() <= UPLOAD_NOTE_MAX_BYTES) break
                    quality -= 10
                }
                val finalBytes = out.toByteArray()
                if (scaled !== rotated) scaled.recycle()
                if (rotated !== decoded) rotated.recycle()
                decoded.recycle()

                val b64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
                "data:image/jpeg;base64,$b64"
            } catch (e: Exception) {
                Log.w("WidgetCache", "Failed to prepare note photo: ${e.message}")
                null
            }
        }

    private fun writeDataUrlAsCompactJpeg(dataUrl: String, target: File, maxDim: Int): Boolean {
        return try {
            val base64 = dataUrl.substringAfter("base64,", "")
            if (base64.isBlank()) return false
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return false

            var sample = 1
            while (max(srcW / sample, srcH / sample) > maxDim * 2) {
                sample *= 2
            }
            val decoded = BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                },
            ) ?: return false

            val scaled = scaleDownToMax(decoded, maxDim)
            target.outputStream().use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, fos)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun scaleDownToMax(src: Bitmap, maxDim: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun readExifRotation(bytes: ByteArray): Int {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun rotateIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
