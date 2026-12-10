package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.theme.BivaCyan
import com.example.ui.theme.BivaDeepBlue
import com.example.ui.theme.BivaViolet
import com.example.ui.theme.FounderGold
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.VerifiedBadgeBlue

@Composable
fun BivaMarkIcon(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(BivaDeepBlue, BivaViolet, BivaCyan),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        val wave = Path().apply {
            moveTo(w * 0.24f, h * 0.62f)
            cubicTo(w * 0.36f, h * 0.22f, w * 0.56f, h * 0.80f, w * 0.76f, h * 0.38f)
        }
        drawPath(
            path = wave,
            color = Color.White,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = BivaCyan,
            radius = w * 0.08f,
            center = Offset(w * 0.76f, h * 0.38f)
        )
    }
}

@Composable
fun BivaConnectLogo(
    modifier: Modifier = Modifier,
    showSubtitle: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BivaMarkIcon(size = 34.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "Biva Connect",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (showSubtitle) {
                Text(
                    text = "Created by Robin Bro 69",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
fun VerifiedBadgeIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = "Verified account",
        tint = VerifiedBadgeBlue,
        modifier = modifier.size(size)
    )
}

@Composable
fun FounderBadgePill(
    label: String = "Founder",
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = BivaViolet.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(FounderGold)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = BivaViolet
            )
        }
    }
}

@Composable
fun ProfileDisplayNameRow(
    profile: PublicProfile,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = profile.displayName.ifBlank { "Biva User" },
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (profile.verified) {
            VerifiedBadgeIcon(size = 17.dp)
        }
        if (profile.founder) {
            FounderBadgePill()
        }
    }
}

@Composable
fun UserAvatar(
    displayName: String,
    avatarUrl: String,
    size: Dp = 44.dp,
    isOnline: Boolean = false,
    showFounderRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.size(size)) {
        val ringModifier = if (showFounderRing) {
            Modifier
                .size(size)
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(BivaViolet, BivaCyan)),
                    shape = CircleShape
                )
                .padding(3.dp)
        } else {
            Modifier.size(size)
        }

        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "$displayName avatar",
                contentScale = ContentScale.Crop,
                modifier = ringModifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        } else {
            val initials = displayName
                .trim()
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "B" }
            Box(
                modifier = ringModifier
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(BivaDeepBlue, BivaViolet)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }
        if (isOnline) {
            Box(
                modifier = Modifier
                    .size(size * 0.28f)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(OnlineGreen)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

@Composable
fun LowDataStatusChip(
    lowDataMode: Boolean,
    networkConnected: Boolean,
    modifier: Modifier = Modifier
) {
    if (!lowDataMode && networkConnected) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (!networkConnected) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
        } else {
            BivaCyan.copy(alpha = 0.16f)
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (!networkConnected) Icons.Outlined.CloudOff else Icons.Filled.DataSaverOn,
                contentDescription = null,
                tint = if (!networkConnected) MaterialTheme.colorScheme.error else BivaCyan,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = if (!networkConnected) "Offline" else "Low Data",
                style = MaterialTheme.typography.labelSmall,
                color = if (!networkConnected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun <T> BivaStateContent(
    state: UiState<T>,
    onRetry: (() -> Unit)? = null,
    content: @Composable (T) -> Unit
) {
    when (state) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                if (onRetry != null) {
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRetry) {
                        Text("Retry")
                    }
                }
            }
        }
        is UiState.Success -> content(state.data)
    }
}
