package com.contestpulse.feature.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

enum class PinWidgetResult {
    REQUESTED,
    ALREADY_PINNED,
    UNSUPPORTED,
}

object WidgetPinHelper {

    fun isPinSupported(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return manager.isRequestPinAppWidgetSupported
    }

    fun hasPinnedWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, ContestWidgetProvider::class.java)
        return manager.getAppWidgetIds(provider).isNotEmpty()
    }

    fun requestPinWidget(context: Context): PinWidgetResult {
        if (hasPinnedWidget(context)) return PinWidgetResult.ALREADY_PINNED
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return PinWidgetResult.UNSUPPORTED
        val provider = ComponentName(context, ContestWidgetProvider::class.java)
        val accepted = manager.requestPinAppWidget(provider, null, null)
        return if (accepted) PinWidgetResult.REQUESTED else PinWidgetResult.UNSUPPORTED
    }
}
