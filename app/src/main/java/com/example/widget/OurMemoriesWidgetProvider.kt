package com.example.widget

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.WidgetCacheStore
import com.example.data.model.Album
import com.example.data.model.Memory
import com.example.data.model.StreakState
import com.example.data.model.WidgetNote
import com.example.data.remote.AlbumRepository
import com.example.data.util.evaluateStreak
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Dedicated personal Home Screen widget for Our Memories.
 * Auto-flips through cached memory photos every 3 seconds via AdapterViewFlipper inside
 * the launcher process, keeping Anniversary countdown and Streak flame static with tiny RAM usage.
 */
class OurMemoriesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        ensurePeriodicSyncScheduled(context)
        val snapshot = WidgetCacheStore.readSnapshot(context)
        if (snapshot.poolCount > 1) {
            WidgetCacheStore.rotateToNextMemory(context, random = true)
        }
        appWidgetIds.forEach { appWidgetId ->
            updateSingleWidget(context, appWidgetManager, appWidgetId, refreshFlipperData = true)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ensurePeriodicSyncScheduled(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!hasAnyActiveWidget(context)) {
            cancelPeriodicSync(context)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val snapshot = WidgetCacheStore.readSnapshot(context)
                    if (snapshot.poolCount > 1) {
                        WidgetCacheStore.rotateToNextMemory(context, random = true)
                    }
                    // Also refresh streak status from cloud if signed in
                    val currentUid = Firebase.auth.currentUser?.uid
                    if (snapshot.albumId.isNotBlank() && currentUid != null) {
                        val dbId = context.getString(R.string.firestore_database_id)
                        val repo = AlbumRepository(FirebaseFirestore.getInstance(dbId))
                        val latestNote = repo.fetchWidgetNoteOnce(snapshot.albumId)
                        val latestStreak = repo.fetchStreakOnce(snapshot.albumId)
                        val evaluated = latestStreak?.let { evaluateStreak(it, true) }
                        if (latestNote != null) {
                            WidgetCacheStore.updateNoteOnlyFromSync(
                                context = context,
                                note = latestNote,
                                streakCount = evaluated?.activeCount,
                                streakMood = evaluated?.mood?.name,
                                currentUserId = currentUid,
                            )
                        }
                    }
                    updateAllWidgets(context, refreshFlipperData = true)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"
        const val EXTRA_OPEN_WIDGET_COMPOSER = "extra_open_widget_composer"
        private const val SYNC_JOB_ID = 774201
        private const val SYNC_INTERVAL_MS = 30L * 60L * 1000L // 30 min battery-friendly window
        internal const val PHOTO_CORNER_RADIUS_DP = 14f
        internal const val PHOTO_TARGET_PX = 280

        fun hasAnyActiveWidget(context: Context): Boolean {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val memIds = manager.getAppWidgetIds(ComponentName(appContext, OurMemoriesWidgetProvider::class.java))
            val partnerIds = manager.getAppWidgetIds(ComponentName(appContext, PartnerNoteWidgetProvider::class.java))
            return memIds.isNotEmpty() || partnerIds.isNotEmpty()
        }

        fun updateAllWidgets(context: Context, refreshFlipperData: Boolean = true) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val memIds = manager.getAppWidgetIds(ComponentName(appContext, OurMemoriesWidgetProvider::class.java))
            val partnerIds = manager.getAppWidgetIds(ComponentName(appContext, PartnerNoteWidgetProvider::class.java))
            if (memIds.isEmpty() && partnerIds.isEmpty()) return
            ensurePeriodicSyncScheduled(appContext)
            memIds.forEach { id -> updateSingleWidget(appContext, manager, id, refreshFlipperData) }
            partnerIds.forEach { id -> PartnerNoteWidgetProvider.updateSingleWidget(appContext, manager, id) }
        }

        fun syncAndUpdateFromApp(
            context: Context,
            album: Album,
            memories: List<Memory>,
            streak: StreakState?,
            widgetNote: WidgetNote?,
            currentUserId: String,
        ) {
            val appContext = context.applicationContext
            WidgetCacheStore.syncFromAppState(
                context = appContext,
                album = album,
                memories = memories,
                streak = streak,
                widgetNote = widgetNote,
                currentUserId = currentUserId,
            )
            updateAllWidgets(appContext)
        }

        fun requestPinWidget(context: Context): Boolean =
            requestPinForProvider(context, OurMemoriesWidgetProvider::class.java)

        fun requestPinPartnerWidget(context: Context): Boolean =
            requestPinForProvider(context, PartnerNoteWidgetProvider::class.java)

        private fun requestPinForProvider(context: Context, providerClass: Class<*>): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, providerClass)
            return manager.requestPinAppWidget(provider, null, null)
        }

        fun ensurePeriodicSyncScheduled(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val existing = scheduler.getPendingJob(SYNC_JOB_ID)
            if (existing != null) return
            val component = ComponentName(context, WidgetSyncJobService::class.java)
            val jobInfo = JobInfo.Builder(SYNC_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(SYNC_INTERVAL_MS)
                .setPersisted(true)
                .build()
            try {
                scheduler.schedule(jobInfo)
            } catch (_: Exception) {
            }
        }

        fun cancelPeriodicSync(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            scheduler.cancel(SYNC_JOB_ID)
        }

        @Suppress("DEPRECATION")
        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            refreshFlipperData: Boolean,
        ) {
            val snap = WidgetCacheStore.readSnapshot(context)
            val views = RemoteViews(context.packageName, R.layout.widget_our_memories_flipper)

            // Static empty-state copy shown only when no memories are cached yet
            views.setTextViewText(R.id.widget_empty_badge, "📸 ${snap.albumTitle}")
            views.setTextViewText(
                R.id.widget_empty_subtitle,
                "Ketuk untuk buka galeri ${snap.ownerNickname} & ${snap.partnerNickname}",
            )

            // Always show Anniversary countdown & live Streak flame status without flickering
            val annivText = "💞 ${WidgetCacheStore.anniversaryBadgeText(snap.anniversaryDate)}"
            val streakText = WidgetCacheStore.streakPillText(snap.streakCount, snap.streakMood)
            views.setTextViewText(R.id.widget_anniversary_pill, annivText)
            views.setTextViewText(R.id.widget_streak_pill, streakText)

            // Attach lazy RemoteViewsService adapter so AdapterViewFlipper cycles every 3s in launcher process
            val adapterIntent = Intent(context, MemoriesFlipperService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_memory_flipper, adapterIntent)
            views.setEmptyView(R.id.widget_memory_flipper, R.id.widget_empty_view)

            // Explicit PendingIntent template required for AdapterViewFlipper item taps on API 34+
            val openTemplateIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openTemplateFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val openTemplatePending = PendingIntent.getActivity(
                context,
                appWidgetId,
                openTemplateIntent,
                openTemplateFlags,
            )
            views.setPendingIntentTemplate(R.id.widget_memory_flipper, openTemplatePending)

            // Immutable PendingIntent for tapping static empty view or anniversary/streak pills
            val openImmutablePending = PendingIntent.getActivity(
                context,
                appWidgetId + 4000,
                openTemplateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_empty_view, openImmutablePending)
            views.setOnClickPendingIntent(R.id.widget_pills_row, openImmutablePending)

            // Tap refresh button -> reshuffle carousel start order & refresh streak status
            val refreshIntent = Intent(context, OurMemoriesWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 1000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_button, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
            if (refreshFlipperData) {
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_memory_flipper)
            }
        }

        internal fun toRoundedCenterCropBitmap(
            src: Bitmap,
            targetSize: Int,
            radiusPx: Float,
        ): Bitmap {
            val minSide = minOf(src.width, src.height)
            val cropX = (src.width - minSide) / 2
            val cropY = (src.height - minSide) / 2
            val square = Bitmap.createBitmap(src, cropX, cropY, minSide, minSide)
            val scaled = if (minSide != targetSize) {
                Bitmap.createScaledBitmap(square, targetSize, targetSize, true)
            } else {
                square
            }
            if (scaled !== square) square.recycle()

            val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(
                RectF(0f, 0f, targetSize.toFloat(), targetSize.toFloat()),
                radiusPx,
                radiusPx,
                paint,
            )
            scaled.recycle()
            return output
        }
    }
}
