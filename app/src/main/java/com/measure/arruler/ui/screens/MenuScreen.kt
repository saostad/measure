package com.measure.arruler.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.measure.arruler.model.AppSettings
import com.measure.arruler.model.LengthUnit
import com.measure.arruler.ui.theme.ArchiveBgBottom
import com.measure.arruler.ui.theme.ArchiveBgMid
import com.measure.arruler.ui.theme.ArchiveBgTop
import com.measure.arruler.ui.theme.GlassCardBg
import com.measure.arruler.ui.theme.GlassCardBorder
import com.measure.arruler.ui.theme.MutedLavender
import com.measure.arruler.ui.theme.RulerDarkText
import com.measure.arruler.ui.theme.RulerDeepIndigo
import com.measure.arruler.ui.theme.RulerYellow

@Composable
fun MenuScreen(
    settings: AppSettings,
    isDepthSupported: Boolean,
    isVirtualFallback: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenArchive: () -> Unit,
    onStartNewMeasurement: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(ArchiveBgTop, ArchiveBgMid, ArchiveBgBottom))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 115.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Menu & Settings",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Customize units and AR precision",
                color = MutedLavender,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(22.dp))

            // Units Selector
            Text(
                text = "MEASUREMENT UNITS",
                color = MutedLavender,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LengthUnit.entries.forEach { unit ->
                    val selected = settings.unit == unit
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) RulerYellow else GlassCardBg,
                        border = BorderStroke(1.dp, if (selected) RulerYellow else GlassCardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onUpdateSettings { it.copy(unit = unit) } }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = unit.symbol,
                                color = if (selected) RulerDarkText else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = "AR ENGINE",
                color = MutedLavender,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsToggleRow(
                        title = "Magnetic Point Snapping",
                        subtitle = "Snap reticle to nearby placed points within 3.5 cm",
                        checked = settings.snapToPoints,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(snapToPoints = v) } }
                    )
                    SettingsToggleRow(
                        title = "Haptic Feedback",
                        subtitle = "Tactile click on point placement and capture",
                        checked = settings.hapticFeedback,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(hapticFeedback = v) } }
                    )
                    SettingsToggleRow(
                        title = "Show Surface Grid Dots",
                        subtitle = "Highlight detected floors, tables, and walls",
                        checked = settings.showPlaneGrid,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showPlaneGrid = v) } }
                    )
                    SettingsToggleRow(
                        title = "ARCore Depth API",
                        subtitle = "Use hardware depth sensor for 3D objects & edges",
                        checked = settings.useDepthApi,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(useDepthApi = v) } }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Device diagnostics pill
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = RulerDeepIndigo.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "AR Sensor Status",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    val engineText = when {
                        isVirtualFallback -> "Virtual Studio Fallback (Emulator / No ARCore)"
                        isDepthSupported -> "ARCore Active • Depth API Supported"
                        else -> "ARCore Active • Plane & Point Tracking"
                    }
                    Text(
                        text = engineText,
                        color = RulerYellow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        ArchiveBottomBar(
            activeTab = 1,
            onArchiveClick = onOpenArchive,
            onNewMeasureClick = onStartNewMeasurement,
            onMenuClick = {},
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = MutedLavender, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = RulerDarkText,
                checkedTrackColor = RulerYellow,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color.White.copy(alpha = 0.25f)
            )
        )
    }
}
