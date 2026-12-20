package com.myhuanxing.app.manager.ui.guide

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Launch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.ui.theme.brandGradient

private const val GITHUB_URL = "https://github.com/yizhidahaozi/MyHuanXing"

private data class GuideItem(val titleRes: Int, val bodyRes: Int)
private data class GuideGroup(val titleRes: Int, val items: List<GuideItem>)

// Every feature / mode / question is its own item, grouped by topic. Content lives in string
// resources so it stays fully translatable and stays readable offline.
private val GUIDE_GROUPS = listOf(
    GuideGroup(R.string.guide_g1_title, listOf(
        GuideItem(R.string.guide_g1_i1_t, R.string.guide_g1_i1_b),
        GuideItem(R.string.guide_g1_i2_t, R.string.guide_g1_i2_b),
        GuideItem(R.string.guide_g1_i3_t, R.string.guide_g1_i3_b),
        GuideItem(R.string.guide_g1_i4_t, R.string.guide_g1_i4_b),
        GuideItem(R.string.guide_g1_i5_t, R.string.guide_g1_i5_b),
    )),
    GuideGroup(R.string.guide_g2_title, listOf(
        GuideItem(R.string.guide_g2_i1_t, R.string.guide_g2_i1_b),
        GuideItem(R.string.guide_g2_i2_t, R.string.guide_g2_i2_b),
        GuideItem(R.string.guide_g2_i3_t, R.string.guide_g2_i3_b),
        GuideItem(R.string.guide_g2_i4_t, R.string.guide_g2_i4_b),
    )),
    GuideGroup(R.string.guide_g3_title, listOf(
        GuideItem(R.string.guide_g3_i1_t, R.string.guide_g3_i1_b),
        GuideItem(R.string.guide_g3_i2_t, R.string.guide_g3_i2_b),
        GuideItem(R.string.guide_g3_i3_t, R.string.guide_g3_i3_b),
    )),
    GuideGroup(R.string.guide_g4_title, listOf(
        GuideItem(R.string.guide_g4_i1_t, R.string.guide_g4_i1_b),
        GuideItem(R.string.guide_g4_i2_t, R.string.guide_g4_i2_b),
        GuideItem(R.string.guide_g4_i3_t, R.string.guide_g4_i3_b),
    )),
    GuideGroup(R.string.guide_g5_title, listOf(
        GuideItem(R.string.guide_g5_i1_t, R.string.guide_g5_i1_b),
        GuideItem(R.string.guide_g5_i2_t, R.string.guide_g5_i2_b),
    )),
    GuideGroup(R.string.guide_g6_title, listOf(
        GuideItem(R.string.guide_g6_i1_t, R.string.guide_g6_i1_b),
        GuideItem(R.string.guide_g6_i2_t, R.string.guide_g6_i2_b),
    )),
    GuideGroup(R.string.guide_g7_title, listOf(
        GuideItem(R.string.guide_g7_i1_t, R.string.guide_g7_i1_b),
    )),
    GuideGroup(R.string.guide_g8_title, listOf(
        GuideItem(R.string.guide_g8_i1_t, R.string.guide_g8_i1_b),
        GuideItem(R.string.guide_g8_i2_t, R.string.guide_g8_i2_b),
        GuideItem(R.string.guide_g8_i3_t, R.string.guide_g8_i3_b),
        GuideItem(R.string.guide_g8_i4_t, R.string.guide_g8_i4_b),
    )),
    GuideGroup(R.string.guide_g9_title, listOf(
        GuideItem(R.string.guide_g9_i1_t, R.string.guide_g9_i1_b),
    )),
    GuideGroup(R.string.guide_g10_title, listOf(
        GuideItem(R.string.guide_g10_i1_t, R.string.guide_g10_i1_b),
        GuideItem(R.string.guide_g10_i2_t, R.string.guide_g10_i2_b),
        GuideItem(R.string.guide_g10_i3_t, R.string.guide_g10_i3_b),
        GuideItem(R.string.guide_g10_i4_t, R.string.guide_g10_i4_b),
        GuideItem(R.string.guide_g10_i5_t, R.string.guide_g10_i5_b),
        GuideItem(R.string.guide_g10_i6_t, R.string.guide_g10_i6_b),
        GuideItem(R.string.guide_g10_i7_t, R.string.guide_g10_i7_b),
        GuideItem(R.string.guide_g10_i8_t, R.string.guide_g10_i8_b),
        GuideItem(R.string.guide_g10_i9_t, R.string.guide_g10_i9_b),
        GuideItem(R.string.guide_g10_i10_t, R.string.guide_g10_i10_b),
    )),
)

/**
 * Built-in, fully offline usage guide. This is a read-only reference screen: it has no settings,
 * no toggles and no ViewModel, so it can never become a non-functional "decorative" control.
 * Each feature is explained in its own card, grouped by topic for easy scanning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(navController: NavController) {
    Scaffold(
        topBar = { GuideTopAppBar(navController) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Intro card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.guide_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }

            GUIDE_GROUPS.forEach { group ->
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(group.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.height(8.dp))
                group.items.forEach { item ->
                    GuideItemCard(item)
                    Spacer(Modifier.height(10.dp))
                }
            }

            // Footer with a tappable project address (real destination, not decoration).
            Spacer(Modifier.height(10.dp))
            val context = LocalContext.current
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
                    },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.guide_footer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Outlined.Launch,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GuideItemCard(item: GuideItem) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(item.titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            // Paragraphs are separated by blank lines in the resource; render each as its own
            // Text so the guide reads like a proper manual rather than one dense block.
            stringResource(item.bodyRes).split("\n\n").forEach { paragraph ->
                if (paragraph.isNotBlank()) {
                    Text(
                        text = paragraph,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuideTopAppBar(navController: NavController) {
    TopAppBar(
        modifier = Modifier.brandGradient(),
        title = {
            Text(
                text = stringResource(R.string.drawer_how_to_use),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        navigationIcon = {
            IconButton(onClick = { navController.navigateUp() }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_navigate_back)
                )
            }
        }
    )
}
