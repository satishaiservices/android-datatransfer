package `in`.satishyadav.setulan.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun QrCodeImage(
    content: String?,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    foregroundColor: Int = AndroidColor.parseColor("#1C1412"),
    backgroundColor: Int = AndroidColor.WHITE
) {
    val pixelSize = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(180) }

    val bitmapState = produceState<ImageBitmap?>(initialValue = null, content, pixelSize, foregroundColor) {
        if (content.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            generateQrBitmap(
                content = content,
                sizePx = pixelSize,
                foregroundColor = foregroundColor,
                backgroundColor = backgroundColor
            )?.asImageBitmap()
        }
    }

    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (bitmapState.value != null) Color.White else MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        val qrBitmap = bitmapState.value
        if (qrBitmap != null) {
            Image(
                bitmap = qrBitmap,
                contentDescription = "Session QR Code",
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = "QR code inactive",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(44.dp)
            )
        }
    }
}

private fun generateQrBitmap(
    content: String,
    sizePx: Int,
    foregroundColor: Int,
    backgroundColor: Int
): Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 1
    )
    val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val width = bitMatrix.width
    val height = bitMatrix.height
    val pixels = IntArray(width * height)
    for (y in 0 until height) {
        val offset = y * width
        for (x in 0 until width) {
            pixels[offset + x] = if (bitMatrix[x, y]) foregroundColor else backgroundColor
        }
    }
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
    }
}.getOrNull()
