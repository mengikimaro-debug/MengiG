package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PhotoStorageHelper
import com.example.model.CropAspect
import com.example.model.GalleryItem
import com.example.model.PhotoEditParams
import com.example.model.PhotoFilter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(
    item: GalleryItem,
    saving: Boolean,
    onBack: () -> Unit,
    onSave: (sourceBitmap: Bitmap, params: PhotoEditParams, saveAsCopy: Boolean) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var sourceBitmap by remember(item.itemKey) { mutableStateOf<Bitmap?>(null) }
    var params by remember(item.itemKey) { mutableStateOf(PhotoEditParams()) }
    var activeTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(item.itemKey) {
        sourceBitmap = PhotoStorageHelper.loadBitmapForItem(context, item)
    }

    val liveColorFilter = remember(params.filter, params.brightness, params.contrast, params.saturation) {
        val cm = PhotoStorageHelper.buildColorMatrix(params)
        ColorFilter.colorMatrix(ColorMatrix(cm.array))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Photo") },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !saving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { params = PhotoEditParams() },
                        enabled = !saving
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset adjustments")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("photo_editor_screen")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = sourceBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    val cropRatio = params.cropAspect.ratio
                    val previewModifier = if (cropRatio != null) {
                        Modifier
                            .aspectRatio(cropRatio)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    } else {
                        Modifier.fillMaxSize()
                    }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = item.title,
                        colorFilter = liveColorFilter,
                        contentScale = if (cropRatio != null) ContentScale.Crop else ContentScale.Fit,
                        modifier = previewModifier.graphicsLayer {
                            rotationZ = params.rotationDegrees.toFloat()
                            scaleX = if (params.flipHorizontal) -1f else 1f
                        }
                    )
                }

                if (saving) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.78f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Saving…", color = Color.White)
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TabRow(
                        selectedTabIndex = activeTab,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Filters") })
                        Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Adjust") })
                        Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Crop & Rotate") })
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(152.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (activeTab) {
                            0 -> {
                                val previewBmp = remember(sourceBitmap) {
                                    sourceBitmap?.let { PhotoStorageHelper.scaleDown(it, 160).asImageBitmap() }
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(horizontal = 2.dp)
                                ) {
                                    items(PhotoFilter.entries) { filter ->
                                        val isSelected = params.filter == filter
                                        val thumbFilter = remember(filter) {
                                            ColorFilter.colorMatrix(
                                                ColorMatrix(
                                                    PhotoStorageHelper.buildColorMatrix(PhotoEditParams(filter = filter)).array
                                                )
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(74.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { params = params.copy(filter = filter) }
                                                .padding(2.dp)
                                                .testTag("editor_filter_${filter.name.lowercase()}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(66.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        width = if (isSelected) 2.5.dp else 1.dp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = RoundedCornerShape(12.dp)
                                                    )
                                            ) {
                                                if (previewBmp != null) {
                                                    Image(
                                                        bitmap = previewBmp,
                                                        contentDescription = filter.displayName,
                                                        colorFilter = thumbFilter,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = filter.displayName,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            1 -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    EditorAdjustmentSlider(
                                        label = "Brightness",
                                        valueText = "${(params.brightness * 100).roundToInt()}%",
                                        value = params.brightness,
                                        range = -0.45f..0.45f,
                                        onValueChange = { params = params.copy(brightness = it) }
                                    )
                                    EditorAdjustmentSlider(
                                        label = "Contrast",
                                        valueText = "${(params.contrast * 100).roundToInt()}%",
                                        value = params.contrast,
                                        range = 0.55f..1.75f,
                                        onValueChange = { params = params.copy(contrast = it) }
                                    )
                                    EditorAdjustmentSlider(
                                        label = "Saturation",
                                        valueText = "${(params.saturation * 100).roundToInt()}%",
                                        value = params.saturation,
                                        range = 0f..1.9f,
                                        onValueChange = { params = params.copy(saturation = it) }
                                    )
                                }
                            }

                            2 -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                params = params.copy(rotationDegrees = (params.rotationDegrees + 90) % 360)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("editor_rotate_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Rotate 90°")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                params = params.copy(flipHorizontal = !params.flipHorizontal)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("editor_flip_button")
                                        ) {
                                            Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Flip")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Crop,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        CropAspect.entries.forEach { aspect ->
                                            FilterChip(
                                                selected = params.cropAspect == aspect,
                                                onClick = { params = params.copy(cropAspect = aspect) },
                                                label = { Text(aspect.label) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { sourceBitmap?.let { bmp -> onSave(bmp, params, true) } },
                            enabled = sourceBitmap != null && !saving,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("editor_save_copy_button")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Copy")
                        }
                        Button(
                            onClick = { sourceBitmap?.let { bmp -> onSave(bmp, params, false) } },
                            enabled = sourceBitmap != null && !saving,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("editor_save_overwrite_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorAdjustmentSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(82.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(42.dp)
        )
    }
}
