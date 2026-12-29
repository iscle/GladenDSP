package com.github.iscle.gladendsp.testing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import java.io.File

/** Draws the topmost window, dialogs and sheets included, to `app/build/outputs/screenshots`. */
fun ComposeTestRule.saveScreenshot(path: String) {
    waitForIdle()
    val root = onAllNodes(isRoot()).fetchSemanticsNodes().last().root as RootForTest
    val view: View = (root as ViewRootForTest).view.rootView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    runOnUiThread { view.draw(Canvas(bitmap)) }
    val file = File("build/outputs/screenshots/$path.png")
    file.parentFile!!.mkdirs()
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
}
