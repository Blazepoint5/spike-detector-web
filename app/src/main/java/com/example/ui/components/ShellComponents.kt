package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.WordmarkStyle
import com.example.ui.theme.glassSurface
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberPressProgress
import dev.chrisbanes.haze.HazeState

@Composable
fun TopHeaderBar(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenTune: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val tokens = LocalClipFinderTokens.current
    val chromeMod = if (hazeState != null) {
        Modifier.glassSurface(
            shape = RectangleShape,
            hazeState = hazeState,
            level = DepthLevel.LEVEL_1
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(chromeMod)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_background_v2),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground_v2),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.44f
                            scaleY = 1.44f
                        }
                )
            }

            Text(
                text = stringResource(R.string.app_name),
                style = WordmarkStyle,
                color = tokens.textPrimary
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderCircleButton(
                icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = stringResource(R.string.cd_theme_toggle),
                testTag = "theme_toggle_button",
                onClick = onToggleTheme
            )
            HeaderCircleButton(
                icon = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.cd_tune_settings),
                testTag = "tune_settings_button",
                onClick = onOpenTune
            )
        }
    }
}

@Composable
private fun HeaderCircleButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interactionSource)
    val handleClick = rememberPressHapticTrigger(onClick)
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressBounce(interactionSource = interactionSource)
            .raised(
                shape = CircleShape,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2,
                pressProgress = pressProgress
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                role = Role.Button,
                onClick = handleClick
            )
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.textPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}
