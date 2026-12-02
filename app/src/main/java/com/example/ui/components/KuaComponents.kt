package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DashboardMode
import com.example.data.MarriageSchedule
import com.example.data.ValidationStatus
import com.example.data.formatIndonesianDate
import com.example.data.formatShortTimestamp
import com.example.data.todayIsoDate
import com.example.ui.theme.ChampagneAccent
import com.example.ui.theme.HeroEmeraldEnd
import com.example.ui.theme.HeroEmeraldStart
import com.example.ui.theme.StatusCancelledBg
import com.example.ui.theme.StatusCancelledFg
import com.example.ui.theme.StatusCompletedBg
import com.example.ui.theme.StatusCompletedFg
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingFg
import com.example.ui.theme.StatusReviewBg
import com.example.ui.theme.StatusReviewFg
import com.example.ui.theme.StatusRevisionBg
import com.example.ui.theme.StatusRevisionFg
import com.example.ui.theme.StatusVerifiedBg
import com.example.ui.theme.StatusVerifiedFg
import com.example.util.NikAgeValidator

data class StatusVisuals(
    val bgColor: Color,
    val fgColor: Color,
    val icon: ImageVector
)

fun ValidationStatus.visuals(): StatusVisuals = when (this) {
    ValidationStatus.MENUNGGU -> StatusVisuals(StatusPendingBg, StatusPendingFg, Icons.Filled.HourglassTop)
    ValidationStatus.VERIFIKASI_BERKAS -> StatusVisuals(StatusReviewBg, StatusReviewFg, Icons.Filled.FactCheck)
    ValidationStatus.PERLU_REVISI -> StatusVisuals(StatusRevisionBg, StatusRevisionFg, Icons.Filled.WarningAmber)
    ValidationStatus.TERVERIFIKASI -> StatusVisuals(StatusVerifiedBg, StatusVerifiedFg, Icons.Filled.Verified)
    ValidationStatus.SELESAI -> StatusVisuals(StatusCompletedBg, StatusCompletedFg, Icons.Filled.TaskAlt)
    ValidationStatus.DIBATALKAN -> StatusVisuals(StatusCancelledBg, StatusCancelledFg, Icons.Filled.Cancel)
}

@Composable
fun OfficialKuaLogoBadge(
    sizeDp: Int = 48,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.ic_logo_kua_resmi),
        contentDescription = stringResource(R.string.cd_app_emblem),
        contentScale = ContentScale.Fit,
        modifier = modifier.size(sizeDp.dp)
    )
}

@Composable
fun KuaHeroHeader(
    title: String,
    subtitle: String,
    officerName: String,
    roleBadge: String,
    isAdminAccount: Boolean,
    currentMode: DashboardMode,
    onSwitchMode: (DashboardMode) -> Unit,
    onSignOut: () -> Unit,
    onOpenMonthlyReport: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle institutional top accent line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                ChampagneAccent.copy(alpha = 0.85f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OfficialKuaLogoBadge(sizeDp = 48)
                        Column {
                            Text(
                                text = "KUA DONOROJO",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                    Text(
                                        text = roleBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onOpenMonthlyReport != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                            ) {
                                IconButton(
                                    onClick = onOpenMonthlyReport,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("hero_monthly_report_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureAsPdf,
                                        contentDescription = stringResource(R.string.cd_monthly_report),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = stringResource(R.string.cd_sign_out),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = officerName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isAdminAccount) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModeTogglePill(
                            label = "Admin KUA",
                            selected = currentMode == DashboardMode.ADMIN_KUA,
                            onClick = { onSwitchMode(DashboardMode.ADMIN_KUA) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_mode_admin")
                        )
                        ModeTogglePill(
                            label = "Modin",
                            selected = currentMode == DashboardMode.MODIN_DESA,
                            onClick = { onSwitchMode(DashboardMode.MODIN_DESA) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_mode_modin")
                        )
                        ModeTogglePill(
                            label = "Penghulu",
                            selected = currentMode == DashboardMode.PENGHULU,
                            onClick = { onSwitchMode(DashboardMode.PENGHULU) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_mode_penghulu")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) Color.White else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TodayWeddingsSpotlightSection(
    todaySchedules: List<MarriageSchedule>,
    isAdminMode: Boolean,
    onScheduleClick: (MarriageSchedule) -> Unit,
    onSendWhatsApp: ((MarriageSchedule) -> Unit)? = null,
    onSendWhatsAppPenghulu: ((MarriageSchedule) -> Unit)? = null,
    onSendPhoneNotif: ((MarriageSchedule) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val todayLabel = formatIndonesianDate(todayIsoDate())

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Today,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Jadwal Pengantin Hari Ini",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = todayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "${todaySchedules.size} Akad",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (todaySchedules.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tidak ada jadwal akad nikah untuk hari ini ($todayLabel).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    todaySchedules.forEach { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onScheduleClick(item) }
                                .testTag("today_schedule_${item.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${item.weddingTime} WIB",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    ValidationStatusBadge(status = item.resolvedStatus())
                                }

                                Text(
                                    text = "${item.groomName} & ${item.brideName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Text(
                                    text = buildString {
                                        append(item.villageName)
                                        if (item.modinName.isNotBlank()) {
                                            append(" • Modin: ${item.modinName}")
                                        }
                                        append(" • ${item.locationAddress}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (isAdminMode && (onSendWhatsApp != null || onSendWhatsAppPenghulu != null || onSendPhoneNotif != null)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (onSendWhatsApp != null) {
                                            Button(
                                                onClick = { onSendWhatsApp(item) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Send,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    "WA Modin",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (onSendWhatsAppPenghulu != null) {
                                            Button(
                                                onClick = { onSendWhatsAppPenghulu(item) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                ),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Send,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    "WA Penghulu",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (onSendPhoneNotif != null) {
                                            OutlinedButton(
                                                onClick = { onSendPhoneNotif(item) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .height(38.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.NotificationsActive,
                                                    contentDescription = "Notif HP",
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KpiSummaryStrip(
    totalCount: Int,
    pendingCount: Int,
    verifiedCount: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        KpiCard(
            value = totalCount.toString(),
            label = "Total Daftar",
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        KpiCard(
            value = pendingCount.toString(),
            label = "Perlu Cek",
            accentColor = StatusPendingFg,
            modifier = Modifier.weight(1f)
        )
        KpiCard(
            value = verifiedCount.toString(),
            label = "Terverifikasi",
            accentColor = StatusVerifiedFg,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun KpiCard(
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ValidationStatusBadge(
    status: ValidationStatus,
    modifier: Modifier = Modifier
) {
    val visuals = status.visuals()
    Surface(
        modifier = modifier,
        color = visuals.bgColor,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = visuals.icon,
                contentDescription = null,
                tint = visuals.fgColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = status.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = visuals.fgColor
            )
        }
    }
}

@Composable
fun ValidationProgressTimeline(
    status: ValidationStatus,
    modifier: Modifier = Modifier
) {
    val steps = listOf("Daftar", "Berkas", "Validasi", "Akad")
    val activeStep = status.stepIndex
    val isCancelled = status == ValidationStatus.DIBATALKAN
    val isRevision = status == ValidationStatus.PERLU_REVISI

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, label ->
            val reached = !isCancelled && index <= activeStep
            val isCurrentRevision = isRevision && index == 1
            val dotColor = when {
                isCancelled -> StatusCancelledFg.copy(alpha = 0.45f)
                isCurrentRevision -> StatusRevisionFg
                reached -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                if (index == 0) Color.Transparent
                                else if (!isCancelled && index <= activeStep) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                if (index == steps.lastIndex) Color.Transparent
                                else if (!isCancelled && index < activeStep) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isCurrentRevision) "Revisi" else label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrentRevision) StatusRevisionFg
                    else if (reached) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SearchAndStatusFilterBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedStatus: ValidationStatus?,
    onSelectStatus: (ValidationStatus?) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = "Cari pengantin, desa, modin, atau no. daftar...",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_search_clear)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_schedule_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedStatus == null,
                onClick = { onSelectStatus(null) },
                label = { Text("Semua") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
            ValidationStatus.entries.forEach { status ->
                FilterChip(
                    selected = selectedStatus == status,
                    onClick = {
                        onSelectStatus(if (selectedStatus == status) null else status)
                    },
                    label = { Text(status.shortLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = status.visuals().bgColor,
                        selectedLabelColor = status.visuals().fgColor
                    )
                )
            }
        }
    }
}

@Composable
fun ScheduleCard(
    schedule: MarriageSchedule,
    isAdminMode: Boolean,
    onClick: () -> Unit,
    onQuickVerify: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val status = schedule.resolvedStatus()
    val locationType = schedule.resolvedLocationType()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("schedule_card_${schedule.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            width = if (status == ValidationStatus.PERLU_REVISI) 1.5.dp else 1.dp,
            color = if (status == ValidationStatus.PERLU_REVISI) {
                StatusRevisionFg.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = schedule.registrationNumber,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                ValidationStatusBadge(status = status)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "${schedule.groomName} & ${schedule.brideName}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InfoChipInline(
                    icon = Icons.Filled.CalendarMonth,
                    text = formatIndonesianDate(schedule.weddingDate)
                )
                InfoChipInline(
                    icon = Icons.Filled.AccessTime,
                    text = "${schedule.weddingTime} WIB"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            InfoChipInline(
                icon = Icons.Filled.LocationOn,
                text = "${schedule.villageName} • ${locationType.label}"
            )

            if (schedule.modinName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                InfoChipInline(
                    icon = Icons.Filled.Person,
                    text = "Modin: ${schedule.modinName}"
                )
            }

            if (schedule.penghuluName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                InfoChipInline(
                    icon = Icons.Filled.Verified,
                    text = "Penghulu: ${schedule.penghuluName}"
                )
            }

            val waliSummary = schedule.waliSummaryText()
            if (waliSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                InfoChipInline(
                    icon = Icons.Filled.Person,
                    text = waliSummary
                )
            }

            val coupleAgeCheck = remember(schedule.groomNik, schedule.brideNik, schedule.weddingDate) {
                NikAgeValidator.analyzeCouple(
                    groomNik = schedule.groomNik,
                    brideNik = schedule.brideNik,
                    weddingDateIso = schedule.weddingDate
                )
            }
            if (coupleAgeCheck.requiresDispensasiKawin) {
                Spacer(modifier = Modifier.height(10.dp))
                DispensasiKawinCompactChip()
            }

            Spacer(modifier = Modifier.height(12.dp))
            ValidationProgressTimeline(status = status)

            AnimatedVisibility(visible = schedule.verificationNote.isNotBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    color = if (status == ValidationStatus.PERLU_REVISI) {
                        StatusRevisionBg.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "Catatan KUA: ${schedule.verificationNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status == ValidationStatus.PERLU_REVISI) {
                            StatusRevisionFg
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isAdminMode && (onQuickVerify != null || onEdit != null || onDelete != null)) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (schedule.documentsComplete) "Berkas N1–N4 Lengkap" else "Berkas Belum Lengkap",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (schedule.documentsComplete) StatusVerifiedFg else StatusPendingFg
                    )
                    DocumentChecklistCompactPill(
                        checklist = schedule.resolvedChecklist(),
                        documentsComplete = schedule.documentsComplete
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onQuickVerify != null) {
                        OutlinedButton(
                            onClick = onQuickVerify,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(42.dp)
                                .testTag("quick_verify_btn_${schedule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Verifikasi",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                    if (onEdit != null) {
                        OutlinedButton(
                            onClick = onEdit,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(42.dp)
                                .testTag("quick_edit_btn_${schedule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                    if (onDelete != null) {
                        OutlinedButton(
                            onClick = onDelete,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(42.dp)
                                .testTag("quick_delete_btn_${schedule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Hapus",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    DocumentChecklistCompactPill(
                        checklist = schedule.resolvedChecklist(),
                        documentsComplete = schedule.documentsComplete
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoChipInline(
    icon: ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDetailSheet(
    schedule: MarriageSchedule,
    isAdminMode: Boolean,
    onDismiss: () -> Unit,
    readOnlyRoleLabel: String = "Modin",
    onVerifyClick: (() -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    onSendWhatsApp: (() -> Unit)? = null,
    onSendWhatsAppPenghulu: (() -> Unit)? = null,
    onSendPhoneNotif: (() -> Unit)? = null,
    onAddToCalendar: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val status = schedule.resolvedStatus()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = schedule.registrationNumber,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${schedule.groomName} & ${schedule.brideName}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ValidationStatusBadge(status = status)
            }

            Spacer(modifier = Modifier.height(14.dp))
            ValidationProgressTimeline(status = status)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = status.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val detailAgeCheck = remember(schedule.groomNik, schedule.brideNik, schedule.weddingDate) {
                NikAgeValidator.analyzeCouple(
                    groomNik = schedule.groomNik,
                    brideNik = schedule.brideNik,
                    weddingDateIso = schedule.weddingDate
                )
            }
            if (detailAgeCheck.requiresDispensasiKawin) {
                Spacer(modifier = Modifier.height(12.dp))
                DispensasiKawinAlertCard(coupleAgeCheck = detailAgeCheck)
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(14.dp))

            DetailRow("Wilayah Desa", schedule.villageName)
            DetailRow("Modin Pendamping", schedule.modinName.ifBlank { "Belum ditentukan" })
            DetailRow("Tanggal Akad", formatIndonesianDate(schedule.weddingDate))
            DetailRow("Jam Akad", "${schedule.weddingTime} WIB")
            DetailRow("Jenis Lokasi", schedule.resolvedLocationType().label)
            DetailRow("Alamat Akad", schedule.locationAddress)
            DetailRow("Penghulu", schedule.penghuluName.ifBlank { "Belum ditentukan" })
            val waliType = schedule.resolvedWaliStatus()
            DetailRow("Status Wali Nikah", waliType.label)
            if (waliType == com.example.data.WaliStatus.WALI_NASAB) {
                if (schedule.waliRelationship.isNotBlank()) {
                    DetailRow("Hubungan Wali", schedule.waliRelationship)
                }
                if (schedule.waliName.isNotBlank()) {
                    val waliFullName = if (schedule.waliBin.isNotBlank()) {
                        "${schedule.waliName} bin ${schedule.waliBin}"
                    } else {
                        schedule.waliName
                    }
                    DetailRow("Nama Wali Nasab", waliFullName)
                }
                if (schedule.waliNik.isNotBlank()) {
                    DetailRow("NIK Wali", schedule.waliNik)
                }
                if (schedule.waliAddress.isNotBlank()) {
                    DetailRow("Alamat Wali", schedule.waliAddress)
                }
            } else {
                DetailRow(
                    "Penghulu Wali Hakim",
                    schedule.waliName.ifBlank { "Belum ditentukan" }
                )
                if (schedule.waliHakimReason.isNotBlank()) {
                    DetailRow("Sebab Wali Hakim", schedule.waliHakimReason)
                }
                if (schedule.waliAddress.isNotBlank()) {
                    DetailRow("No. Penetapan / Ket.", schedule.waliAddress)
                }
            }
            if (schedule.groomNik.isNotBlank()) {
                val groomAgeText = detailAgeCheck.groom
                    ?.takeIf { it.isValidDate }
                    ?.let { " (${it.formattedAge()}${if (it.requiresDispensasiKawin) " — < 19 thn" else ""})" }
                    .orEmpty()
                DetailRow("NIK Calon Suami", "${schedule.groomNik}$groomAgeText")
            }
            if (schedule.groomBin.isNotBlank()) {
                DetailRow("Bin (Ayah Suami)", schedule.groomBin)
            }
            if (schedule.groomAddress.isNotBlank()) {
                DetailRow("Alamat Calon Suami", schedule.groomAddress)
            }
            if (schedule.groomFatherAddress.isNotBlank()) {
                DetailRow("Alamat Ayah Suami", schedule.groomFatherAddress)
            }
            if (schedule.groomWhatsapp.isNotBlank()) {
                DetailRow("WA Calon Suami", schedule.groomWhatsapp)
            }
            if (schedule.brideNik.isNotBlank()) {
                val brideAgeText = detailAgeCheck.bride
                    ?.takeIf { it.isValidDate }
                    ?.let { " (${it.formattedAge()}${if (it.requiresDispensasiKawin) " — < 19 thn" else ""})" }
                    .orEmpty()
                DetailRow("NIK Calon Istri", "${schedule.brideNik}$brideAgeText")
            }
            if (schedule.brideBinti.isNotBlank()) {
                DetailRow("Binti (Ayah Istri)", schedule.brideBinti)
            }
            if (schedule.brideAddress.isNotBlank()) {
                DetailRow("Alamat Calon Istri", schedule.brideAddress)
            }
            if (schedule.brideFatherAddress.isNotBlank()) {
                DetailRow("Alamat Ayah Istri", schedule.brideFatherAddress)
            }
            if (schedule.brideWhatsapp.isNotBlank()) {
                DetailRow("WA Calon Istri", schedule.brideWhatsapp)
            }
            if (schedule.groomWhatsapp.isBlank() &&
                schedule.brideWhatsapp.isBlank() &&
                schedule.catinWhatsapp.isNotBlank()
            ) {
                DetailRow("WA Catin", schedule.catinWhatsapp)
            }
            DetailRow(
                "Kelengkapan Berkas",
                if (schedule.documentsComplete) "Lengkap (N1–N4 Terverifikasi)" else "Belum Lengkap"
            )
            Spacer(modifier = Modifier.height(8.dp))
            DocumentChecklistReadOnlyCard(checklist = schedule.resolvedChecklist())
            Spacer(modifier = Modifier.height(6.dp))
            if (schedule.verifiedByName.isNotBlank()) {
                DetailRow("Diverifikasi Oleh", schedule.verifiedByName)
            }
            DetailRow(
                "Pembaruan Terakhir",
                formatShortTimestamp(schedule.updatedAt ?: schedule.createdAt)
            )

            if (schedule.verificationNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Catatan Resmi Admin KUA Donorojo",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = schedule.verificationNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (isAdminMode) {
                Button(
                    onClick = { onVerifyClick?.invoke() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("detail_verify_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Lakukan Verifikasi Akhir")
                }

                if (onSendWhatsApp != null || onSendWhatsAppPenghulu != null || onSendPhoneNotif != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (onSendWhatsApp != null || onSendWhatsAppPenghulu != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (onSendWhatsApp != null) {
                                OutlinedButton(
                                    onClick = onSendWhatsApp,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("detail_send_wa_modin_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("WA Modin", maxLines = 1)
                                }
                            }
                            if (onSendWhatsAppPenghulu != null) {
                                OutlinedButton(
                                    onClick = onSendWhatsAppPenghulu,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("detail_send_wa_penghulu_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("WA Penghulu", maxLines = 1)
                                }
                            }
                        }
                    }
                    if (onSendPhoneNotif != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSendPhoneNotif,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kirim Notif HP")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onEditClick?.invoke() },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_edit_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_edit))
                    }
                    OutlinedButton(
                        onClick = { onDeleteClick?.invoke() },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_delete_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_delete))
                    }
                }
            } else {
                if (onAddToCalendar != null) {
                    Button(
                        onClick = onAddToCalendar,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("detail_add_to_calendar_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tambah Jadwal Ini ke Kalender HP")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Mode Pantau $readOnlyRoleLabel (Hanya Baca). Perubahan data dan verifikasi akhir dilakukan oleh Admin KUA Donorojo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
