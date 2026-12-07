package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.feeds.LiveFeedsSnapshot
import com.example.data.model.CalendarEvent
import com.example.data.model.DateUtils
import com.example.data.model.GradingScale
import com.example.data.model.Subject
import com.example.data.model.UiState
import com.example.data.weather.WeatherMood
import com.example.data.weather.WeatherSnapshot
import com.example.domain.GradeCalculator
import com.example.domain.SubjectSummary
import com.example.ui.components.FeedTab
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.subjectPaletteFor
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun CompactWeatherStrip(
    weatherState: UiState<WeatherSnapshot>,
    useFahrenheit: Boolean,
    onRefresh: () -> Unit,
    onPickCity: () -> Unit,
    onUseGps: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    val gradientColors = when ((weatherState as? UiState.Success)?.data?.mood) {
        WeatherMood.CLEAR -> listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
        )
        WeatherMood.RAIN, WeatherMood.STORM -> listOf(
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
            MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        else -> listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = weatherState is UiState.Success) { expanded = !expanded }
            .testTag("weather_card"),
        shape = RoundedCornerShape(22.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            when (weatherState) {
                is UiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Fetching live weather…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                is UiState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Weather unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRefresh) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
                is UiState.Success -> {
                    val w = weatherState.data
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = weatherMoodIcon(w.mood),
                                    contentDescription = w.conditionLabel,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp),
                                )
                                Text(
                                    text = w.displayTemp(w.currentTempC, useFahrenheit),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onPickCity() }
                                        .testTag("weather_city_chip"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocationOn,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = w.cityName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${w.displayTemp(w.highTempC, useFahrenheit)}/${w.displayTemp(w.lowTempC, useFahrenheit)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (expanded) "Collapse forecast" else "Expand forecast",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(start = 4.dp).size(20.dp),
                                )
                            }
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${w.conditionLabel} · ${w.precipChance}% rain · ${w.windKmh.toInt()} km/h",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                                    )
                                    Row {
                                        IconButton(
                                            onClick = onUseGps,
                                            modifier = Modifier.size(36.dp).testTag("weather_gps_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MyLocation,
                                                contentDescription = stringResource(R.string.cd_use_location),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = onRefresh,
                                            modifier = Modifier.size(36.dp).testTag("weather_refresh_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = stringResource(R.string.cd_refresh_weather),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                if (w.hourly.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(w.hourly) { pt ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(14.dp),
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = pt.hourLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Icon(
                                                        imageVector = weatherMoodIcon(pt.mood),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = w.displayTemp(pt.tempC, useFahrenheit),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFamily,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurface,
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
}

@Composable
internal fun SwipeableNewsNbaStrip(
    feedsState: LiveFeedsSnapshot,
    isLoading: Boolean,
    onOpenFeeds: (FeedTab) -> Unit,
    onRefreshFeeds: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(end = 28.dp),
            pageSpacing = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("news_nba_pager"),
        ) { page ->
            if (page == 0) {
                val topHeadline = feedsState.headlines.firstOrNull()
                val subtitle = when {
                    topHeadline != null -> topHeadline.title
                    isLoading -> "Loading top headline…"
                    feedsState.newsError != null -> "News offline · Tap to retry"
                    else -> "No headlines right now"
                }
                val meta = topHeadline?.let {
                    listOfNotNull(it.source, it.publishedLabel).joinToString(" · ")
                } ?: "Live RSS"

                MiniFeedTile(
                    tag = "news_mini_tile",
                    badgeLabel = "NEWS",
                    badgeIcon = Icons.Rounded.Newspaper,
                    badgeContainer = MaterialTheme.colorScheme.secondaryContainer,
                    badgeContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    headline = subtitle,
                    meta = meta,
                    onClick = {
                        if (topHeadline == null && feedsState.newsError != null) {
                            onRefreshFeeds()
                        } else {
                            onOpenFeeds(FeedTab.NEWS)
                        }
                    },
                )
            } else {
                val featuredGame = feedsState.nbaGames.firstOrNull { it.isLive }
                    ?: feedsState.nbaGames.firstOrNull()
                val headline = when {
                    featuredGame != null && (featuredGame.isLive || featuredGame.isFinal) ->
                        "${featuredGame.awayAbbr} ${featuredGame.awayScore} – ${featuredGame.homeScore} ${featuredGame.homeAbbr}"
                    featuredGame != null ->
                        "${featuredGame.awayAbbr} @ ${featuredGame.homeAbbr}"
                    isLoading -> "Loading NBA scoreboard…"
                    feedsState.nbaError != null -> "NBA offline · Tap to retry"
                    else -> "No NBA games scheduled today"
                }
                val meta = when {
                    featuredGame != null -> {
                        val extra = (feedsState.nbaGames.size - 1).coerceAtLeast(0)
                        val suffix = if (extra > 0) " · +$extra games" else ""
                        "${featuredGame.statusText}$suffix"
                    }
                    else -> "Live NBA"
                }

                MiniFeedTile(
                    tag = "nba_mini_tile",
                    badgeLabel = if (featuredGame?.isLive == true) "NBA · LIVE" else "NBA",
                    badgeIcon = Icons.Rounded.SportsBasketball,
                    badgeContainer = if (featuredGame?.isLive == true) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    badgeContent = if (featuredGame?.isLive == true) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    headline = headline,
                    meta = meta,
                    onClick = {
                        if (featuredGame == null && feedsState.nbaError != null) {
                            onRefreshFeeds()
                        } else {
                            onOpenFeeds(FeedTab.NBA)
                        }
                    },
                )
            }
        }

        // Subtle swipe indicator dots
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(2) { index ->
                val active = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(5.dp)
                        .width(if (active) 18.dp else 5.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                )
            }
        }
    }
}

@Composable
private fun MiniFeedTile(
    tag: String,
    badgeLabel: String,
    badgeIcon: ImageVector,
    badgeContainer: Color,
    badgeContent: Color,
    headline: String,
    meta: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .testTag(tag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = badgeContainer,
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = badgeContent,
                    modifier = Modifier.padding(8.dp).size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun CaloriesAndGradesComboBar(
    consumedCalories: Int,
    calorieGoal: Int,
    overallAverage: Double?,
    gradedSubjectsCount: Int,
    scale: GradingScale,
    onOpenCalories: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val safeGoal = calorieGoal.coerceAtLeast(500)
    val rawProgress = (consumedCalories.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(stiffness = 280f),
        label = "calories_progress",
    )
    val overGoal = consumedCalories > safeGoal

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Left compact tile: Kalorien (gegessen / Ziel)
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(112.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable { onOpenCalories() }
                .testTag("glance_calories_card"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "CALORIES",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (overGoal) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = nf.format(consumedCalories),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "/ ${nf.format(safeGoal)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape),
                    color = if (overGoal) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }

        // Right compact tile: Noten Avg.
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(112.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable { onOpenGrades() }
                .testTag("glance_grades_card"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "GRADES AVG.",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Text(
                    text = GradeCalculator.formatScore(overallAverage, scale).replace(" pts", ""),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                )
                Text(
                    text = if (gradedSubjectsCount > 0) {
                        "$gradedSubjectsCount subject(s) · ${scale.shortLabel}"
                    } else {
                        "No grades · ${scale.shortLabel}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun AcademicPulseCard(
    summaries: List<SubjectSummary>,
    upcomingExams: List<CalendarEvent>,
    scale: GradingScale,
    todayEpochDay: Long,
    onOpenGrades: () -> Unit,
    onScheduleStudyForSubject: (Subject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val graded = remember(summaries) {
        summaries.filter { it.weightedAverage != null }
    }
    val topHighest = remember(graded) {
        graded.sortedByDescending { it.normalizedQuality }.take(3)
    }
    val topLowest = remember(graded) {
        if (graded.size <= 1) emptyList()
        else graded.sortedBy { it.normalizedQuality }.take(3)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("academic_pulse_card"),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Academic pulse",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                TextButton(
                    onClick = onOpenGrades,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Grades")
                }
            }

            if (graded.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "No graded subjects yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Log grades to see your Top 3 highest and Top 3 lowest subjects here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // Top 3 highest
                PulseRankingGroup(
                    label = "TOP 3 HIGHEST",
                    icon = Icons.Rounded.ArrowUpward,
                    tint = MaterialTheme.colorScheme.primary,
                    items = topHighest,
                    scale = scale,
                    showStudyAction = false,
                    onScheduleStudy = onScheduleStudyForSubject,
                )

                if (topLowest.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    // Top 3 lowest
                    PulseRankingGroup(
                        label = "TOP 3 LOWEST",
                        icon = Icons.Rounded.ArrowDownward,
                        tint = MaterialTheme.colorScheme.tertiary,
                        items = topLowest,
                        scale = scale,
                        showStudyAction = true,
                        onScheduleStudy = onScheduleStudyForSubject,
                    )
                }
            }

            if (upcomingExams.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "UPCOMING EXAMS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    upcomingExams.take(2).forEach { exam ->
                        val daysLeft = exam.dateEpochDay - todayEpochDay
                        val badge = when (daysLeft) {
                            0L -> "Today"
                            1L -> "Tomorrow"
                            else -> "In ${daysLeft}d"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = exam.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = CircleShape,
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulseRankingGroup(
    label: String,
    icon: ImageVector,
    tint: Color,
    items: List<SubjectSummary>,
    scale: GradingScale,
    showStudyAction: Boolean,
    onScheduleStudy: (Subject) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
            )
        }
        items.forEach { summary ->
            val palette = subjectPaletteFor(summary.subject.colorIndex.toInt())
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
                Text(
                    text = summary.subject.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = GradeCalculator.formatScore(summary.weightedAverage, scale).replace(" pts", ""),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (showStudyAction && summary.belowTarget) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onScheduleStudy(summary.subject) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Schedule study for ${summary.subject.name}",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(5.dp).size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun weatherMoodIcon(mood: WeatherMood): ImageVector = when (mood) {
    WeatherMood.CLEAR -> Icons.Rounded.WbSunny
    WeatherMood.PARTLY_CLOUDY -> Icons.Rounded.WbCloudy
    WeatherMood.CLOUDY, WeatherMood.FOG -> Icons.Outlined.Cloud
    WeatherMood.RAIN -> Icons.Rounded.Umbrella
    WeatherMood.SNOW -> Icons.Rounded.AcUnit
    WeatherMood.STORM -> Icons.Rounded.Thunderstorm
}
