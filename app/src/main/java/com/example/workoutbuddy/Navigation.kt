package com.example.workoutbuddy

import com.example.workoutbuddy.ui.util.LocalOpenHistory
import com.example.workoutbuddy.ui.screens.ExerciseHistoryPage
import com.example.workoutbuddy.ui.screens.StepsPage
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.HillsHeader
import com.example.workoutbuddy.ui.components.SystemBarIcons
import com.example.workoutbuddy.ui.screens.BodyScreen
import com.example.workoutbuddy.ui.screens.LogScreen
import com.example.workoutbuddy.ui.screens.OnboardingScreen
import com.example.workoutbuddy.ui.screens.ProfileScreen
import com.example.workoutbuddy.ui.screens.PlanScreen
import com.example.workoutbuddy.ui.screens.WorkoutPage
import com.example.workoutbuddy.ui.screens.WorkoutScreen
import com.example.workoutbuddy.ui.screens.FinishedWorkout
import com.example.workoutbuddy.ui.screens.WorkoutTabTheme
import com.example.workoutbuddy.ui.screens.workoutPage
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

enum class WorkoutTab {
    WORKOUT, BODY, LOG, PROFILE
}

private data class NavItem(val tab: WorkoutTab, val label: String, val icon: ImageVector)

private val NavItems = listOf(
    NavItem(WorkoutTab.WORKOUT, "Workout", Icons.Default.FitnessCenter),
    NavItem(WorkoutTab.BODY, "Body", Icons.Default.MonitorHeart),
    NavItem(WorkoutTab.LOG, "Log", Icons.Default.DateRange),
    NavItem(WorkoutTab.PROFILE, "Profile", Icons.Default.Person)
)

@Composable
private fun NavButton(item: NavItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = if (selected) Warm.colors.ink else Warm.colors.muted
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(item.icon, contentDescription = null, tint = color, modifier = Modifier.size(25.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun LoadingScreen() {
    SystemBarIcons(onHeader = true)
    Column(Modifier.fillMaxSize().background(Warm.colors.page)) {
        HillsHeader(Modifier.fillMaxHeight(0.62f)) {
            Spacer(Modifier.weight(1f))
            Text("WorkoutBuddy", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun MainNavigation(viewModel: WorkoutViewModel) {
    val profileState by viewModel.userProfile.collectAsState()
    val isProfileLoaded by viewModel.isProfileLoaded.collectAsState()

    if (!isProfileLoaded) {
        LoadingScreen()
    } else if (profileState == null) {
        SystemBarIcons(onHeader = true)
        OnboardingScreen(viewModel = viewModel)
    } else {
        var currentTab by rememberSaveable { mutableStateOf(WorkoutTab.WORKOUT) }
        val isWorkoutStarted by viewModel.isWorkoutStarted.collectAsState()
        val isTimerPaused by viewModel.isTimerPaused.collectAsState()
        // Focused mode: hide the nav bar while the workout timer is actively running.
        val showBottomBar = !(isWorkoutStarted && !isTimerPaused)

        // Safety net: never leave the user stranded on another tab with the nav hidden.
        LaunchedEffect(showBottomBar) {
            if (!showBottomBar && currentTab != WorkoutTab.WORKOUT) {
                currentTab = WorkoutTab.WORKOUT
            }
        }

        val configuration = androidx.compose.ui.platform.LocalConfiguration.current
        val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

        val activeWorkout by viewModel.activeWorkout.collectAsState()
        val onWorkoutTab = currentTab == WorkoutTab.WORKOUT
        val planState by viewModel.planState.collectAsState()
        val isWorkoutOpen by viewModel.isWorkoutOpen.collectAsState()
        val isStartingPlan by viewModel.isStartingPlan.collectAsState()
        val moreAfterWorkoutId by viewModel.moreAfterWorkoutId.collectAsState()
        val page = workoutPage(planState, isWorkoutStarted, isWorkoutOpen, isStartingPlan, moreAfterWorkoutId)
        val tabContent: @Composable () -> Unit = {

            // Both orientations share one layout, with the screen in the same place. Separate layouts would
            // each keep their own saved state, so rotating would close the open exercise or dialog.
            SystemBarIcons(onHeader = onWorkoutTab)
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Warm.colors.page,
                contentColor = Warm.colors.ink,
                // Headers run up behind the status bar, so the screens take care of that side.
                contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                bottomBar = {
                    if (!isLandscape) {
                        AnimatedVisibility(
                            visible = showBottomBar,
                            enter = expandVertically(expandFrom = Alignment.Top),
                            exit = shrinkVertically(shrinkTowards = Alignment.Top)
                        ) {
                            Column(Modifier.background(Warm.colors.page).navigationBarsPadding()) {
                                HorizontalDivider(color = Warm.colors.line)
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    NavItems.forEach { item ->
                                        NavButton(item, currentTab == item.tab, { currentTab = item.tab }, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isLandscape) {
                        AnimatedVisibility(
                            visible = showBottomBar,
                            enter = expandHorizontally(),
                            exit = shrinkHorizontally()
                        ) {
                            Row {
                                Column(
                                    modifier = Modifier
                                        .width(80.dp)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                        .statusBarsPadding(),
                                    verticalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    NavItems.forEach { item ->
                                        NavButton(item, currentTab == item.tab, { currentTab = item.tab }, Modifier.fillMaxWidth())
                                    }
                                }
                                VerticalDivider(color = Warm.colors.line)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(if (onWorkoutTab) Modifier else Modifier.statusBarsPadding())
                    ) {
                        when (currentTab) {
                            WorkoutTab.WORKOUT ->
                                if (page == WorkoutPage.WORKOUT) WorkoutScreen(viewModel = viewModel)
                                else PlanScreen(viewModel = viewModel, page = page)
                            WorkoutTab.BODY -> BodyScreen(viewModel = viewModel)
                            WorkoutTab.LOG -> LogScreen(viewModel = viewModel)
                            WorkoutTab.PROFILE -> ProfileScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
        var historyOf by rememberSaveable { mutableStateOf<Int?>(null) }
        CompositionLocalProvider(LocalOpenHistory provides { historyOf = it }) {
        // Workout screens take on the colour of their workout, the other tabs stay neutral.
        if (onWorkoutTab) {
            WorkoutTabTheme(page, WorkoutType.from(activeWorkout?.category), WorkoutType.from(planState?.today?.workout?.category), tabContent)
        } else {
            WorkoutBuddyTheme(isDark = Warm.colors.isDark, content = tabContent)
        }
        FinishedWorkout(viewModel)
        }
        val isStepsPageOpen by viewModel.isStepsPageOpen.collectAsState()
        if (isStepsPageOpen) StepsPage(viewModel) { viewModel.isStepsPageOpen.value = false }
        // Last, so that it ends up over the screen it was opened from.
        historyOf?.let { ExerciseHistoryPage(viewModel, it) { historyOf = null } }
    }
}
