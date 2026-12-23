package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.util.ShopLogoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun rememberShopLogoBitmap(logoUpdatedAt: Long): ImageBitmap? {
  val context = LocalContext.current
  val bitmap by
    produceState<ImageBitmap?>(initialValue = null, context, logoUpdatedAt) {
      value =
        if (logoUpdatedAt > 0L) {
          withContext(Dispatchers.IO) {
            ShopLogoStorage.loadLogoBitmap(context)?.asImageBitmap()
          }
        } else {
          null
        }
    }
  return bitmap
}

@Composable
fun ShopLogoBadge(
  logoUpdatedAt: Long,
  size: Dp,
  cornerRadius: Dp = 12.dp,
  containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
  iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
  contentDescription: String = "Shop logo",
  modifier: Modifier = Modifier,
) {
  val logoBitmap = rememberShopLogoBitmap(logoUpdatedAt)
  val shape = RoundedCornerShape(cornerRadius)
  Surface(
    shape = shape,
    color = if (logoBitmap != null) Color.White else containerColor,
    modifier = modifier.size(size).clip(shape),
  ) {
    if (logoBitmap != null) {
      Image(
        bitmap = logoBitmap,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Filled.Storefront,
          contentDescription = contentDescription,
          tint = iconTint,
          modifier = Modifier.size(size * 0.56f),
        )
      }
    }
  }
}
