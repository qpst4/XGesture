package com.slideindex.app.widget.component.imagesearch

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R

/**
 * 图六：点击底栏左下角原图缩略图弹出的「图片来源」局部毛玻璃菜单。
 */
@Composable
fun ImageSourceMenuOverlay(
    hasSourceImage: Boolean,
    onDismiss: () -> Unit,
    onPreviewOriginal: () -> Unit,
    onPickGallery: () -> Unit,
    onCaptureScreen: () -> Unit,
    onPickClipboard: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val menuBg = if (isDark) Color(0xEB262932) else Color(0xEBF3F5FA)
    val borderColor = if (isDark) Color(0x33FFFFFF) else Color(0x99FFFFFF)
    val headerColor = if (isDark) Color(0x88FFFFFF) else Color(0x80000000)
    val textColor = if (isDark) Color(0xF2FFFFFF) else Color(0xF2000000)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 62.dp)
                .width(188.dp)
                .shadow(14.dp, RoundedCornerShape(16.dp), clip = false)
                .clip(RoundedCornerShape(16.dp))
                .background(menuBg)
                .border(0.8.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 6.dp),
        ) {
            Text(
                text = stringResource(R.string.image_search_source_menu_cd),
                color = headerColor,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (hasSourceImage) {
                SourceMenuItemRow(stringResource(R.string.image_search_menu_preview_source), textColor) {
                    onDismiss()
                    onPreviewOriginal()
                }
            }
            SourceMenuItemRow(stringResource(R.string.image_search_pick_gallery_title), textColor) {
                onDismiss()
                onPickGallery()
            }
            SourceMenuItemRow(stringResource(R.string.image_search_pick_screenshot_title), textColor) {
                onDismiss()
                onCaptureScreen()
            }
            SourceMenuItemRow(stringResource(R.string.image_search_pick_clipboard_title), textColor) {
                onDismiss()
                onPickClipboard()
            }
        }
    }
}

@Composable
private fun SourceMenuItemRow(
    label: String,
    textColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
        )
    }
}

/**
 * 点击结果卡右下角 `⋮` 弹出的「图片操作」紧凑菜单（5 项）。
 */
@Composable
fun ImageResultActionMenuOverlay(
    item: ImageSearchResultItem,
    onDismiss: () -> Unit,
    onOpenSource: () -> Unit,
    onPinImage: () -> Unit,
    onCopyImage: () -> Unit,
    onSaveImage: () -> Unit,
    onSearchWithImage: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val menuBg = if (isDark) Color(0xEB262932) else Color(0xEBF3F5FA)
    val borderColor = if (isDark) Color(0x33FFFFFF) else Color(0x99FFFFFF)
    val textColor = if (isDark) Color(0xF2FFFFFF) else Color(0xF2000000)
    val disabledColor = if (isDark) Color(0x4DFFFFFF) else Color(0x4D000000)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x28000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(196.dp)
                .shadow(16.dp, RoundedCornerShape(16.dp), clip = false)
                .clip(RoundedCornerShape(16.dp))
                .background(menuBg)
                .border(0.8.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 6.dp),
        ) {
            val hasPage = item.pageUrl.isNotBlank()
            ResultActionMenuRow(
                icon = Icons.Rounded.OpenInNew,
                label = stringResource(R.string.image_search_menu_open_page),
                enabled = hasPage,
                color = if (hasPage) textColor else disabledColor,
                onClick = {
                    onDismiss()
                    onOpenSource()
                },
            )
            ResultActionMenuRow(
                icon = Icons.Rounded.PushPin,
                label = stringResource(R.string.image_search_menu_pin),
                enabled = true,
                color = textColor,
                onClick = {
                    onDismiss()
                    onPinImage()
                },
            )
            ResultActionMenuRow(
                icon = Icons.Rounded.ContentCopy,
                label = stringResource(R.string.image_search_menu_copy),
                enabled = true,
                color = textColor,
                onClick = {
                    onDismiss()
                    onCopyImage()
                },
            )
            ResultActionMenuRow(
                icon = Icons.Rounded.Download,
                label = stringResource(R.string.image_search_menu_save),
                enabled = true,
                color = textColor,
                onClick = {
                    onDismiss()
                    onSaveImage()
                },
            )
            ResultActionMenuRow(
                icon = Icons.Rounded.ImageSearch,
                label = stringResource(R.string.image_search_menu_search_this),
                enabled = true,
                color = textColor,
                onClick = {
                    onDismiss()
                    onSearchWithImage()
                },
            )
        }
    }
}

@Composable
private fun ResultActionMenuRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(17.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = color,
            fontSize = 13.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 图七：原图预览浮层（支持双指缩放与平移，底部 `钉图 / 复制 / 保存` 三枚胶囊）。
 */
@Composable
fun ImageOriginalPreviewOverlay(
    bitmap: Bitmap,
    title: String = stringResource(R.string.image_search_preview_title),
    onDismiss: () -> Unit,
    onPin: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val panelBg = if (isDark) Color(0xF51F222A) else Color(0xF5F6F7FB)
    val titleColor = if (isDark) Color(0xF2FFFFFF) else Color(0xF2000000)
    val closeBg = if (isDark) Color(0x1FFFFFFF) else Color(0x12000000)
    val chipBg = if (isDark) Color(0xFF2D313B) else Color.White

    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale <= 1.02f) Offset.Zero else offset + panChange
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(panelBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(closeBg)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.image_search_close_preview),
                        tint = titleColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .transformable(state = transformState),
                contentAlignment = Alignment.Center,
            ) {
                if (!bitmap.isRecycled) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewActionChip(stringResource(R.string.image_search_chip_pin), chipBg, titleColor, onPin)
                PreviewActionChip(stringResource(R.string.clipboard_card_menu_copy), chipBg, titleColor, onCopy)
                PreviewActionChip(stringResource(R.string.clipboard_card_action_save_image), chipBg, titleColor, onSave)
            }
        }
    }
}

@Composable
private fun PreviewActionChip(
    label: String,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .shadow(4.dp, RoundedCornerShape(19.dp), clip = false)
            .clip(RoundedCornerShape(19.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
