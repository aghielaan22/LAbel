package com.aghielaan22.label.pet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aghielaan22.label.AppSettings
import com.aghielaan22.label.ChoiceSetting
import com.aghielaan22.label.LocalSongColors
import com.aghielaan22.label.MusicGlowAudio
import com.aghielaan22.label.MusicGlowFeed
import com.aghielaan22.label.PlayerController
import com.aghielaan22.label.SettingsGroup
import com.aghielaan22.label.SleepTimer
import com.aghielaan22.label.StudioController
import com.aghielaan22.label.StudioMember
import com.aghielaan22.label.SwitchRow
import com.aghielaan22.label.glassPanel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private enum class PetSubTab(val label: String) {
    HOME("Home"),
    SHOP("Shop"),
    STATS("Stats"),
    SETTINGS("Settings")
}

@Composable
fun PetScreen(isVisible: Boolean = true) {
    val state = ListenPetStore.state
    val isPlaying = PlayerController.isPlaying
    val sleepActive = SleepTimer.isActive
    val songColors = LocalSongColors.current
    val albumAccent = if (state.settings.albumArtColors) songColors?.accent else null
    val systemAnim = rememberSystemAnimationsEnabled()
    val batterySaver = AppSettings.batterySaver
    val canAnimate = !batterySaver && state.settings.animationsEnabled && systemAnim
    val beatEnabled = isVisible && isPlaying && state.settings.beatReactive && canAnimate

    // Exclusive MusicGlowAudio subscription while Pet tab is visible & playing
    val glowFeed = remember { MusicGlowFeed() }
    DisposableEffect(beatEnabled) {
        if (beatEnabled) {
            MusicGlowAudio.subscribe(glowFeed)
        }
        onDispose {
            MusicGlowAudio.unsubscribe(glowFeed)
        }
    }
    val rawBeat by glowFeed.level.collectAsState()
    val beatLevel = if (beatEnabled) rawBeat else 0f

    LaunchedEffect(Unit) {
        ListenPetStore.refreshToday()
    }

    var activeTab by remember { mutableStateOf(PetSubTab.HOME) }
    var shopCategory by remember { mutableStateOf(ShopCategory.ACCESSORY) }
    var previewAccessory by remember { mutableStateOf<PetAccessory?>(null) }
    var previewScene by remember { mutableStateOf<PetScene?>(null) }
    var previewColor by remember { mutableStateOf<PetColorMode?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSpeciesDialog by remember { mutableStateOf(false) }

    val mood = ListenPetEngine.moodFor(state, sleepActive, isPlaying)
    val banner = ListenPetStore.lastBannerMessage
    LaunchedEffect(ListenPetStore.bannerVersion) {
        if (ListenPetStore.lastBannerMessage != null) {
            delay(2_600L)
            ListenPetStore.clearBanner()
        }
    }

    if (!state.onboarded) {
        SpeciesOnboardingDialog(
            current = state.species,
            initialName = state.name,
            onConfirm = { chosenSpecies, chosenName ->
                ListenPetStore.renamePet(chosenName)
                ListenPetStore.selectSpecies(chosenSpecies, markOnboarded = true)
            }
        )
    }

    if (showRenameDialog) {
        RenamePetDialog(
            currentName = state.name,
            onDismiss = { showRenameDialog = false },
            onSave = { newName ->
                ListenPetStore.renamePet(newName)
                showRenameDialog = false
            }
        )
    }

    if (showSpeciesDialog) {
        SpeciesPickerDialog(
            current = state.species,
            onDismiss = { showSpeciesDialog = false },
            onSelect = { species ->
                ListenPetStore.selectSpecies(species, markOnboarded = true)
                showSpeciesDialog = false
            }
        )
    }

    val shownAccessory = if (activeTab == PetSubTab.SHOP && previewAccessory != null) previewAccessory!! else state.equippedAccessory
    val shownScene = if (activeTab == PetSubTab.SHOP && previewScene != null) previewScene!! else state.equippedScene
    val shownColor = if (activeTab == PetSubTab.SHOP && previewColor != null) previewColor!! else state.colorMode

    val xpNeeded = ListenPetEngine.xpForNextLevel(state.level).coerceAtLeast(1)
    val xpFraction = (state.xp.toFloat() / xpNeeded.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Coin/Streak badges
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = state.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename pet",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill(
                        icon = Icons.Default.LocalFireDepartment,
                        label = "${state.currentStreak}d",
                        tint = Color(0xFFFF8A65.toInt())
                    )
                    StatPill(
                        icon = Icons.Default.MonetizationOn,
                        label = "${state.coins}",
                        tint = Color(0xFFFFD54F.toInt())
                    )
                }
            }
        }

        // Hero Canvas Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassPanel(RoundedCornerShape(28.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    ListenPetCanvas(
                        species = state.species,
                        mood = mood,
                        stage = state.highestStage,
                        colorMode = shownColor,
                        accessory = shownAccessory,
                        scene = shownScene,
                        albumAccent = albumAccent,
                        beatLevel = beatLevel,
                        animate = canAnimate,
                        isPlaying = isPlaying,
                        modifier = Modifier.fillMaxSize(),
                        onGesture = { gesture -> ListenPetStore.interactGesture(gesture) }
                    )

                    // Top-left stage & mood badge
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (mood == PetMood.ASLEEP) Icons.Default.Hotel else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${state.highestStage.title} · ${mood.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }

                    // Top-right live beat / sleep badge
                    if (beatEnabled || (state.settings.sleepNapEnabled && sleepActive)) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (sleepActive) Icons.Default.Hotel else Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = albumAccent ?: Color(0xFF4FC3F7.toInt()),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (sleepActive) "Sleep Nap" else "Live Beat",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    // Try-on badge when previewing in Shop
                    if (activeTab == PetSubTab.SHOP && (previewAccessory != null || previewScene != null || previewColor != null)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = "Try-on Preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Reaction toast line
                AnimatedVisibility(visible = banner != null) {
                    banner?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Speech bubble (contextual + instant gesture reaction)
                val nowSongTitle = PlayerController.currentSong?.title
                val bubbleLine = banner ?: when {
                    mood == PetMood.ASLEEP -> "*zzz* Sweet dreams... sleep timer is running."
                    isPlaying && !nowSongTitle.isNullOrBlank() -> "Vibing to $nowSongTitle!"
                    ListenPetStore.canClaimDailyTreat() -> "Psst — tap Daily Treat below for a snack!"
                    state.species == PetSpecies.DOG -> "Tap, double-tap, hold to cuddle, or rub my belly!"
                    else -> "${state.species.tagline}. Try rubbing or double-tapping!"
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bubbleLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (banner != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (banner != null) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                // Level & XP Progress
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Level ${state.level}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${state.xp} / $xpNeeded XP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { xpFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Studio Jam Crew (Phase 2 — visible only when in an active Studio room)
        if (StudioController.active) {
            val friends = StudioController.members.filter { it.id != StudioController.myMemberId }
            item {
                StudioJamCrewCard(
                    friends = friends,
                    onWave = { member ->
                        StudioController.sendPetWave(member.id)
                    }
                )
            }
        }

        // Sub-navigation chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PetSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = {
                            activeTab = tab
                            if (tab != PetSubTab.SHOP) {
                                previewAccessory = null
                                previewScene = null
                                previewColor = null
                            }
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }

        when (activeTab) {
            PetSubTab.HOME -> {
                // Quick Daily Metrics
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickStatCard(
                            label = "Tracks Today",
                            value = "${state.dailyListens}",
                            modifier = Modifier.weight(1f)
                        )
                        QuickStatCard(
                            label = "Minutes",
                            value = "${state.dailyListenMinutesAwarded}",
                            modifier = Modifier.weight(1f)
                        )
                        QuickStatCard(
                            label = "Mood",
                            value = "${state.moodScore}%",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Daily Treat Bowl (1 free snack per day)
                item {
                    val treatReady = ListenPetStore.canClaimDailyTreat()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily Treat Bowl",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (treatReady) "Free daily snack: +15 mood, +10 coins, +20 XP" else "Already fed today — come back tomorrow!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = { ListenPetStore.feedDailyTreat() },
                            enabled = treatReady,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(if (treatReady) "Feed" else "Fed")
                        }
                    }
                }

                // Daily Quests
                item {
                    Text(
                        text = "Daily Music Quests",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }
                items(state.quests, key = { it.id }) { quest ->
                    QuestCard(
                        quest = quest,
                        onClaim = { ListenPetStore.claimQuest(quest.id) }
                    )
                }

                item {
                    Text(
                        text = "Tap head/belly/feet, double-tap for a happy jump, hold to cuddle, or rub horizontally! Full listens count automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            }

            PetSubTab.SHOP -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShopCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = shopCategory == cat,
                                onClick = { shopCategory = cat },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                }

                val filtered = ListenPetCatalog.items.filter { it.category == shopCategory }
                items(filtered, key = { it.id }) { item ->
                    val owned = item.id in state.ownedItems
                    val equipped = when (item.category) {
                        ShopCategory.ACCESSORY -> state.equippedAccessory == item.accessory
                        ShopCategory.SCENE -> state.equippedScene == item.scene
                        ShopCategory.COLOR -> state.colorMode == item.colorMode
                    }
                    ShopItemCard(
                        item = item,
                        owned = owned,
                        equipped = equipped,
                        canAfford = state.coins >= item.cost,
                        onPreview = {
                            previewAccessory = item.accessory
                            previewScene = item.scene
                            previewColor = item.colorMode
                        },
                        onAction = {
                            if (owned) ListenPetStore.equipItem(item.id)
                            else ListenPetStore.buyItem(item.id)
                            previewAccessory = null
                            previewScene = null
                            previewColor = null
                        }
                    )
                }
            }

            PetSubTab.STATS -> {
                item {
                    SevenDayChartCard(history = state.history)
                }
                item {
                    EvolutionRoadmapCard(
                        currentStage = state.highestStage,
                        totalListens = state.totalListens,
                        bestStreak = state.bestStreak
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickStatCard("Total Listens", "${state.totalListens}", Modifier.weight(1f))
                        QuickStatCard("Hours Played", "${state.totalListenMs / 3_600_000L}h ${(state.totalListenMs % 3_600_000L) / 60_000L}m", Modifier.weight(1f))
                        QuickStatCard("Best Streak", "${state.bestStreak}d", Modifier.weight(1f))
                    }
                }
            }

            PetSubTab.SETTINGS -> {
                item {
                    SettingsGroup(title = "Companion") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSpeciesDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Species", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${state.species.displayName} — ${state.species.tagline}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("Change", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                        ChoiceSetting(
                            title = "Color Palette",
                            description = "Choose a palette or match the current song's album art.",
                            options = PetColorMode.entries
                                .filter { ListenPetCatalog.itemForColor(it)?.id in state.ownedItems }
                                .map { it to it.label },
                            selected = state.colorMode,
                            onSelect = { mode ->
                                ListenPetCatalog.itemForColor(mode)?.let { ListenPetStore.equipItem(it.id) }
                            }
                        )
                    }
                }
                item {
                    SettingsGroup(title = "Music Reactivity") {
                        SwitchRow(
                            title = "Beat Reactivity",
                            description = if (batterySaver) "Paused while Battery Saver is on." else "Bounce gently to live audio energy while Pet tab is open.",
                            checked = state.settings.beatReactive,
                            enabled = !batterySaver,
                            onCheckedChange = {
                                ListenPetStore.updateSettings(state.settings.copy(beatReactive = it))
                            }
                        )
                        SwitchRow(
                            title = "Album Art Tinting",
                            description = "Use the current song's palette in Album Art mode and music scenes.",
                            checked = state.settings.albumArtColors,
                            onCheckedChange = {
                                ListenPetStore.updateSettings(state.settings.copy(albumArtColors = it))
                            }
                        )
                        SwitchRow(
                            title = "Sleep Timer Nap",
                            description = "Automatically nap with Zzzs while a sleep timer is running.",
                            checked = state.settings.sleepNapEnabled,
                            onCheckedChange = {
                                ListenPetStore.updateSettings(state.settings.copy(sleepNapEnabled = it))
                            }
                        )
                        SwitchRow(
                            title = "Idle Animations",
                            description = if (!systemAnim) "Disabled by system Remove Animations." else "Turn off for a static sprite.",
                            checked = state.settings.animationsEnabled,
                            enabled = !batterySaver && systemAnim,
                            onCheckedChange = {
                                ListenPetStore.updateSettings(state.settings.copy(animationsEnabled = it))
                            }
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun StatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color
) {
    Row(
        modifier = Modifier
            .glassPanel(RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuickStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .glassPanel(RoundedCornerShape(20.dp))
            .padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuestCard(
    quest: PetQuest,
    onClaim: () -> Unit
) {
    val progress = (quest.progress.toFloat() / quest.target.coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = quest.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    text = "${quest.progress} / ${quest.target} · +${quest.rewardCoins} coins, +${quest.rewardXp} XP",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when {
                quest.claimed -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Claimed",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                quest.isComplete -> {
                    Button(onClick = onClaim, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                        Text("Claim")
                    }
                }
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun ShopItemCard(
    item: PetShopItem,
    owned: Boolean,
    equipped: Boolean,
    canAfford: Boolean,
    onPreview: () -> Unit,
    onAction: () -> Unit
) {
    val rarityColor = when (item.rarity) {
        ItemRarity.COMMON -> Color(0xFF90A4AE.toInt())
        ItemRarity.RARE -> Color(0xFF4FC3F7.toInt())
        ItemRarity.EPIC -> Color(0xFFBA68C8.toInt())
        ItemRarity.LEGENDARY -> Color(0xFFFFD54F.toInt())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(RoundedCornerShape(20.dp))
            .clickable { onPreview() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = item.rarity.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = rarityColor
                )
            }
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        when {
            equipped -> OutlinedButton(onClick = {}, enabled = false, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text("Equipped")
            }
            owned -> OutlinedButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text("Equip")
            }
            else -> Button(
                onClick = onAction,
                enabled = canAfford,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("${item.cost}")
            }
        }
    }
}

@Composable
private fun SevenDayChartCard(history: List<PetDaySummary>) {
    val today = LocalDate.now()
    val days = (6 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        val key = date.toString()
        val label = date.format(DateTimeFormatter.ofPattern("E")).take(2)
        val listens = history.firstOrNull { it.dayKey == key }?.listens ?: 0
        label to listens
    }
    val maxVal = days.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Last 7 Days · Counted Listens", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val slot = size.width / days.size
            val barW = slot * 0.48f
            days.forEachIndexed { idx, (_, value) ->
                val x = idx * slot + (slot - barW) / 2f
                drawRect(color = trackColor, topLeft = Offset(x, 0f), size = Size(barW, size.height))
                val frac = value.toFloat() / maxVal.toFloat()
                val bh = (size.height * frac).coerceAtLeast(if (value > 0) 6f else 0f)
                drawRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - bh),
                    size = Size(barW, bh)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            days.forEach { (label, count) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$count", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EvolutionRoadmapCard(
    currentStage: EvolutionStage,
    totalListens: Int,
    bestStreak: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFFFD54F.toInt()), modifier = Modifier.size(18.dp))
            Text("Evolution Path", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        EvolutionStage.entries.forEach { stage ->
            val unlocked = stage.ordinal <= currentStage.ordinal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (unlocked) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .border(1.dp, if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stage.crestLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unlocked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        stage.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (stage == currentStage) FontWeight.Bold else FontWeight.Normal
                    )
                }
                Text(
                    if (unlocked) "Unlocked" else "${stage.minListens} listens · ${stage.minStreak}d streak",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = "Progress: $totalListens listens · $bestStreak-day best streak. Stages never regress.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RenamePetDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name your companion") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 20) text = it },
                singleLine = true,
                label = { Text("Pet name") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = text.trim().isNotEmpty()) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SpeciesPickerDialog(
    current: PetSpecies,
    onDismiss: () -> Unit,
    onSelect: (PetSpecies) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Species") },
        text = {
            LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(PetSpecies.entries) { species ->
                    val selected = species == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { onSelect(species) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(species.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(species.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun SpeciesOnboardingDialog(
    current: PetSpecies,
    initialName: String,
    onConfirm: (PetSpecies, String) -> Unit
) {
    var selected by remember { mutableStateOf(current) }
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Meet your LAbel Companion") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Pick a pixel buddy to vibe with your playlists. It grows as you listen—no penalties for taking a break.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    singleLine = true,
                    label = { Text("Name") }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PetSpecies.entries.forEach { sp ->
                        FilterChip(
                            selected = selected == sp,
                            onClick = { selected = sp },
                            label = { Text(sp.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selected, name.ifBlank { "Melo" }) }) {
                Text("Start Vibing")
            }
        }
    )
}

@Composable
private fun StudioJamCrewCard(
    friends: List<StudioMember>,
    onWave: (StudioMember) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(RoundedCornerShape(24.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Studio Jam Crew",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Co-listening +Bonus",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (friends.isEmpty()) {
            Text(
                text = "Invite a friend to your Studio to see their companion jam alongside yours.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                friends.forEach { member ->
                    val badge = member.pet
                    Column(
                        modifier = Modifier
                            .width(104.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (badge != null) {
                            ListenPetCanvas(
                                species = badge.species,
                                mood = badge.mood,
                                stage = badge.stage,
                                colorMode = badge.colorMode,
                                accessory = badge.accessory,
                                scene = PetScene.DEFAULT,
                                albumAccent = null,
                                beatLevel = 0f,
                                animate = false,
                                isPlaying = false,
                                modifier = Modifier.size(64.dp)
                            )
                            Text(
                                text = badge.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, contentDescription = null)
                            }
                        }
                        Text(
                            text = member.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(
                            onClick = { onWave(member) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Wave", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
