package net.fuelo.testapp.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.fuelo.testapp.data.BrandLogoLoader
import net.fuelo.testapp.ui.map.MarkerIconFactory

@Composable
fun BrandLogoAvatar(
    logo: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(
        initialValue = BrandLogoLoader.getCached(logo),
        key1 = logo
    ) {
        val cached = BrandLogoLoader.getCached(logo)
        if (cached != null) {
            value = cached
        } else {
            value = null
            value = BrandLogoLoader.loadLogo(context, logo)
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape)
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = logo,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        val brandBg = Color(MarkerIconFactory.brandColor(logo))
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(brandBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = MarkerIconFactory.brandShortCode(logo),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}
