package com.zenfrogstudio.zswitch.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zenfrogstudio.zswitch.R
import com.zenfrogstudio.zswitch.core.Project

/** What is on the screen while it listens. Nobody has to look at it, but whoever does can press a project instead of saying it. */
@Composable
fun ListenPanel(title: String, detail: String, isListening: Boolean, projects: List<Project>, onPick: (Project) -> Unit, onClose: () -> Unit) {
    val still = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize().clickable(still, null, onClickLabel = "Close", onClick = onClose).safeDrawingPadding().padding(12.dp), Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().background(shades.card, CardShape).clickable(still, null) {}.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            val beat by rememberInfiniteTransition(label = "listening").animateFloat(1f, 1.12f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "beat")
            Box(Modifier.size(64.dp).scale(if (isListening) beat else 1f).background(if (isListening) shades.accent else shades.stripe, CircleShape), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(28.dp), if (isListening) shades.onAccent else shades.muted)
            }
            Text(title, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, shades.text, style = Type.heading, textAlign = TextAlign.Center)
            if (detail.isNotEmpty()) Text(detail, color = shades.muted, style = Type.body, textAlign = TextAlign.Center)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                items(projects, { it.id }) { project ->
                    Text(project.name, Modifier.fillMaxWidth().clickable { onPick(project) }.padding(vertical = 13.dp, horizontal = 8.dp), shades.text, style = Type.body)
                }
            }
        }
    }
}
