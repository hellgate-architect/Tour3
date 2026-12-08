package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.AuthHelper
import com.example.data.CameraPreset
import com.example.data.StudioPreferences
import com.example.ui.theme.AmberOptic
import com.example.ui.theme.CyanSpatial
import com.example.ui.theme.VioletAr

@Composable
fun SettingsScreen(
    userEmail: String,
    userName: String,
    preferences: StudioPreferences,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleAutoOptimize: (Boolean) -> Unit,
    onSelectDefaultPreset: (CameraPreset) -> Unit,
    onToggleGridOverlay: (Boolean) -> Unit,
    onToggleGyroMagicWindow: (Boolean) -> Unit,
    onToggleHapticSnap: (Boolean) -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineSmall
            )
        }

        // User Profile Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(CyanSpatial.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = CyanSpatial, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName.ifBlank { "کاربر تورنگار ۳۶۰" },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = userEmail.ifBlank { "حساب گوگل متصل" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Camera Optimization Section
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("بهینه‌سازی خودکار دوربین", style = MaterialTheme.typography.titleMedium, color = AmberOptic)

                    SettingToggleRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "بهینه‌سازی خودکار Camera2",
                        subtitle = "انتخاب لنز عریض، قفل نور/رنگ پس از فریم اول و لرزش‌گیر",
                        checked = preferences.autoOptimizeCamera,
                        onCheckedChange = onToggleAutoOptimize
                    )

                    Text("پروفیل پیش‌فرض دوربین", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CameraPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = preferences.defaultCameraPreset == preset,
                                onClick = { onSelectDefaultPreset(preset) },
                                label = { Text(preset.labelFa) }
                            )
                        }
                    }

                    SettingToggleRow(
                        icon = Icons.Rounded.GridOn,
                        title = "خطوط راهنمای تراز و افق",
                        subtitle = "نمایش شبکه سه‌قسمتی هنگام ثبت ۳۶۰°",
                        checked = preferences.gridOverlayEnabled,
                        onCheckedChange = onToggleGridOverlay
                    )

                    SettingToggleRow(
                        icon = Icons.Rounded.Vibration,
                        title = "بازخورد لمسی هنگام ثبت زاویه",
                        subtitle = "لرزش کوتاه هنگام قفل شدن خودکار هر سکتور",
                        checked = preferences.hapticSnapFeedback,
                        onCheckedChange = onToggleHapticSnap
                    )
                }
            }
        }

        // Viewer & Theme Section
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("نمایشگر ۳۶۰° و ظاهر استودیو", style = MaterialTheme.typography.titleMedium, color = VioletAr)

                    SettingToggleRow(
                        icon = Icons.Rounded.ScreenRotation,
                        title = "حالت پنجره جادویی (ژیروسکوپ)",
                        subtitle = "چرخش نمای ۳۶۰° همگام با حرکت گوشی",
                        checked = preferences.gyroMagicWindowDefault,
                        onCheckedChange = onToggleGyroMagicWindow
                    )

                    SettingToggleRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "تم تیره استودیویی",
                        subtitle = "حالت پیش‌فرض کم‌نور مناسب ویرایش و نمایش تور",
                        checked = preferences.darkTheme,
                        onCheckedChange = onToggleDarkTheme
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    AuthHelper.signOut(credentialManager, scope, onSignedOut)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.error
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out))
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = CyanSpatial, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
