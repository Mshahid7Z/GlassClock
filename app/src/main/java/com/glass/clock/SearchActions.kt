package com.glass.clock

import android.app.PendingIntent
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.RemoteViews

internal object SearchActions {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"
    private const val LENS = "com.google.ar.lens"

    fun bind(context: Context, views: RemoteViews) {
        val search = listOf(
            Intent("android.search.action.GLOBAL_SEARCH").setPackage(GOOGLE),
            Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, ""),
            web("https://www.google.com")
        )
        val voice = listOf(Intent(RecognizerIntent.ACTION_WEB_SEARCH)) + search
        val lens = listOfNotNull(
            context.packageManager.getLaunchIntentForPackage(LENS),
            Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")).setPackage(GOOGLE),
            web("https://lens.google.com")
        )
        views.setOnClickPendingIntent(R.id.search, open(context, 1, search))
        views.setOnClickPendingIntent(R.id.voice, open(context, 2, voice))
        views.setOnClickPendingIntent(R.id.lens, open(context, 3, lens))
        showGoogleIcon(context, views)
    }

    private fun web(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))

    private fun open(context: Context, code: Int, choices: List<Intent>): PendingIntent {
        val intent = choices.firstOrNull { it.resolveActivity(context.packageManager) != null }
            ?: choices.last()
        return PendingIntent.getActivity(
            context, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Uses the installed Google app's own icon; the magnifier stays if it is absent.
    private fun showGoogleIcon(context: Context, views: RemoteViews) {
        val icon = try {
            context.packageManager.getApplicationIcon(GOOGLE)
        } catch (exception: PackageManager.NameNotFoundException) {
            return
        }
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 96, 96)
        icon.draw(Canvas(bitmap))
        views.setImageViewBitmap(R.id.google, bitmap)
    }
}
