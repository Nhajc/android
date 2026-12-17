package com.nhajc.android.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.nhajc.android.data.repository.OfflineArtwork
import java.io.File

internal val LocalOfflineArtwork = staticCompositionLocalOf<OfflineArtwork?> { null }

@Composable
fun CoverImage(
    url: String?,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp)
) {
    val context = LocalPlatformContext.current

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            fallbackIcon,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (url != null) {
            val artwork = LocalOfflineArtwork.current
            val accountId = artwork?.account?.collectAsStateWithLifecycle(initialValue = null)?.value
            key(url, accountId) {
                val source = if (artwork != null && accountId != null) {
                    val revision by artwork.revision.collectAsStateWithLifecycle()
                    val resolved by produceState<Any?>(null, revision) {
                        value = artwork.resolve(accountId, url) ?: url
                    }
                    resolved
                } else {
                    url
                }

                if (source != null) {
                    val cacheKey = url.substringBefore('?')
                    val request = ImageRequest.Builder(context).data(source)
                    if (source is File) {
                        request.memoryCachePolicy(CachePolicy.DISABLED)
                    } else {
                        request.memoryCacheKey(cacheKey).diskCacheKey(cacheKey)
                    }

                    AsyncImage(
                        model = request.build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }
}
