package com.example.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.R
import com.example.data.local.WidgetCacheStore
import com.example.data.local.WidgetMemoryItem

/**
 * Feeds one lightweight memory slide at a time into the Home Screen AdapterViewFlipper.
 * Because the launcher handles the 3-second flip timer and only keeps ~1-2 slides in RAM,
 * this keeps memory overhead tiny and avoids background alarms or wakeups.
 */
class MemoriesFlipperService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return MemoriesFlipperFactory(applicationContext)
    }
}

private class MemoriesFlipperFactory(
    private val context: Context,
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<WidgetMemoryItem> = emptyList()
    private var albumTitle: String = "Our Memories"
    private var coupleSubtitle: String = "Our Memories"

    override fun onCreate() {
        reloadMetadata()
    }

    override fun onDataSetChanged() {
        reloadMetadata()
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val item = items.getOrNull(position)
            ?: return RemoteViews(context.packageName, R.layout.widget_memory_flip_item)

        val views = RemoteViews(context.packageName, R.layout.widget_memory_flip_item)

        val badge = if (item.isOnThisDay) {
            if (item.yearsAgo > 0) "✨ Hari Ini · ${item.yearsAgo} thn lalu"
            else "✨ Hari Ini Dulu"
        } else {
            "📸 $albumTitle"
        }
        val datePart = item.dateLabel.ifBlank { coupleSubtitle }
        val subtitle = if (items.size > 1) {
            "$datePart · ${position + 1}/${items.size}"
        } else {
            datePart
        }

        views.setTextViewText(R.id.widget_item_badge, badge)
        views.setTextViewText(R.id.widget_item_title, item.title)
        views.setTextViewText(R.id.widget_item_subtitle, subtitle)

        // Decode only the requested slide in RGB_565 and bound tightly to avoid Binder/RAM pressure
        val raw = WidgetCacheStore.loadPoolBitmap(context, item.index)
        if (raw != null) {
            val radiusPx = OurMemoriesWidgetProvider.PHOTO_CORNER_RADIUS_DP *
                context.resources.displayMetrics.density
            val rounded = OurMemoriesWidgetProvider.toRoundedCenterCropBitmap(
                src = raw,
                targetSize = FLIP_PHOTO_TARGET_PX,
                radiusPx = radiusPx,
            )
            raw.recycle()
            views.setImageViewBitmap(R.id.widget_item_photo, rounded)
            views.setViewVisibility(R.id.widget_item_photo, View.VISIBLE)
            views.setViewVisibility(R.id.widget_item_photo_placeholder, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_item_photo, View.GONE)
            views.setViewVisibility(R.id.widget_item_photo_placeholder, View.VISIBLE)
        }

        // Fill-in intent combines with PendingIntent template so tapping any slide opens the app
        views.setOnClickFillInIntent(R.id.widget_item_root, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.index?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = false

    private fun reloadMetadata() {
        val snap = WidgetCacheStore.readSnapshot(context)
        albumTitle = snap.albumTitle.ifBlank { "Our Memories" }
        coupleSubtitle = "${snap.ownerNickname} & ${snap.partnerNickname}"
        items = WidgetCacheStore.readMemoryPool(context)
    }

    companion object {
        // 240px on a 112dp frame stays crisp while keeping each slide ~225 KB across Binder
        private const val FLIP_PHOTO_TARGET_PX = 240
    }
}
