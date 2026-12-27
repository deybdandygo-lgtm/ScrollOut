package com.personal.LessScreen.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.personal.LessScreen.R

/**
 * Minimal geometric ScrollOut "Break-Out S" ribbon mark backed by [R.drawable.ic_scrollout_mark],
 * guaranteeing exact vector parity with the adaptive launcher icon foreground.
 */
@Composable
fun ScrollOutLogoMark(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    Icon(
        painter = painterResource(id = R.drawable.ic_scrollout_mark),
        contentDescription = contentDescription,
        tint = color,
        modifier = modifier,
    )
}

/**
 * Squircle emerald badge containing the white [ScrollOutLogoMark], mirroring the adaptive icon.
 */
@Composable
fun ScrollOutLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    markColor: Color = Color.White,
    cornerRadius: Dp = size * 0.28f,
    contentDescription: String? = null,
) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            ScrollOutLogoMark(
                color = markColor,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(0.84f),
            )
        }
    }
}
