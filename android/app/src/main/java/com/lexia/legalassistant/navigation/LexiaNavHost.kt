package com.lexia.legalassistant.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.lexia.legalassistant.ui.screens.auth.AuthScreen
import com.lexia.legalassistant.ui.screens.catalog.CatalogScreen
import com.lexia.legalassistant.ui.screens.chat.ChatRagScreen
import com.lexia.legalassistant.ui.screens.dictamen.DictamenPdfScreen
import com.lexia.legalassistant.ui.screens.history.HistoryScreen
import com.lexia.legalassistant.ui.screens.profile.ProfileScreen
import com.lexia.legalassistant.ui.screens.reader.ArticleReaderScreen
import com.lexia.legalassistant.ui.screens.search.SearchScreen

@Composable
fun LexiaNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    com.lexia.legalassistant.data.repository.AuthRepository.init(context)
    val isUserLoggedIn = com.lexia.legalassistant.data.repository.AuthRepository.currentUser.value != null

    val sessionState by LegalNavigationSession.currentState.collectAsState()

    NavHost(
        navController = navController,
        startDestination = if (isUserLoggedIn) Screen.Catalog.route else Screen.Auth.route,
        modifier = modifier
    ) {
        composable(Screen.Catalog.route) {
            CatalogScreen(
                onSelectLaw = { law ->
                    LegalNavigationSession.selectLaw(law.id)
                    navController.navigate(Screen.Search.route) {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        composable(Screen.Search.route) {
            SearchScreen(
                onChangeBook = {
                    navController.navigate(Screen.Catalog.route) {
                        popUpTo(navController.graph.startDestinationId) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                },
                onOpenArticle = { articleId, query ->
                    navController.navigate(Screen.Reader.build(articleId, query)) {
                        launchSingleTop = true
                    }
                },
                onAskInChat = { lawId, _ ->
                    LegalNavigationSession.selectLaw(lawId)
                    navController.navigate(Screen.Chat.route) {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        composable(
            route = Screen.Reader.route,
            arguments = listOf(
                navArgument(Screen.Reader.ARG_ARTICLE_ID) { type = NavType.StringType },
                navArgument(Screen.Reader.ARG_QUERY) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            val articleId = backStackEntry.arguments?.getString(Screen.Reader.ARG_ARTICLE_ID) ?: "cpeum_1"
            val query = backStackEntry.arguments?.getString(Screen.Reader.ARG_QUERY).orEmpty()
            ArticleReaderScreen(
                articleId = articleId,
                initialQuery = query,
                onNavigateBack = { navController.popBackStack() },
                onAskAiAboutArticle = { lawId, artId ->
                    LegalNavigationSession.selectArticle(lawId, artId)
                    navController.navigate(Screen.Chat.route) {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        composable(Screen.Chat.route) {
            ChatRagScreen(
                onNavigateToDictamen = { articleId, groupName ->
                    LegalNavigationSession.selectSession(
                        LegalNavigationSession.currentState.value.lawId,
                        articleId,
                        groupName
                    )
                    navController.navigate(Screen.PdfViewer.route)
                },
                onOpenArticle = { articleId, query ->
                    navController.navigate(Screen.Reader.build(articleId, query)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.History.route) {
            HistoryScreen(
                onSelectSession = { lawId, articleId, groupName ->
                    LegalNavigationSession.selectSession(lawId, articleId, groupName)
                    if (!articleId.isNullOrBlank()) {
                        navController.navigate(Screen.Reader.build(articleId, "")) {
                            launchSingleTop = true
                        }
                    } else {
                        navController.navigate(Screen.Chat.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToAuth = {
                    navController.navigate(Screen.Auth.route)
                },
                onLogout = {
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Auth.route) {
            AuthScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Catalog.route) {
                        popUpTo(Screen.Auth.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.ArticleDetail.route) {
            val artId = sessionState.articleId ?: "${sessionState.lawId}_1"
            ArticleReaderScreen(
                articleId = artId,
                initialQuery = "",
                onNavigateBack = { navController.popBackStack() },
                onAskAiAboutArticle = { lawId, id ->
                    LegalNavigationSession.selectArticle(lawId, id)
                    navController.navigate(Screen.Chat.route) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.PdfViewer.route) {
            DictamenPdfScreen(
                lawId = sessionState.lawId,
                articleId = sessionState.articleId,
                groupName = sessionState.groupName,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
