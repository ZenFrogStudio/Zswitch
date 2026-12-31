package com.zenfrogstudio.zswitch.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

val CardShape = RoundedCornerShape(12.dp)

/** An icon to press. The mark is 22 wide, the place to press 48. */
@Composable
fun IconButton(@DrawableRes icon: Int, label: String, tint: Color = shades.muted, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick), Alignment.Center) { Icon(painterResource(icon), label, Modifier.size(22.dp), tint) }

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, isMain: Boolean = false, isEnabled: Boolean = true, onClick: () -> Unit) {
    val ink = if (isMain) shades.onAccent else shades.text
    Box(
        modifier.clip(CircleShape).background(if (isMain) shades.accent.copy(alpha = if (isEnabled) 1f else 0.5f) else shades.text.copy(alpha = 0.07f))
            .clickable(isEnabled, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 20.dp),
        Alignment.Center,
    ) { Text(text, color = if (isEnabled) ink else ink.copy(alpha = 0.5f), style = Type.strong, maxLines = 1) }
}

/** How something is, in a word. Always the word as well as the color. */
@Composable
fun StatusPill(text: String, color: Color) =
    Text(text, Modifier.background(color.copy(alpha = if (shades.isDark) 0.22f else 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp), color, style = Type.small, maxLines = 1)

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().background(shades.card, CardShape).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, shades.text, style = Type.heading)
        content()
    }

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = BasicTextField(
    value, onChange, modifier.fillMaxWidth().heightIn(min = 48.dp).background(shades.field, CardShape).padding(horizontal = 14.dp, vertical = 12.dp).semantics { contentDescription = hint },
    textStyle = Type.body.copy(color = shades.text), cursorBrush = SolidColor(shades.accent), maxLines = 6,
    decorationBox = { field -> Box { if (value.isEmpty()) Text(hint, color = shades.muted, style = Type.body); field() } },
)

/** Small print under something. */
@Composable
fun Note(text: String) = Text(text, color = shades.muted, style = Type.small)
