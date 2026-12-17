package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PersonPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.PersonPin
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.location.AreaLocationHelper
import com.example.data.model.Creator
import com.example.data.repository.CreatorRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.CreatorDetailBottomSheet
import com.example.ui.screens.CreatorFormScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MyListingsScreen
import com.example.ui.screens.SavedCreatorsScreen
import com.example.ui.theme.AreaCreatorsTheme
import com.example.ui.viewmodel.CreatorViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_DISCOVER = "discover"
private const val ROUTE_SAVED = "saved"
private const val ROUTE_MY_LISTINGS = "my_listings"
private const val ROUTE_CREATOR_FORM = "creator_form"

private data class TopTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    TopTab(ROUTE_DISCOVER, R.string.nav_discover, Icons.Rounded.Explore, Icons.Outlined.Explore),
    TopTab(ROUTE_SAVED, R.string.nav_saved, Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder),
    TopTab(ROUTE_MY_LISTINGS, R.string.nav_my_listings, Icons.Rounded.PersonPin, Icons.Outlined.PersonPin)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AreaCreatorsTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AreaCreatorsShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: ""
            )
        }
    }
}

@Composable
private fun AreaCreatorsShell(
    currentUserId: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CreatorViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CreatorViewModel(
                    repository = CreatorRepository(db),
                    locationHelper = AreaLocationHelper(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val areaQuery by viewModel.areaQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val filteredCreatorsState by viewModel.filteredCreatorsState.collectAsStateWithLifecycle()
    val publicCreatorsState by viewModel.publicCreatorsState.collectAsStateWithLifecycle()
    val myCreatorsState by viewModel.myCreatorsState.collectAsStateWithLifecycle()
    val savedCreatorsState by viewModel.savedCreatorsState.collectAsStateWithLifecycle()
    val savedCreatorIds by viewModel.savedCreatorIds.collectAsStateWithLifecycle()
    val activeAreas by viewModel.activeAreas.collectAsStateWithLifecycle()
    val isDetectingLocation by viewModel.isDetectingLocation.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopTab = TopTabs.any { it.route == currentRoute }

    var selectedCreatorForDetail by remember { mutableStateOf<Creator?>(null) }

    selectedCreatorForDetail?.let { creator ->
        CreatorDetailBottomSheet(
            creator = creator,
            currentUserId = currentUserId,
            isSaved = savedCreatorIds.contains(creator.id),
            onDismiss = { selectedCreatorForDetail = null },
            onBookmarkClick = { viewModel.toggleBookmark(creator) },
            onEditClick = {
                val id = creator.id
                selectedCreatorForDetail = null
                navController.navigate("$ROUTE_CREATOR_FORM?creatorId=$id")
            },
            onDeleteConfirm = {
                val id = creator.id
                selectedCreatorForDetail = null
                viewModel.deleteCreator(id)
            },
            onNotify = { msg -> viewModel.notifyMessage(msg) }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (isTopTab && currentRoute != ROUTE_MY_LISTINGS) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate(ROUTE_CREATOR_FORM) },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_add_creator)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("add_creator_fab")
                    )
                }
            },
            bottomBar = {
                if (!useRail && isTopTab) {
                    NavigationBar {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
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
                if (useRail && isTopTab) {
                    NavigationRail {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DISCOVER
                    ) {
                        composable(ROUTE_DISCOVER) {
                            DiscoverScreen(
                                areaQuery = areaQuery,
                                selectedCategory = selectedCategory,
                                filteredCreatorsState = filteredCreatorsState,
                                savedCreatorIds = savedCreatorIds,
                                activeAreas = activeAreas,
                                isDetectingLocation = isDetectingLocation,
                                userDisplayName = userDisplayName,
                                onAreaQueryChange = viewModel::updateAreaQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onDetectLocation = { viewModel.detectCurrentArea(applyToSearch = true) },
                                onLocationPermissionDenied = {
                                    viewModel.notifyMessage(context.getString(R.string.location_permission_denied))
                                },
                                onCreatorClick = { selectedCreatorForDetail = it },
                                onBookmarkClick = viewModel::toggleBookmark,
                                onAddCreatorForArea = { query ->
                                    val encoded = android.net.Uri.encode(query)
                                    navController.navigate("$ROUTE_CREATOR_FORM?prefillArea=$encoded")
                                },
                                onLinkError = viewModel::notifyMessage,
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }

                        composable(ROUTE_SAVED) {
                            SavedCreatorsScreen(
                                savedCreatorsState = savedCreatorsState,
                                publicCreatorsState = publicCreatorsState,
                                onCreatorClick = { selectedCreatorForDetail = it },
                                onToggleBookmark = viewModel::toggleBookmark,
                                onLinkError = viewModel::notifyMessage
                            )
                        }

                        composable(ROUTE_MY_LISTINGS) {
                            MyListingsScreen(
                                myCreatorsState = myCreatorsState,
                                savedCreatorIds = savedCreatorIds,
                                onAddCreator = { navController.navigate(ROUTE_CREATOR_FORM) },
                                onCreatorClick = { selectedCreatorForDetail = it },
                                onEditCreator = { creator ->
                                    navController.navigate("$ROUTE_CREATOR_FORM?creatorId=${creator.id}")
                                },
                                onDeleteCreator = { creator ->
                                    viewModel.deleteCreator(creator.id)
                                },
                                onToggleBookmark = viewModel::toggleBookmark,
                                onLinkError = viewModel::notifyMessage
                            )
                        }

                        composable(
                            route = "$ROUTE_CREATOR_FORM?creatorId={creatorId}&prefillArea={prefillArea}",
                            arguments = listOf(
                                navArgument("creatorId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("prefillArea") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = ""
                                }
                            )
                        ) { entry ->
                            val creatorId = entry.arguments?.getString("creatorId")
                            val prefillArea = entry.arguments?.getString("prefillArea") ?: ""
                            val editingCreator = creatorId?.let { viewModel.findCreatorById(it) }

                            CreatorFormScreen(
                                editingCreator = editingCreator,
                                prefillArea = prefillArea,
                                isSubmitting = isSubmitting,
                                isDetectingLocation = isDetectingLocation,
                                onDetectAreaForForm = { callback ->
                                    viewModel.detectCurrentArea(
                                        applyToSearch = false,
                                        onDetected = callback
                                    )
                                },
                                onLocationPermissionDenied = {
                                    viewModel.notifyMessage(context.getString(R.string.location_permission_denied))
                                },
                                onBack = { navController.popBackStack() },
                                onSubmit = { draft ->
                                    if (editingCreator != null) {
                                        viewModel.updateCreator(editingCreator.id, draft) {
                                            navController.popBackStack()
                                        }
                                    } else {
                                        viewModel.createCreator(draft) {
                                            navController.popBackStack()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
