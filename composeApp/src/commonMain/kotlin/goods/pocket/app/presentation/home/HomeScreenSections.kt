package goods.pocket.app.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import goods.pocket.app.domain.dashboard.ActivityRecord
import goods.pocket.app.domain.dashboard.HomeSummary
import goods.pocket.app.domain.event.Event
import goods.pocket.app.domain.event.EventType
import goods.pocket.app.presentation.designsystem.GoodsPocketBadgeTone
import goods.pocket.app.presentation.i18n.formatCurrency
import goods.pocket.app.presentation.i18n.localizedLabel
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.common_unknown
import goodspocket.composeapp.generated.resources.home_monthly_spend_basis
import goodspocket.composeapp.generated.resources.home_monthly_spend_change
import goodspocket.composeapp.generated.resources.home_monthly_spend_title
import goodspocket.composeapp.generated.resources.home_no_recent_activity
import goodspocket.composeapp.generated.resources.home_no_upcoming_events
import goodspocket.composeapp.generated.resources.home_recent_goods_title
import goodspocket.composeapp.generated.resources.home_schedule_date
import goodspocket.composeapp.generated.resources.home_upcoming_schedule_title
import goodspocket.composeapp.generated.resources.home_view_all
import goodspocket.composeapp.generated.resources.mascot_collection
import goodspocket.composeapp.generated.resources.mascot_events
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun HomeRecentGoodsCarousel(
    activities: List<ActivityRecord>,
    onEntryClick: (ActivityRecord) -> Unit,
    onViewAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeSectionHeader(
            title = tr(Res.string.home_recent_goods_title),
            onViewAll = onViewAll,
        )
        if (activities.isEmpty()) {
            EmptyStateLine(text = tr(Res.string.home_no_recent_activity), onClick = onViewAll)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    items = activities.take(8),
                    key = ActivityRecord::id,
                ) { activity ->
                    val model = activity.toRecentGoodsCardModel()
                    HomeRecentGoodsCard(
                        model = model,
                        onClick = { onEntryClick(activity) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeRecentGoodsCard(model: RecentGoodsCardModel, onClick: () -> Unit) {
    val cardHeight = if (LocalDensity.current.fontScale > 1f) {
        Modifier.heightIn(min = 140.dp)
    } else {
        Modifier.height(140.dp)
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .width(84.dp)
            .then(cardHeight),
        shape = RoundedCornerShape(8.dp),
        color = HomeCardSurface,
        contentColor = HomeInk,
        shadowElevation = HomeReferenceMetrics.RecentCardShadowElevation,
        border = BorderStroke(1.dp, HomeCardBorder),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeReferenceMetrics.RecentArtworkHeight)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
            ) {
                HomeRecentGoodsMediaPlaceholder(modifier = Modifier.fillMaxSize())
            }
            Column(
                modifier = Modifier.padding(
                    start = 8.dp,
                    top = 6.dp,
                    end = 8.dp,
                    bottom = 6.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = model.subtitle,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = HomeReferenceMetrics.RecentSeriesFontSize,
                        lineHeight = 11.sp,
                    ),
                    color = HomeMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = HomeReferenceMetrics.RecentTitleFontSize,
                        lineHeight = 13.sp,
                    ),
                    color = HomeInk,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun HomeMonthlySpendCard(dashboardSummary: HomeSummary, currentDate: String) {
    val isExpandedText = LocalDensity.current.fontScale > 1f
    val cardHeight = if (isExpandedText) {
        Modifier.heightIn(min = 102.dp)
    } else {
        Modifier.height(102.dp)
    }
    val month = homeMonth(currentDate)
    val changePercent = spendingChangePercent(
        current = dashboardSummary.monthlySpend,
        previous = dashboardSummary.previousMonthSpend,
    )
    val barFractions = dashboardSummary.monthlySpend?.let {
        spendingBarFractions(dashboardSummary.spendingBuckets)
    }
    HomeWhiteCard(
        modifier = cardHeight,
        contentPadding = 0.dp,
    ) {
        Box(
            modifier = (if (isExpandedText) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                .padding(start = 13.dp, end = 13.dp, top = 12.dp, bottom = 7.dp),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        bottom = if (isExpandedText) {
                            HomeReferenceMetrics.SpendingChartHeight + 12.dp
                        } else {
                            0.dp
                        },
                    ),
            ) {
                Text(
                    text = tr(Res.string.home_monthly_spend_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    ),
                    color = HomeInk,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(9.dp))
                Text(
                    text = month?.let {
                        tr(
                            Res.string.home_monthly_spend_basis,
                            it.year,
                            it.month,
                            it.month.toString().padStart(2, '0'),
                        )
                    }.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                    ),
                    color = HomeMuted,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatCurrency(
                        dashboardSummary.monthlySpend,
                        dashboardSummary.currencyCode,
                    ),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                    ),
                    color = HomeInk,
                    fontWeight = FontWeight.Bold,
                )
                if (changePercent != null) {
                    Spacer(Modifier.height(4.dp))
                    val signedPercent = if (changePercent >=
                        0
                    ) {
                        "+$changePercent%"
                    } else {
                        "$changePercent%"
                    }
                    val changeText = tr(Res.string.home_monthly_spend_change, signedPercent)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = changeText.substringBeforeLast(" "),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            ),
                            color = HomeMuted,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = changeText.substringAfterLast(" "),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            ),
                            color = HomeOrange,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (barFractions != null) {
                HomeSpendingBars(
                    fractions = barFractions,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 13.dp, bottom = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun HomeUpcomingScheduleCard(
    events: List<Event>,
    currentDate: String,
    onCardClick: () -> Unit,
    onEventClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeSectionHeader(
            title = tr(Res.string.home_upcoming_schedule_title),
            onViewAll = onCardClick,
        )
        HomeWhiteCard(
            contentPadding = 0.dp,
        ) {
            if (events.isEmpty()) {
                HomeEmptyStateContent(
                    text = tr(Res.string.home_no_upcoming_events),
                    illustration = Res.drawable.mascot_events,
                    onClick = onCardClick,
                )
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                ) {
                    events.take(2).forEachIndexed { index, event ->
                        HomeScheduleRow(
                            row = event.toHomeScheduleRowModel(index, currentDate),
                            onClick = { onEventClick(event.id) },
                        )
                        if (index == 0 && events.size > 1) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(HomeCardBorder),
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
private fun HomeScheduleRow(row: HomeScheduleRowModel, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeScheduleMediaPlaceholder(
            modifier = Modifier
                .size(HomeReferenceMetrics.ScheduleThumbnailSize)
                .clip(RoundedCornerShape(10.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HomeScheduleBadge(text = row.badge, tone = row.tone)
                Text(
                    text = row.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    ),
                    color = HomeInk,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = row.dateLabel,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                ),
                color = HomeMuted,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (row.tone == GoodsPocketBadgeTone.Event) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
        ) {
            Text(
                text = row.dDay,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                ),
                color = if (row.tone == GoodsPocketBadgeTone.Event) HomePurple else HomeOrange,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HomeScheduleBadge(text: String, tone: GoodsPocketBadgeTone) {
    val isEventTone = tone == GoodsPocketBadgeTone.Event
    Surface(
        shape = CircleShape,
        color = if (isEventTone) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 11.sp,
            ),
            color = if (isEventTone) HomePurple else HomeOrange,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun HomeSectionHeader(title: String, onViewAll: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HomeReferenceMetrics.SectionHeaderHeight)
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = HomeReferenceMetrics.SectionHeaderFontSize,
                lineHeight = 17.sp,
            ),
            color = HomeInk,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier.clickable(onClick = onViewAll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tr(Res.string.home_view_all),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                ),
                color = HomeMuted,
                fontWeight = FontWeight.Medium,
            )
            HomeViewAllChevron(modifier = Modifier.size(width = 5.dp, height = 9.dp))
        }
    }
}

private data class RecentGoodsCardModel(val id: String, val title: String, val subtitle: String)

private data class HomeScheduleRowModel(
    val badge: String,
    val title: String,
    val dateLabel: String,
    val dDay: String,
    val tone: GoodsPocketBadgeTone,
)

@Composable
private fun ActivityRecord.toRecentGoodsCardModel(): RecentGoodsCardModel = RecentGoodsCardModel(
    id = id,
    title = title,
    subtitle = seriesName?.takeIf { it.isNotBlank() } ?: tr(Res.string.common_unknown),
)

@Composable
private fun Event.toHomeScheduleRowModel(index: Int, currentDate: String): HomeScheduleRowModel {
    val tone = if (eventType == EventType.OFFLINE_EVENT || index == 0) {
        GoodsPocketBadgeTone.Event
    } else {
        GoodsPocketBadgeTone.Reserved
    }
    return HomeScheduleRowModel(
        badge = eventType.localizedLabel(),
        title = title,
        dateLabel = targetDate.toHomeDateLabel(),
        dDay = dDayLabel(today = currentDate, targetDate = targetDate).orEmpty(),
        tone = tone,
    )
}

@Composable
private fun String.toHomeDateLabel(): String {
    val parts = split("-", ".", "/")
    val month = parts.getOrNull(1)?.toIntOrNull()
    val day = parts.getOrNull(2)?.toIntOrNull()
    return if (month != null && day != null) tr(Res.string.home_schedule_date, month, day) else this
}

@Composable
private fun EmptyStateLine(text: String, onClick: () -> Unit) {
    HomeWhiteCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = 0.dp,
    ) {
        HomeEmptyStateContent(text = text, onClick = onClick)
    }
}

@Composable
private fun HomeEmptyStateContent(
    text: String,
    onClick: () -> Unit,
    illustration: DrawableResource = Res.drawable.mascot_collection,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painter = painterResource(illustration),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = HomeMuted,
        )
    }
}
