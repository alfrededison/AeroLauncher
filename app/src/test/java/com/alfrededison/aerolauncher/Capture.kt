package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import java.io.File
import org.junit.Assert.assertEquals
import org.robolectric.shadows.ShadowLooper

/** Chụp cả màn hình vào `app/build/screenshots`, để so bằng mắt với `design/screens`. */
fun AndroidComposeTestRule<*, out ComponentActivity>.capture(name: String): Bitmap {
    waitForIdle()
    val view = activity.window.decorView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    var result = -1
    runOnUiThread {
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
    }
    waitForIdle()
    ShadowLooper.idleMainLooper()
    assertEquals(PixelCopy.SUCCESS, result)
    val directory = File("build/screenshots").apply { mkdirs() }
    File(directory, "$name-api${Build.VERSION.SDK_INT}.png").outputStream().use {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
    }
    return bitmap
}
