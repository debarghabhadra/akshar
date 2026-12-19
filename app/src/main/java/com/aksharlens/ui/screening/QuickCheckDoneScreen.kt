package com.aksharlens.ui.screening

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.BilingualText
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.components.OllieMood

/**
 * The child only sees a celebration: the same three stars for everyone. The gentle flag
 * ("On track" / "May need some support") is for grown-ups, behind the parent gate.
 */
@Composable
fun QuickCheckDoneScreen(onHome: () -> Unit, onGrownUps: () -> Unit) {
    AksharScreen {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Ollie(size = Sizes.OllieLg, mood = OllieMood.Amazed)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                repeat(3) { Icon(Icons.Filled.Star, null, tint = AksharColors.Secondary, modifier = Modifier.size(40.dp)) }
            }
            Text("All done!", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            BilingualText(ChildCopy.allDone, align = Alignment.CenterHorizontally, color = AksharColors.TextSecondary)
            AksharButton("Back home", onClick = onHome, modifier = Modifier.fillMaxWidth())
            AksharButton("For grown-ups: see the summary", onClick = onGrownUps, style = ButtonStyle.Outlined, icon = Icons.Filled.Lock, modifier = Modifier.fillMaxWidth())
        }
    }
}
