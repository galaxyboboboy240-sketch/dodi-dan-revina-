package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.WidgetCacheStore
import com.example.data.remote.AlbumRepository
import com.example.data.util.evaluateStreak
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Separate Home Screen widget strictly for receiving notes and photos from your partner.
 * Never shows messages sent by the current device user.
 */
class PartnerNoteWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        OurMemoriesWidgetProvider.ensurePeriodicSyncScheduled(context)
        appWidgetIds.forEach { id -> updateSingleWidget(context, appWidgetManager, id) }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        OurMemoriesWidgetProvider.ensurePeriodicSyncScheduled(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!OurMemoriesWidgetProvider.hasAnyActiveWidget(context)) {
            OurMemoriesWidgetProvider.cancelPeriodicSync(context)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_PARTNER_NOTE) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val snapshot = WidgetCacheStore.readSnapshot(context)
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
                    OurMemoriesWidgetProvider.updateAllWidgets(context, refreshFlipperData = false)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_PARTNER_NOTE = "com.example.widget.ACTION_REFRESH_PARTNER_NOTE"

        internal fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val snap = WidgetCacheStore.readSnapshot(context)
            val views = RemoteViews(context.packageName, R.layout.widget_our_memories)

            val hasPartnerNote = snap.noteMode == "note" &&
                snap.isNoteFromPartner &&
                (snap.noteMessage.isNotBlank() || snap.noteHasPhoto)

            if (hasPartnerNote) {
                val fromLabel = if (snap.noteSenderName.isNotBlank()) {
                    "💌 Dari ${snap.noteSenderName}"
                } else {
                    "💌 Pesan Pasangan"
                }
                views.setTextViewText(R.id.widget_badge, fromLabel)
                views.setTextViewText(
                    R.id.widget_title,
                    snap.noteMessage.ifBlank { "Foto spesial untuk kamu ❤️" },
                )
                views.setTextViewText(R.id.widget_subtitle, "Ketuk untuk balas pesan")
            } else {
                val targetName = snap.partnerNickname.ifBlank { "Pasangan" }
                views.setTextViewText(R.id.widget_badge, "💌 Pesan Pasangan")
                views.setTextViewText(R.id.widget_title, "Belum ada pesan baru dari $targetName")
                views.setTextViewText(R.id.widget_subtitle, "Ketuk untuk kirim pesan atau foto")
            }

            views.setTextViewText(
                R.id.widget_anniversary_pill,
                "💞 ${WidgetCacheStore.anniversaryBadgeText(snap.anniversaryDate)}",
            )
            views.setTextViewText(
                R.id.widget_streak_pill,
                WidgetCacheStore.streakPillText(snap.streakCount, snap.streakMood),
            )

            val bitmap = if (hasPartnerNote && snap.noteHasPhoto) {
                WidgetCacheStore.loadActiveBitmap(context, preferNote = true)
            } else {
                null
            }
            if (bitmap != null) {
                val radiusPx = OurMemoriesWidgetProvider.PHOTO_CORNER_RADIUS_DP *
                    context.resources.displayMetrics.density
                val rounded = OurMemoriesWidgetProvider.toRoundedCenterCropBitmap(
                    bitmap,
                    OurMemoriesWidgetProvider.PHOTO_TARGET_PX,
                    radiusPx,
                )
                bitmap.recycle()
                views.setImageViewBitmap(R.id.widget_photo, rounded)
                views.setViewVisibility(R.id.widget_photo, View.VISIBLE)
                views.setViewVisibility(R.id.widget_photo_placeholder, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_photo, View.GONE)
                views.setViewVisibility(R.id.widget_photo_placeholder, View.VISIBLE)
            }

            // Tap card -> open Widget Composer dialog directly
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(OurMemoriesWidgetProvider.EXTRA_OPEN_WIDGET_COMPOSER, true)
            }
            val openPending = PendingIntent.getActivity(
                context,
                appWidgetId + 2000,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            // Tap refresh -> check latest partner message from cloud
            val refreshIntent = Intent(context, PartnerNoteWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_PARTNER_NOTE
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 3000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_button, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
