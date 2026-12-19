package rss.reader.translation.ricky.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import rss.reader.translation.ricky.util.DateUtil

/** 发丝分隔线（报纸栏目线）。 */
@Composable
fun Hairline(modifier: Modifier = Modifier, thicknessDp: Int = 1) {
    Box(
        modifier
            .fillMaxWidth()
            .height(thicknessDp.dp)
            .background(MaterialTheme.colorScheme.outline)
    )
}

/** 报头：双线 + 大号衬线报名 + 日期行（报纸头版样式）。 */
@Composable
fun Masthead(
    title: String = "译报",
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val dateLine = remember { DateUtil.mastheadDateLine() }
    Column(modifier.fillMaxWidth()) {
        Hairline(thicknessDp = 2)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            Hairline(thicknessDp = 1)
        }
        Text(
            title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 4.dp),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (subtitle.isNullOrBlank()) dateLine else "$dateLine · $subtitle",
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Hairline(thicknessDp = 2)
    }
}

/** 空状态占位。 */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Hairline()
    }
}
