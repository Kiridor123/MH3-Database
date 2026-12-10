package com.mh4u.database.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.mh4u.database.data.Repo2
import com.mh4u.database.data.SearchHit
import com.mh4u.database.data.SearchKind
import com.mh4u.database.data.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class DrawerEntry(
    val route: String, val es: String, val en: String, val icon: String,
    /** Si no es null se dibuja este icono de Material en lugar del drawable [icon]. */
    val vector: ImageVector? = null,
)

// Monster Hunter Tri navigation drawer menu
private val entries = listOf(
    DrawerEntry("monsters", "Monstruos", "Monsters", "drawer_monsters"),
    DrawerEntry("weapons", "Armas", "Weapons", "drawer_weapons"),
    DrawerEntry("armor", "Sets de Armaduras", "Armor Sets", "drawer_armor"),
    DrawerEntry("quests", "Misiones", "Quests", "drawer_quests"),
    DrawerEntry("items", "Objetos", "Items", "drawer_items"),
    DrawerEntry("combining", "Combinaciones", "Combining", "drawer_combining"),
    DrawerEntry("locations", "Ubicaciones", "Locations", "drawer_locations"),
    DrawerEntry("decorations", "Adornos", "Decorations", "drawer_decorations"),
    DrawerEntry("skills", "Habilidades", "Skills", "drawer_skills"),
    DrawerEntry("asb", "Constructor de Sets", "Armor Set Builder", "drawer_asb"),
    DrawerEntry("wishlists", "Lista de Deseos", "Wishlists", "drawer_wishlists"),
)

private val rootRoutes = entries.map { it.route }.toSet() + setOf("options", "languages", "calc", "about")

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val ctx = LocalContext.current

    // Consulta automática de GitHub Releases al abrir la app (máximo cada 12 h y si está activada en Actualizaciones).
    LaunchedEffect(Unit) {
        if (Updater.shouldAutoCheck(ctx)) UpdateState.check(ctx)
    }

    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val back: () -> Unit = { nav.popBackStack() }
    // Every item link goes to the right screen: armor piece, weapon or plain item.
    val toItem: (Long) -> Unit = { id ->
        scope.launch {
            val type = withContext(Dispatchers.IO) { Repo2.itemType(id) }
            nav.navigate(
                when (type) {
                    "Armor" -> "piece/$id"
                    "Weapon" -> "weapon/$id"
                    else -> "item/$id"
                },
            )
        }
    }
    val toPiece: (Long) -> Unit = { nav.navigate("piece/$it") }
    val openSearch: () -> Unit = remember(nav) { { nav.navigate("search") { launchSingleTop = true } } }
    val openUpdates: () -> Unit = remember(nav) { { nav.navigate("updates") { launchSingleTop = true } } }
    // Cada resultado de la búsqueda general abre su pantalla.
    val openHit: (SearchHit) -> Unit = { h ->
        when (h.kind) {
            SearchKind.MONSTER -> nav.navigate("monster/${h.id}")
            SearchKind.ITEM -> toItem(h.id)
            SearchKind.WEAPON -> nav.navigate("weapon/${h.id}")
            SearchKind.ARMOR -> nav.navigate("piece/${h.id}")
            SearchKind.QUEST -> nav.navigate("quest/${h.id}")
            SearchKind.LOCATION -> nav.navigate("location/${h.id}")
            SearchKind.SKILL -> nav.navigate("skill/${h.id}")
            SearchKind.PALICO_WEAPON -> nav.navigate("palicow/${h.id}")
            SearchKind.PALICO_ARMOR -> nav.navigate("palicoa/${h.id}")
        }
    }

    CompositionLocalProvider(
        LocalGlobalSearch provides openSearch,
        LocalGlobalUpdates provides openUpdates,
        LocalHasUnseenUpdate provides UpdateState.hasUnseenUpdate,
    ) {
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = route in rootRoutes,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DrawerHeader()
                    Spacer(Modifier.height(8.dp))
                    entries.forEach { e ->
                        val selected = route == e.route
                        NavigationDrawerItem(
                            label = { Text(tr(e.es, e.en)) },
                            selected = selected,
                            onClick = {
                                scope.launch { drawer.close() }
                                nav.navigate(e.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                if (e.vector != null) Icon(e.vector, contentDescription = null, tint = tint)
                                else DbIcon(e.icon, size = 24.dp, tint = tint)
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    // Calculadora de daño: sección propia, justo después de las secciones de datos.
                    NavigationDrawerItem(
                        label = { Text(tr("Calculadora de daño", "Damage Calculator")) },
                        selected = route == "calc",
                        onClick = {
                            scope.launch { drawer.close() }
                            nav.navigate("calc") {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                Icons.Filled.Calculate, contentDescription = null,
                                tint = if (route == "calc") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 16.dp))
                    NavigationDrawerItem(
                        label = { Text(tr("Opciones", "Options")) },
                        selected = route == "options",
                        onClick = {
                            scope.launch { drawer.close() }
                            nav.navigate("options") {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text(tr("Lenguajes", "Languages")) },
                        selected = route == "languages",
                        onClick = {
                            scope.launch { drawer.close() }
                            nav.navigate("languages") {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            DbIcon(
                                "icon_book", size = 24.dp,
                                tint = if (route == "languages") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text(tr("Acerca de", "About")) },
                        selected = route == "about",
                        onClick = {
                            scope.launch { drawer.close() }
                            nav.navigate("about") {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        },
    ) {
        // Transición lateral (patrón de MHFU Database): al avanzar la pantalla nueva entra por la derecha y la
        // anterior sale por la izquierda; al volver se invierte. Cada pantalla ya dibuja su propio fondo (Page),
        // así que no se ve transparencia ni parpadeo durante el desplazamiento.
        NavHost(
            nav, startDestination = "monsters",
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(durationMillis = 300, easing = EaseOut),
                )
            },
            exitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(durationMillis = 300, easing = EaseIn),
                )
            },
            popEnterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(durationMillis = 300, easing = EaseOut),
                )
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(durationMillis = 300, easing = EaseIn),
                )
            },
        ) {
            val idArg = listOf(navArgument("id") { type = NavType.LongType })
            val toMonster: (Long) -> Unit = { nav.navigate("monster/$it") }
            val toWeapon: (Long) -> Unit = { nav.navigate("weapon/$it") }

            composable("monsters") { MonsterListScreen(openMenu, toMonster) }
            composable("monster/{id}", idArg) { e -> MonsterDetailScreen(e.arguments!!.getLong("id"), back, toItem) }

            composable("weapons") { WeaponTypesScreen(openMenu) { nav.navigate("weaponlist/$it") } }
            composable("weaponlist/{idx}", listOf(navArgument("idx") { type = NavType.IntType })) { e ->
                WeaponTreeScreen(e.arguments!!.getInt("idx"), back, toWeapon)
            }
            composable("weapon/{id}", idArg) { e -> WeaponDetailScreen(e.arguments!!.getLong("id"), back, toItem, toWeapon) }

            composable("armor") { ArmorRarityScreen(openMenu, { nav.navigate("family/$it") }, toPiece) }
            composable("family/{id}", idArg) { e -> ArmorSetScreen(e.arguments!!.getLong("id"), 0L, back, toItem) }
            composable("piece/{id}", idArg) { e -> ArmorPieceScreen(e.arguments!!.getLong("id"), back, toItem) }

            composable("quests") { QuestListScreen(openMenu) { nav.navigate("quest/$it") } }
            composable("quest/{id}", idArg) { e ->
                QuestDetailScreen(e.arguments!!.getLong("id"), back, toItem, toMonster) { nav.navigate("quest/$it") }
            }

            composable("items") { ItemListScreen(openMenu, toItem) }
            composable("item/{id}", idArg) { e -> ItemDetailScreen(e.arguments!!.getLong("id"), back, toItem, toMonster) }

            composable("combining") { CombiningScreen(openMenu, toItem) }

            composable("relics") { RelicsScreen(openMenu, { nav.navigate("customweapons") }, { nav.navigate("customarmors") }) }
            composable("trades") { TradesScreen(openMenu, toItem) }

            composable("locations") { LocationListScreen(openMenu) { nav.navigate("location/$it") } }
            composable("location/{id}", idArg) { e -> LocationDetailScreen(e.arguments!!.getLong("id"), back, toItem, toMonster) }

            composable("decorations") { DecorationListScreen(openMenu, toItem) }

            composable("skills") { SkillListScreen(openMenu) { nav.navigate("skill/$it") } }
            composable("skill/{id}", idArg) { e -> SkillDetailScreen(e.arguments!!.getLong("id"), back, toItem, toPiece) }

            composable("asb") { AsbListScreen(openMenu) { nav.navigate("asb/$it") } }
            composable("asb/{id}", idArg) { e ->
                val setId = e.arguments!!.getLong("id")
                AsbDetailScreen(
                    setId, back,
                    onPick = { slot -> nav.navigate("asbpick/$setId/$slot") },
                    onWeapon = { nav.navigate("asbweapon/$setId") },
                    onCharm = { nav.navigate("asbcharm/$setId") },
                    onDeco = { slot -> nav.navigate("asbdeco/$setId/$slot") },
                )
            }
            composable("asbweapon/{id}", idArg) { e ->
                val setId = e.arguments!!.getLong("id")
                AsbWeaponPickerScreen(setId, back, onCreate = { nav.navigate("customweapon/0/$setId") })
            }
            composable("asbcharm/{id}", idArg) { e ->
                val setId = e.arguments!!.getLong("id")
                AsbCharmScreen(setId, back) { slot -> nav.navigate("asbdeco/$setId/$slot") }
            }
            composable(
                "asbdeco/{id}/{slot}",
                listOf(navArgument("id") { type = NavType.LongType }, navArgument("slot") { type = NavType.IntType }),
            ) { e -> AsbDecoPickerScreen(e.arguments!!.getLong("id"), e.arguments!!.getInt("slot"), back) }
            composable(
                "asbpick/{id}/{slot}",
                listOf(navArgument("id") { type = NavType.LongType }, navArgument("slot") { type = NavType.IntType }),
            ) { e ->
                val setId = e.arguments!!.getLong("id")
                val slot = e.arguments!!.getInt("slot")
                AsbPickerScreen(setId, slot, back, onCreate = { nav.navigate("customarmor/0/$setId/$slot") })
            }

            // Armas y armaduras personalizadas (1.5.6). setId = 0 cuando se gestionan desde Reliquias.
            composable("customweapons") { CustomWeaponsScreen(back) { wid -> nav.navigate("customweapon/$wid/0") } }
            composable("customarmors") { CustomArmorsScreen(back) { aid -> nav.navigate("customarmor/$aid/0/0") } }
            composable(
                "customweapon/{wid}/{setId}",
                listOf(navArgument("wid") { type = NavType.LongType }, navArgument("setId") { type = NavType.LongType }),
            ) { e ->
                CustomWeaponEditor(e.arguments!!.getLong("wid"), e.arguments!!.getLong("setId"), back) {
                    nav.popBackStack("asb/{id}", false)
                }
            }
            composable(
                "customarmor/{aid}/{setId}/{slot}",
                listOf(
                    navArgument("aid") { type = NavType.LongType },
                    navArgument("setId") { type = NavType.LongType },
                    navArgument("slot") { type = NavType.IntType },
                ),
            ) { e ->
                CustomArmorEditor(e.arguments!!.getLong("aid"), e.arguments!!.getLong("setId"), e.arguments!!.getInt("slot"), back) {
                    nav.popBackStack("asb/{id}", false)
                }
            }

            composable("wishlists") { WishlistListScreen(openMenu) { nav.navigate("wishlist/$it") } }
            composable("wishlist/{id}", idArg) { e -> WishlistDetailScreen(e.arguments!!.getLong("id"), back, toItem) }

            composable("options") { OptionsScreen(openMenu) }
            composable("languages") { LanguagesScreen(openMenu) }
            composable("calc") { CalculatorScreen(openMenu) }
            composable("about") { AboutScreen(openMenu) }

            composable("palicos") {
                PalicosScreen(openMenu, { nav.navigate("palicow/$it") }, { nav.navigate("palicoa/$it") })
            }
            composable("palicow/{id}", idArg) { e -> PalicoWeaponDetailScreen(e.arguments!!.getLong("id"), back, toItem) }
            composable("palicoa/{id}", idArg) { e -> PalicoArmorDetailScreen(e.arguments!!.getLong("id"), back, toItem) }

            composable("search") { SearchScreen(back, openHit) }
            composable("updates") { UpdateSettingsSection(back) }
        }
    }
    }
}

/**
 * Minimal MH4U Database banner. The geometric pattern is drawn at runtime
 * from the active Material color scheme, so it follows every selected palette
 * (including Material You) without swapping static image files.
 */
@Composable
private fun DrawerHeader() {
    val accent = MaterialTheme.colorScheme.primary
    val deepAccent = MaterialTheme.colorScheme.primaryContainer

    Box(
        modifier = Modifier.fillMaxWidth().height(150.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(androidx.compose.ui.graphics.Color.Black)

            val line = accent.copy(alpha = 0.22f)
            val strong = deepAccent.copy(alpha = 0.34f)
            val step = size.width / 12f

            // Fine horizontal framing lines.
            listOf(12f, 30f, size.height - 30f, size.height - 12f).forEachIndexed { i, y ->
                drawLine(if (i % 2 == 0) strong else line, Offset(0f, y), Offset(size.width, y), 1.2f)
            }

            // Repeating outlined triangles along the upper and lower bands.
            for (i in -1..12) {
                val x = i * step
                val top = Path().apply {
                    moveTo(x + step * 0.12f, 34f)
                    lineTo(x + step * 0.5f, 8f)
                    lineTo(x + step * 0.88f, 34f)
                    close()
                }
                val bottom = Path().apply {
                    moveTo(x + step * 0.12f, size.height - 34f)
                    lineTo(x + step * 0.5f, size.height - 8f)
                    lineTo(x + step * 0.88f, size.height - 34f)
                    close()
                }
                drawPath(top, line, style = Stroke(width = 1.5f))
                drawPath(bottom, line, style = Stroke(width = 1.5f))

                // Small diamonds between the framing bands.
                val cy = size.height / 2f
                val d = Path().apply {
                    moveTo(x + step * 0.5f, cy - 42f)
                    lineTo(x + step * 0.68f, cy - 24f)
                    lineTo(x + step * 0.5f, cy - 6f)
                    lineTo(x + step * 0.32f, cy - 24f)
                    close()
                }
                drawPath(d, strong, style = Stroke(width = 1.2f))
            }

            // Subtle inward-facing chevrons at both ends.
            for (i in 0..2) {
                val inset = i * 13f
                val left = Path().apply {
                    moveTo(18f + inset, size.height * 0.40f)
                    lineTo(34f + inset, size.height * 0.50f)
                    lineTo(18f + inset, size.height * 0.60f)
                }
                val right = Path().apply {
                    moveTo(size.width - 18f - inset, size.height * 0.40f)
                    lineTo(size.width - 34f - inset, size.height * 0.50f)
                    lineTo(size.width - 18f - inset, size.height * 0.60f)
                }
                drawPath(left, strong, style = Stroke(width = 2f))
                drawPath(right, strong, style = Stroke(width = 2f))
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "MH3",
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 54.sp,
                lineHeight = 56.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.5).sp,
            )
            Text(
                "DATABASE",
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.94f),
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 5.sp,
            )
        }
    }
}
