package ru.tvoystart.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import ru.tvoystart.AppState
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import ru.tvoystart.monetization.AdBanner

import ru.tvoystart.model.AppRole
import ru.tvoystart.ui.screens.AthleteDashboard
import ru.tvoystart.ui.screens.AthleteForm
import ru.tvoystart.ui.screens.AthleteFormMode
import ru.tvoystart.ui.screens.CoachForm
import ru.tvoystart.ui.screens.CoachGroup
import ru.tvoystart.ui.screens.CoachQueue
import ru.tvoystart.ui.screens.CompetitionDetail
import ru.tvoystart.ui.screens.CompetitionForm
import ru.tvoystart.ui.screens.PastCompetitions
import ru.tvoystart.ui.screens.UpcomingCompetitions
import ru.tvoystart.ui.screens.DisciplineScreen
import ru.tvoystart.ui.screens.EntryScreen
import ru.tvoystart.ui.screens.TeamScreen
import ru.tvoystart.ui.screens.ResultForm
import ru.tvoystart.ui.screens.ResultsScreen
import ru.tvoystart.ui.screens.RoleSelect
import ru.tvoystart.ui.screens.Settings

sealed interface Route {
    data class EditAthlete(val mode: AthleteFormMode, val athleteId: String? = null) : Route
    data object EditCoach : Route
    data class Dashboard(val athleteId: String) : Route
    data class Discipline(val athleteId: String, val discipline: String) : Route
    data class Results(val athleteId: String) : Route
    data class ResultEdit(val athleteId: String, val resultId: String? = null, val discipline: String? = null) : Route
    data class CompEdit(val id: String?) : Route
    data class CompDetail(val id: String) : Route
    data class EntryEdit(val compId: String, val entryId: String) : Route
    data class TeamEdit(val compId: String, val discipline: String, val entryId: String?) : Route
}

class Nav {
    val stack = mutableStateListOf<Route>()
    fun go(r: Route) { stack += r }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
}

val LocalNav = staticCompositionLocalOf { Nav() }
val LocalApp = staticCompositionLocalOf<AppState> { error("AppState") }

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val st = remember { AppState.get(context) }
    val nav = remember { Nav() }
    CompositionLocalProvider(LocalApp provides st, LocalNav provides nav) {
        AppTheme {
            val data = st.data
            when {
                data.role == null -> RoleSelect()
                !st.onboarded -> if (data.role == AppRole.ATHLETE) AthleteForm(AthleteFormMode.ONBOARDING, null) else CoachForm(onboarding = true)
                else -> {
                    BackHandler(enabled = nav.stack.isNotEmpty()) { nav.back() }
                    when (val r = nav.stack.lastOrNull()) {
                        null -> Home()
                        is Route.EditAthlete -> AthleteForm(r.mode, r.athleteId)
                        Route.EditCoach -> CoachForm(onboarding = false)
                        is Route.Dashboard -> AthleteDashboard(r.athleteId, standalone = true)
                        is Route.Discipline -> DisciplineScreen(r.athleteId, r.discipline)
                        is Route.Results -> ResultsScreen(r.athleteId, standalone = true)
                        is Route.ResultEdit -> ResultForm(r.athleteId, r.resultId, r.discipline)
                        is Route.CompEdit -> CompetitionForm(r.id)
                        is Route.CompDetail -> CompetitionDetail(r.id)
                        is Route.EntryEdit -> EntryScreen(r.compId, r.entryId)
                        is Route.TeamEdit -> TeamScreen(r.compId, r.discipline, r.entryId)
                    }
                    LaunchedEffect(Unit) { st.maybeAskRate(afterAchievement = false) }
                    if (st.askRate && nav.stack.isEmpty()) RateDialog { st.rateAnswered() }
                }
            }
        }
    }
}

@Composable
private fun Home() {
    val st = LocalApp.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val coach = st.isCoach
    val labels = if (coach) listOf("Группа", "Предстоящие", "Прошедшие", "Проверка", "Профиль") else listOf("Квалификация", "Результаты", "Профиль")
    val icons = if (coach) listOf("👥", "📅", "🗂", "✔", "👤") else listOf("🏅", "🏊", "👤")
    Scaffold(
        containerColor = C.Bg,
        bottomBar = {
          Column {
            // Баннер — на основных вкладках, кроме «Профиля»; не на экранах ввода данных.
            if (st.showAds && tab != labels.lastIndex) {
                LaunchedEffect(Unit) { st.initAds() }
                AdBanner(st.noAdsPrice.takeIf { st.canBuy }) { tab = labels.lastIndex }
            }
            NavigationBar(containerColor = androidx.compose.ui.graphics.Color.White) {
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = C.Sky.copy(alpha = .18f)),
                        icon = {
                            val n = when {
                                coach && i == 3 -> st.pendingCount
                                coach && i == 1 -> st.data.competitions.count { !it.finished() }
                                else -> 0
                            }
                            BadgedBox(badge = { if (n > 0) Badge { Text("$n") } }) { Text(icons[i]) }
                        },
                        label = { Text(label, fontSize = if (coach) 11.sp else 12.sp, maxLines = 1, softWrap = false) },
                    )
                }
            }
          }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            val me = st.data.me
            when {
                coach && tab == 0 -> CoachGroup()
                coach && tab == 1 -> UpcomingCompetitions()
                coach && tab == 2 -> PastCompetitions()
                coach && tab == 3 -> CoachQueue()
                !coach && tab == 0 && me != null -> AthleteDashboard(me.id, standalone = false)
                !coach && tab == 1 && me != null -> ResultsScreen(me.id, standalone = false)
                else -> Settings()
            }
        }
    }
}
