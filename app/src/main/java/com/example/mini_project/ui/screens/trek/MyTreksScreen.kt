package com.example.mini_project.ui.screens.trek

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Trek
import com.example.mini_project.domain.model.TrekPrivacy
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun MyTreksScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onCreateTrek: () -> Unit,
    onJoinTrek: () -> Unit,
    onTrekSelected: () -> Unit
) {
    val activeTreks by viewModel.treks.collectAsState()
    val archivedTreks by viewModel.archivedTreks.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        TrailMeshTopBar(
            title = "My Treks",
            subtitle = "${activeTreks.size} active • ${archivedTreks.size} archived",
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCreateTrek,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.NatureGreenPrimary
                        ),
                        shape = TrailMeshShapes.ButtonPrimary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onJoinTrek,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            TrailMeshColors.NatureGreenPrimary
                        ),
                        shape = TrailMeshShapes.ButtonPrimary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GroupAdd,
                            contentDescription = null,
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Join",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.NatureGreenPrimary
                        )
                    }
                }
            }

            item {
                Text(
                    text = "ACTIVE TREKS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.NatureGreenPrimary,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (activeTreks.isEmpty()) {
                item {
                    EmptyTrekCard("No active trek yet. Create one or join with an invite.")
                }
            } else {
                items(activeTreks, key = { it.trekId }) { trek ->
                    TrekRow(
                        trek = trek,
                        isActive = trek.trekId.equals(activeTrekId, ignoreCase = true),
                        actionLabel = if (trek.trekId.equals(activeTrekId, ignoreCase = true)) {
                            "Open"
                        } else {
                            "Switch"
                        },
                        onAction = {
                            viewModel.switchTrek(trek.trekId)
                            onTrekSelected()
                        }
                    )
                }
            }

            if (archivedTreks.isNotEmpty()) {
                item {
                    Text(
                        text = "ARCHIVED / LEFT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF8A9A9B),
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
                items(archivedTreks, key = { it.trekId }) { trek ->
                    TrekRow(
                        trek = trek,
                        isActive = false,
                        actionLabel = "Reopen",
                        onAction = {
                            viewModel.switchTrek(trek.trekId)
                            onTrekSelected()
                        }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun TrekRow(
    trek: Trek,
    isActive: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAction),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) TrailMeshColors.MintSoft else Color.White
        ),
        border = androidx.compose.foundation.BorderStroke(
            if (isActive) 1.5.dp else 1.dp,
            if (isActive) TrailMeshColors.NatureGreenPrimary
            else Color(0xFFE2E8F0).copy(alpha = 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (trek.privacyMode == TrekPrivacy.INVITE_ONLY) {
                        Icons.Default.Lock
                    } else {
                        Icons.Default.Public
                    },
                    contentDescription = null,
                    tint = TrailMeshColors.NatureGreenPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Terrain,
                        contentDescription = null,
                        tint = TrailMeshColors.NatureGreenPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = trek.trekName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TrailMeshColors.TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${trek.trekId} • ${if (trek.privacyMode == TrekPrivacy.INVITE_ONLY) "Invite only" else "Open"}",
                    fontSize = 11.sp,
                    color = Color(0xFF5A7578),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (trek.description.isNotBlank()) {
                    Text(
                        text = trek.description,
                        fontSize = 11.sp,
                        color = Color(0xFF8A9A9B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.NatureGreenPrimary
                )
            }
        }
    }
}

@Composable
private fun EmptyTrekCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Color(0xFFE2E8F0).copy(alpha = 0.7f)
        )
    ) {
        Text(
            text = message,
            fontSize = 12.sp,
            color = Color(0xFF5A7578),
            modifier = Modifier.padding(20.dp)
        )
    }
}
