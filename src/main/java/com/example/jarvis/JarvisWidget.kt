package com.example.jarvis

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews

class JarvisWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, build(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACT_TORCH) toggleTorch(context)
    }

    private fun build(c: Context): RemoteViews {
        val rv = RemoteViews(c.packageName, R.layout.jarvis_widget)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val listen = Intent(c, MainActivity::class.java)
        listen.putExtra("listen", true)
        listen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        rv.setOnClickPendingIntent(R.id.w_mic, PendingIntent.getActivity(c, 1, listen, flags))

        val open = Intent(c, MainActivity::class.java)
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        rv.setOnClickPendingIntent(R.id.w_left, PendingIntent.getActivity(c, 2, open, flags))

        val torch = Intent(c, JarvisWidget::class.java)
        torch.action = ACT_TORCH
        rv.setOnClickPendingIntent(R.id.w_torch, PendingIntent.getBroadcast(c, 3, torch, flags))
        return rv
    }

    private fun toggleTorch(c: Context) {
        val pending = goAsync()
        try {
            val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.first {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                var done = false
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (done || cameraId != id) return
                    done = true
                    try {
                        cm.setTorchMode(cameraId, !enabled)
                    } catch (e: Exception) {
                    }
                    cm.unregisterTorchCallback(this)
                    pending.finish()
                }
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            pending.finish()
        }
    }

    companion object {
        const val ACT_TORCH = "com.example.jarvis.TORCH"
    }
}
