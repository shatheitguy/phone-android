package com.phone.shatheitguy.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun stroked(name: String, width: Float = 1.8f, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
        )
    }.build()

private fun filled(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black), pathBuilder = block)
    }.build()

private fun mixed(name: String, stroke: PathBuilder.() -> Unit, fill: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = stroke,
        )
        path(fill = SolidColor(Color.Black), pathBuilder = fill)
    }.build()

private fun PathBuilder.rrect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
    moveTo(l + rad, t)
    lineTo(r - rad, t)
    arcTo(rad, rad, 0f, false, true, r, t + rad)
    lineTo(r, b - rad)
    arcTo(rad, rad, 0f, false, true, r - rad, b)
    lineTo(l + rad, b)
    arcTo(rad, rad, 0f, false, true, l, b - rad)
    lineTo(l, t + rad)
    arcTo(rad, rad, 0f, false, true, l + rad, t)
    close()
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcTo(r, r, 0f, true, true, cx + r, cy)
    arcTo(r, r, 0f, true, true, cx - r, cy)
    close()
}

object IosIcons {
    val Library by lazy {
        stroked("library") {
            rrect(3f, 7f, 17.5f, 21f, 2.5f)
            moveTo(3.5f, 18f); lineTo(8f, 13.5f); lineTo(11f, 16.5f); lineTo(13f, 14.5f); lineTo(17f, 18.5f)
            circle(13f, 10.8f, 1.2f)
            moveTo(7f, 4f); lineTo(18.5f, 4f)
            arcTo(2.5f, 2.5f, 0f, false, true, 21f, 6.5f)
            lineTo(21f, 17f)
        }
    }
    val ForYou by lazy {
        mixed("foryou", stroke = { rrect(3f, 3f, 21f, 21f, 4.5f) }) {
            moveTo(12f, 17f)
            curveTo(6f, 13.2f, 7f, 7.5f, 9.6f, 7.5f)
            curveTo(10.8f, 7.5f, 11.6f, 8.2f, 12f, 9f)
            curveTo(12.4f, 8.2f, 13.2f, 7.5f, 14.4f, 7.5f)
            curveTo(17f, 7.5f, 18f, 13.2f, 12f, 17f)
            close()
        }
    }
    val Albums by lazy {
        stroked("albums") {
            rrect(3f, 8.5f, 21f, 21f, 2.5f)
            moveTo(5.5f, 5.5f); lineTo(18.5f, 5.5f)
            moveTo(8f, 2.8f); lineTo(16f, 2.8f)
        }
    }
    val Share by lazy {
        stroked("share") {
            moveTo(12f, 3f); lineTo(12f, 14.5f)
            moveTo(8.2f, 6.6f); lineTo(12f, 2.8f); lineTo(15.8f, 6.6f)
            moveTo(8.5f, 9.5f); lineTo(5.5f, 9.5f); lineTo(5.5f, 21f); lineTo(18.5f, 21f); lineTo(18.5f, 9.5f); lineTo(15.5f, 9.5f)
        }
    }
    val Trash by lazy {
        stroked("trash") {
            moveTo(4f, 6f); lineTo(20f, 6f)
            moveTo(9f, 6f); lineTo(9f, 3.8f); lineTo(15f, 3.8f); lineTo(15f, 6f)
            moveTo(6f, 6f); lineTo(7f, 20.5f); lineTo(17f, 20.5f); lineTo(18f, 6f)
            moveTo(10f, 10f); lineTo(10f, 17f)
            moveTo(14f, 10f); lineTo(14f, 17f)
        }
    }
    val Info by lazy {
        mixed("info", stroke = {
            circle(12f, 12f, 9f)
            moveTo(12f, 11f); lineTo(12f, 16.5f)
        }) { circle(12f, 7.7f, 1.1f) }
    }
    val Sliders by lazy {
        stroked("sliders") {
            moveTo(4f, 7f); lineTo(6.8f, 7f); moveTo(11.2f, 7f); lineTo(20f, 7f)
            circle(9f, 7f, 2.2f)
            moveTo(4f, 17f); lineTo(12.8f, 17f); moveTo(17.2f, 17f); lineTo(20f, 17f)
            circle(15f, 17f, 2.2f)
        }
    }
    val ChevronLeft by lazy { stroked("chevl", 2.3f) { moveTo(15f, 4.5f); lineTo(7.5f, 12f); lineTo(15f, 19.5f) } }
    val ChevronRight by lazy { stroked("chevr", 2.2f) { moveTo(9f, 4.5f); lineTo(16.5f, 12f); lineTo(9f, 19.5f) } }
    val Eye by lazy {
        stroked("eye") {
            moveTo(2.5f, 12f); quadTo(12f, 3f, 21.5f, 12f); quadTo(12f, 21f, 2.5f, 12f); close()
            circle(12f, 12f, 3f)
        }
    }
    val EyeSlash by lazy {
        stroked("eyeslash") {
            moveTo(2.5f, 12f); quadTo(12f, 3f, 21.5f, 12f); quadTo(12f, 21f, 2.5f, 12f); close()
            circle(12f, 12f, 3f)
            moveTo(4f, 4f); lineTo(20f, 20f)
        }
    }
    val Lock by lazy {
        mixed("lock", stroke = {
            moveTo(8.5f, 11f); lineTo(8.5f, 8f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 8f)
            lineTo(15.5f, 11f)
        }) { rrect(6f, 11f, 18f, 20.5f, 2f) }
    }
    val Video by lazy {
        stroked("video") {
            rrect(2.5f, 6.5f, 15.5f, 17.5f, 2.5f)
            moveTo(15.5f, 10.5f); lineTo(21f, 7.5f); lineTo(21f, 16.5f); lineTo(15.5f, 13.5f)
        }
    }
    val Selfie by lazy {
        stroked("selfie") {
            circle(12f, 9.5f, 3.5f)
            moveTo(5.5f, 20f); quadTo(12f, 12.5f, 18.5f, 20f)
            moveTo(3f, 7f); lineTo(3f, 3f); lineTo(7f, 3f)
            moveTo(17f, 3f); lineTo(21f, 3f); lineTo(21f, 7f)
        }
    }
    val Screenshot by lazy {
        stroked("screenshot") {
            rrect(6.5f, 2.5f, 17.5f, 21.5f, 2.5f)
            moveTo(9.2f, 9f); lineTo(9.2f, 6.5f); lineTo(11.5f, 6.5f)
            moveTo(14.8f, 15f); lineTo(14.8f, 17.5f); lineTo(12.5f, 17.5f)
        }
    }
    val Recording by lazy {
        mixed("recording", stroke = { circle(12f, 12f, 8.8f) }) { circle(12f, 12f, 4.2f) }
    }
    val Panorama by lazy {
        stroked("pano") {
            moveTo(2.5f, 6.5f); quadTo(12f, 4f, 21.5f, 6.5f); lineTo(21.5f, 17.5f)
            quadTo(12f, 15f, 2.5f, 17.5f); close()
        }
    }
    val Animated by lazy {
        stroked("animated") {
            rrect(3f, 9f, 15f, 21f, 2f)
            moveTo(6.5f, 6f); lineTo(16f, 6f); arcTo(2f, 2f, 0f, false, true, 18f, 8f); lineTo(18f, 17.5f)
            moveTo(10f, 3f); lineTo(19f, 3f); arcTo(2f, 2f, 0f, false, true, 21f, 5f); lineTo(21f, 14f)
        }
    }
    val Duplicate by lazy {
        stroked("dup") {
            rrect(3f, 7f, 16f, 21f, 2f)
            moveTo(7.5f, 3.5f); lineTo(18.5f, 3.5f); arcTo(2f, 2f, 0f, false, true, 20.5f, 5.5f); lineTo(20.5f, 16.5f)
        }
    }
    val Search by lazy {
        stroked("search", 2f) {
            circle(10.5f, 10.5f, 6.5f)
            moveTo(15.3f, 15.3f); lineTo(20.5f, 20.5f)
        }
    }
    val Filter by lazy {
        stroked("filter", 2f) {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(7f, 12f); lineTo(17f, 12f)
            moveTo(10f, 17f); lineTo(14f, 17f)
        }
    }
    val Play by lazy { filled("play") { moveTo(7.5f, 4.5f); lineTo(19.5f, 12f); lineTo(7.5f, 19.5f); close() } }
    val Filters by lazy {
        stroked("filters", 1.6f) {
            circle(9f, 9.5f, 5f); circle(15f, 9.5f, 5f); circle(12f, 14.5f, 5f)
        }
    }
    val Crop by lazy {
        stroked("crop") {
            moveTo(6.5f, 2.5f); lineTo(6.5f, 17.5f); lineTo(21.5f, 17.5f)
            moveTo(2.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 21.5f)
        }
    }
    val Rotate by lazy {
        stroked("rotate") {
            rrect(4f, 10f, 15f, 21f, 2f)
            moveTo(10f, 3.5f); quadTo(19f, 3.5f, 19f, 11f)
            moveTo(16.5f, 8.8f); lineTo(19f, 11.3f); lineTo(21.5f, 8.8f)
        }
    }
    val Sun by lazy {
        stroked("sun") {
            circle(12f, 12f, 4f)
            moveTo(12f, 2.5f); lineTo(12f, 4.5f); moveTo(12f, 19.5f); lineTo(12f, 21.5f)
            moveTo(2.5f, 12f); lineTo(4.5f, 12f); moveTo(19.5f, 12f); lineTo(21.5f, 12f)
            moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f); moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
            moveTo(5.3f, 18.7f); lineTo(6.7f, 17.3f); moveTo(17.3f, 6.7f); lineTo(18.7f, 5.3f)
        }
    }
    val Contrast by lazy {
        mixed("contrast", stroke = { circle(12f, 12f, 8.5f) }) {
            moveTo(12f, 3.5f); arcTo(8.5f, 8.5f, 0f, false, true, 12f, 20.5f); close()
        }
    }
    val Drop by lazy {
        stroked("drop") {
            moveTo(12f, 3f)
            curveTo(12f, 3f, 5.5f, 10f, 5.5f, 14.5f)
            arcTo(6.5f, 6.5f, 0f, false, false, 18.5f, 14.5f)
            curveTo(18.5f, 10f, 12f, 3f, 12f, 3f)
            close()
        }
    }
    val Thermo by lazy {
        stroked("thermo") {
            moveTo(10f, 14.5f); lineTo(10f, 5f); arcTo(2f, 2f, 0f, false, true, 14f, 5f); lineTo(14f, 14.5f)
            arcTo(3.6f, 3.6f, 0f, true, true, 10f, 14.5f)
        }
    }
    val Logo by lazy {
        filled("logo") {
            circle(16f, 7.5f, 2.3f)
            moveTo(2.5f, 19.5f); lineTo(8.8f, 10.5f); lineTo(12.6f, 15.6f); lineTo(15.4f, 12.3f); lineTo(21.5f, 19.5f); close()
        }
    }

    val Home by lazy {
        stroked("home") {
            moveTo(3.5f, 11f); lineTo(12f, 3.8f); lineTo(20.5f, 11f)
            moveTo(5.8f, 9.2f); lineTo(5.8f, 20f); lineTo(18.2f, 20f); lineTo(18.2f, 9.2f)
            moveTo(10f, 20f); lineTo(10f, 14.5f); lineTo(14f, 14.5f); lineTo(14f, 20f)
        }
    }
    /** Two four-pointed sparkles: the Yeet (clean up) tab. */
    val Sparkle by lazy {
        stroked("sparkle") {
            moveTo(10f, 5.5f); quadTo(10.7f, 12.3f, 17.5f, 13f); quadTo(10.7f, 13.7f, 10f, 20.5f)
            quadTo(9.3f, 13.7f, 2.5f, 13f); quadTo(9.3f, 12.3f, 10f, 5.5f); close()
            moveTo(18f, 2.8f); quadTo(18.3f, 5.2f, 20.7f, 5.5f); quadTo(18.3f, 5.8f, 18f, 8.2f)
            quadTo(17.7f, 5.8f, 15.3f, 5.5f); quadTo(17.7f, 5.2f, 18f, 2.8f); close()
        }
    }
    val Photo by lazy {
        stroked("photo") {
            rrect(3f, 5f, 21f, 19f, 2.5f)
            moveTo(3.5f, 17f); lineTo(9f, 11.5f); lineTo(13f, 15.5f); lineTo(15.5f, 13f); lineTo(20.5f, 18f)
            circle(16f, 9f, 1.6f)
        }
    }
    val VideoCam by lazy {
        stroked("videocam") {
            rrect(2.5f, 6f, 15.5f, 18f, 2.5f)
            moveTo(15.5f, 10.5f); lineTo(21f, 7.5f); lineTo(21f, 16.5f); lineTo(15.5f, 13.5f)
        }
    }
    val Music by lazy {
        stroked("music") {
            moveTo(9f, 17.5f); lineTo(9f, 5.5f); lineTo(19f, 3.8f); lineTo(19f, 15.8f)
            circle(6.6f, 17.5f, 2.4f); circle(16.6f, 15.8f, 2.4f)
            moveTo(9f, 9f); lineTo(19f, 7.3f)
        }
    }
    val Package by lazy {
        stroked("package") {
            moveTo(12f, 3f); lineTo(20f, 7.5f); lineTo(20f, 16.5f); lineTo(12f, 21f); lineTo(4f, 16.5f); lineTo(4f, 7.5f); close()
            moveTo(4f, 7.5f); lineTo(12f, 12f); lineTo(20f, 7.5f)
            moveTo(12f, 12f); lineTo(12f, 21f)
        }
    }
    val Clock by lazy {
        stroked("clock") { circle(12f, 12f, 8.8f); moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f) }
    }
    val Folder by lazy {
        stroked("folder") {
            moveTo(3f, 7f); lineTo(3f, 18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 19.8f); lineTo(19.2f, 19.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 21f, 18f); lineTo(21f, 9.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 7.4f); lineTo(11.5f, 7.4f); lineTo(9.6f, 5f); lineTo(4.8f, 5f)
            arcTo(1.8f, 1.8f, 0f, false, false, 3f, 6.8f)
        }
    }
    val FolderPlus by lazy {
        stroked("folderplus") {
            moveTo(3f, 7f); lineTo(3f, 18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 19.8f); lineTo(19.2f, 19.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 21f, 18f); lineTo(21f, 9.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 7.4f); lineTo(11.5f, 7.4f); lineTo(9.6f, 5f); lineTo(4.8f, 5f)
            arcTo(1.8f, 1.8f, 0f, false, false, 3f, 6.8f)
            moveTo(12f, 10.5f); lineTo(12f, 16.5f); moveTo(9f, 13.5f); lineTo(15f, 13.5f)
        }
    }
    val More by lazy {
        filled("more") { circle(5.5f, 12f, 1.7f); circle(12f, 12f, 1.7f); circle(18.5f, 12f, 1.7f) }
    }
    val Phone by lazy {
        stroked("phone") { rrect(6.5f, 2.8f, 17.5f, 21.2f, 2.6f); moveTo(10.5f, 18.4f); lineTo(13.5f, 18.4f) }
    }
    val SdCard by lazy {
        stroked("sd") {
            moveTo(9f, 3f); lineTo(17f, 3f)
            arcTo(2f, 2f, 0f, false, true, 19f, 5f); lineTo(19f, 19f)
            arcTo(2f, 2f, 0f, false, true, 17f, 21f); lineTo(7f, 21f)
            arcTo(2f, 2f, 0f, false, true, 5f, 19f); lineTo(5f, 7f); close()
            moveTo(10f, 6f); lineTo(10f, 9f); moveTo(13f, 6f); lineTo(13f, 9f); moveTo(16f, 6f); lineTo(16f, 9f)
        }
    }
    val Download by lazy {
        stroked("download") { circle(12f, 12f, 8.8f); moveTo(12f, 7.5f); lineTo(12f, 16f); moveTo(8.5f, 12.8f); lineTo(12f, 16.3f); lineTo(15.5f, 12.8f) }
    }
    val Doc by lazy {
        stroked("doc") {
            moveTo(6f, 3f); lineTo(14f, 3f); lineTo(19f, 8f); lineTo(19f, 21f); lineTo(6f, 21f); close()
            moveTo(14f, 3f); lineTo(14f, 8f); lineTo(19f, 8f)
        }
    }
    val Move by lazy {
        stroked("move") {
            moveTo(3f, 7f); lineTo(3f, 18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 19.8f); lineTo(19.2f, 19.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 21f, 18f); lineTo(21f, 9.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 7.4f); lineTo(11.5f, 7.4f); lineTo(9.6f, 5f); lineTo(4.8f, 5f)
            arcTo(1.8f, 1.8f, 0f, false, false, 3f, 6.8f)
            moveTo(8.5f, 13.5f); lineTo(15.5f, 13.5f); moveTo(12.8f, 10.8f); lineTo(15.5f, 13.5f); lineTo(12.8f, 16.2f)
        }
    }
    val Zip by lazy {
        stroked("zip") {
            rrect(5f, 3f, 19f, 21f, 2.5f)
            moveTo(12f, 3f); lineTo(12f, 5f); moveTo(12f, 7f); lineTo(12f, 9f); moveTo(12f, 11f); lineTo(12f, 13f)
            rrect(10.3f, 14f, 13.7f, 18f, 1f)
        }
    }
    val Tag by lazy {
        mixed("tag", {
            moveTo(3.5f, 4.8f); lineTo(3.5f, 11f); lineTo(12.8f, 20.3f)
            arcTo(1.5f, 1.5f, 0f, false, false, 14.9f, 20.3f); lineTo(20.3f, 14.9f)
            arcTo(1.5f, 1.5f, 0f, false, false, 20.3f, 12.8f); lineTo(11f, 3.5f); lineTo(4.8f, 3.5f)
            arcTo(1.3f, 1.3f, 0f, false, false, 3.5f, 4.8f)
        }) { circle(7.8f, 7.8f, 1.4f) }
    }
    val Pencil by lazy {
        stroked("pencil") { moveTo(4f, 20f); lineTo(5f, 15.5f); lineTo(16f, 4.5f); lineTo(19.5f, 8f); lineTo(8.5f, 19f); close(); moveTo(13.8f, 6.7f); lineTo(17.3f, 10.2f) }
    }
    val Copy by lazy {
        stroked("copy") { rrect(8.5f, 8.5f, 20f, 20f, 2.2f); moveTo(15.5f, 8.5f); lineTo(15.5f, 6f); arcTo(2f, 2f, 0f, false, false, 13.5f, 4f); lineTo(6f, 4f); arcTo(2f, 2f, 0f, false, false, 4f, 6f); lineTo(4f, 13.5f); arcTo(2f, 2f, 0f, false, false, 6f, 15.5f); lineTo(8.5f, 15.5f) }
    }
    val Sort by lazy {
        stroked("sort") { moveTo(7f, 4f); lineTo(7f, 20f); moveTo(3.5f, 16.5f); lineTo(7f, 20f); lineTo(10.5f, 16.5f); moveTo(17f, 20f); lineTo(17f, 4f); moveTo(13.5f, 7.5f); lineTo(17f, 4f); lineTo(20.5f, 7.5f) }
    }
    val Grid by lazy {
        stroked("grid") { rrect(4f, 4f, 10.5f, 10.5f, 1.5f); rrect(13.5f, 4f, 20f, 10.5f, 1.5f); rrect(4f, 13.5f, 10.5f, 20f, 1.5f); rrect(13.5f, 13.5f, 20f, 20f, 1.5f) }
    }
    val ListIcon by lazy {
        stroked("list") { moveTo(8.5f, 6f); lineTo(20f, 6f); moveTo(8.5f, 12f); lineTo(20f, 12f); moveTo(8.5f, 18f); lineTo(20f, 18f); circle(4.5f, 6f, 0.6f); circle(4.5f, 12f, 0.6f); circle(4.5f, 18f, 0.6f) }
    }
    val Check by lazy { stroked("check", 2.2f) { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 6.5f) } }
    val Star by lazy {
        stroked("star") { moveTo(12f, 3.5f); lineTo(14.6f, 8.9f); lineTo(20.5f, 9.6f); lineTo(16.1f, 13.6f); lineTo(17.3f, 19.5f); lineTo(12f, 16.6f); lineTo(6.7f, 19.5f); lineTo(7.9f, 13.6f); lineTo(3.5f, 9.6f); lineTo(9.4f, 8.9f); close() }
    }
    val Usb by lazy {
        stroked("usb") {
            rrect(7f, 9f, 17f, 21f, 2f)
            moveTo(9f, 9f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 9f)
            moveTo(11f, 5.5f); lineTo(11f, 6.5f); moveTo(13f, 5.5f); lineTo(13f, 6.5f)
        }
    }
    val Server by lazy {
        stroked("server") {
            rrect(3.5f, 4f, 20.5f, 10.5f, 2f)
            rrect(3.5f, 13.5f, 20.5f, 20f, 2f)
            circle(7f, 7.25f, 0.6f); circle(7f, 16.75f, 0.6f)
            moveTo(11f, 7.25f); lineTo(17f, 7.25f); moveTo(11f, 16.75f); lineTo(17f, 16.75f)
        }
    }
}

private fun svg(name: String, d: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(androidx.compose.ui.graphics.vector.addPathNodes(d), fill = SolidColor(Color.Black))
    }.build()

private fun svgLine(name: String, d: String, width: Float = 2f): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            androidx.compose.ui.graphics.vector.addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

private fun dot(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0z"

/** Icons for the Phone app. */
object PhoneIcons {
    val Handset by lazy {
        svg("handset", "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z")
    }
    val HangUp by lazy {
        svg("hangup", "M12 9c-1.6 0-3.15.25-4.6.72v3.1c0 .39-.23.74-.56.9-.98.49-1.87 1.12-2.66 1.85-.18.18-.43.28-.7.28-.28 0-.53-.11-.71-.29L.29 13.08c-.18-.17-.29-.42-.29-.7 0-.28.11-.53.29-.71C3.34 8.78 7.46 7 12 7s8.66 1.78 11.71 4.67c.18.18.29.43.29.71 0 .28-.11.53-.29.71l-2.48 2.48c-.18.18-.43.29-.71.29-.27 0-.52-.11-.7-.28-.79-.74-1.69-1.36-2.67-1.85-.33-.16-.56-.5-.56-.9v-3.1C15.15 9.25 13.6 9 12 9z")
    }
    val StarFill by lazy { svg("starf", "M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z") }
    val Recents by lazy {
        svg("recents", "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z")
    }
    val Contacts by lazy {
        svg("contacts", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 4c1.93 0 3.5 1.57 3.5 3.5S13.93 13 12 13s-3.5-1.57-3.5-3.5S10.07 6 12 6zm0 14c-2.03 0-4.43-.82-6.14-2.88C7.55 15.8 9.68 15 12 15s4.45.8 6.14 2.12C16.43 19.18 14.03 20 12 20z")
    }
    val Keypad by lazy {
        svg("keypad", buildString {
            for (r in 0 until 4) for (col in 0 until 3) {
                if (r == 3 && col != 1) continue
                append(dot(6f + col * 6f, 3.5f + r * 5.6f, 2.1f))
            }
        })
    }
    val Voicemail by lazy {
        svg("vm", "M18.5 6C15.46 6 13 8.46 13 11.5c0 1.33.47 2.55 1.26 3.5H9.74c.79-.95 1.26-2.17 1.26-3.5C11 8.46 8.54 6 5.5 6S0 8.46 0 11.5 2.46 17 5.5 17h13c3.04 0 5.5-2.46 5.5-5.5S21.54 6 18.5 6zm-13 9C3.57 15 2 13.43 2 11.5S3.57 8 5.5 8 9 9.570 9 11.5 7.43 15 5.5 15zm13 0c-1.93 0-3.5-1.57-3.5-3.5S16.57 8 18.5 8 22 9.57 22 11.5 20.43 15 18.5 15z")
    }
    val MicOff by lazy {
        svg("micoff", "M19 11h-1.7c0 .74-.16 1.43-.43 2.05l1.23 1.23c.56-.98.9-2.09.9-3.28zm-4.02.17c0-.06.02-.11.02-.17V5c0-1.66-1.34-3-3-3S9 3.34 9 5v.18l5.98 5.99zM4.27 3L3 4.27l6.01 6.01V11c0 1.66 1.33 3 2.99 3 .22 0 .44-.03.65-.08l1.66 1.66c-.71.33-1.5.52-2.31.52-2.76 0-5.3-2.1-5.3-5.1H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c.91-.13 1.77-.45 2.54-.9L19.73 21 21 19.73 4.27 3z")
    }
    val Speaker by lazy {
        svg("speaker", "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.850-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z")
    }
    val Bluetooth by lazy {
        svg("bt", "M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71-4.3-4.29 4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z")
    }
    val Plus by lazy { svgLine("plus", "M12 4.5v15M4.5 12h15", 2.2f) }
    val Pause by lazy { svg("pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z") }
    val Merge by lazy { svg("merge", "M17 20.41L18.41 19 15 15.59 13.59 17 17 20.41zM7.5 8H11v5.59L5.59 19 7 20.41l6-6V8h3.5L12 3.5 7.5 8z") }
    val Swap by lazy { svg("swap", "M6.99 11L3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-3.99-4v3H10v2h7.01v3L21 9z") }
    val Message by lazy { svg("msg", "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z") }
    val Mail by lazy { svg("mail", "M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z") }
    val Backspace by lazy {
        svg("bksp", "M22 3H7c-.69 0-1.23.35-1.59.88L0 12l5.41 8.11c.36.53.9.89 1.59.89h15c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H7.07L2.4 12l4.66-7H22v14zm-11.59-2L14 13.41 17.59 17 19 15.59 15.41 12 19 8.41 17.59 7 14 10.59 10.41 7 9 8.41 12.59 12 9 15.59z")
    }
    val Block by lazy {
        svg("block", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9C4.63 15.55 4 13.85 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.310 7.1C19.37 8.45 20 10.15 20 12c0 4.42-3.58 8-8 8z")
    }
    val PersonAdd by lazy {
        svg("padd", "M15 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm-9-2V7H4v3H1v2h3v3h2v-3h3v-2H6zm9 4c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z")
    }
    val Person by lazy { svg("person", "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z") }
    val People by lazy {
        svg("people", "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.970 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z")
    }
    val Outgoing by lazy { svg("out", "M9 5v2h6.59L4 18.59 5.41 20 17 8.41V15h2V5z") }
    val Incoming by lazy { svg("in", "M20 5.41L18.59 4 7 15.59V9H5v10h10v-2H8.41z") }
    val Sim by lazy {
        svg("sim", "M19.99 4c0-1.1-.89-2-1.99-2h-8L4 8v12c0 1.1.9 2 2 2h12.01c1.1 0 1.99-.9 1.99-2l-.01-16zM9 19H7v-2h2v2zm8 0h-2v-2h2v2zm-8-4H7v-4h2v4zm4 4h-2v-4h2v4zm0-6h-2v-2h2v2zm4 2h-2v-4h2v4z")
    }
    val Close by lazy { svgLine("close", "M6 6l12 12M18 6L6 18", 2.2f) }
}
