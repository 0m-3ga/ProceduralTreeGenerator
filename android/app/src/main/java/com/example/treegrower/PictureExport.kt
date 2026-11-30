package com.example.treegrower

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.tree.Tree

private const val PICTURE_WIDTH = 1080
private const val PICTURE_HEIGHT = 1440

/**
 * Draws the whole scene, as it looks on screen, into a picture. It uses the same drawing
 * code as the screen, so what is saved is what you see. [day] is the time of day shown.
 */
fun renderScenePicture(
    tree: Tree,
    light: Vector2,
    sunU: Float,
    sunV: Float,
    day: Float,
    drawer: TreeDrawer
): ImageBitmap {

    val bitmap = ImageBitmap(PICTURE_WIDTH, PICTURE_HEIGHT)
    val canvas = Canvas(bitmap)

    // 3 pixels per dp, like a phone 360 dp wide, so sizes match the screen
    val density = Density(3f)
    val geo = SceneGeometry(PICTURE_WIDTH.toFloat(), PICTURE_HEIGHT.toFloat(), 0f, 60f)

    CanvasDrawScope().draw(
        density,
        LayoutDirection.Ltr,
        canvas,
        Size(PICTURE_WIDTH.toFloat(), PICTURE_HEIGHT.toFloat())
    ) {
        drawScene(geo, day, sunU, sunV, light, 0.35f, tree, drawer)
    }

    return bitmap
}

/**
 * Saves the picture to Pictures/TreeGrower. Returns where it went, or null if that failed
 * or the phone is older than Android 10 (which would need extra permissions).
 */
fun saveToPictures(context: Context, picture: ImageBitmap, fileName: String): Uri? {

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return null
    }

    val resolver = context.contentResolver

    val details = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/TreeGrower")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }

    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, details) ?: return null

    return try {
        resolver.openOutputStream(uri)?.use { stream ->
            picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream)
        }

        // The picture only shows up in the gallery once it is no longer pending
        details.clear()
        details.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, details, null, null)

        uri
    } catch (error: Exception) {
        resolver.delete(uri, null, null)
        null
    }
}

/** Opens the share sheet for a saved picture. */
fun sharePicture(context: Context, uri: Uri) {

    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    context.startActivity(Intent.createChooser(send, "Share your tree"))
}
