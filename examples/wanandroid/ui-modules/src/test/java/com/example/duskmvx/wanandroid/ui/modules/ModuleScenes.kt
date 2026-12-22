/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:04
 * @version 2.10.0
 * @description: 业务模块固定场景
 *
 * 视觉回归与交互断言共用同一组页面和真实状态。
 */
package com.example.duskmvx.wanandroid.ui.modules

import androidx.compose.runtime.*
import com.example.duskmvx.wanandroid.ui.modules.account.*
import com.example.duskmvx.wanandroid.ui.modules.favorite.*
import com.example.duskmvx.wanandroid.ui.modules.history.*
import com.example.duskmvx.wanandroid.ui.modules.message.*
import com.example.duskmvx.wanandroid.ui.modules.search.*
import com.example.duskmvx.wanandroid.ui.modules.settings.*
import com.example.duskmvx.wanandroid.ui.modules.store.*

internal val moduleScenes = listOf("account", "inbox", "favorites", "history", "lookup", "preferences", "profile", "agreement", "feedback")

@Composable
internal fun ModuleScene(name: String) {
    val book = Record("1", "The wind in the willows")
    val store = remember { MemoryRecords(listOf(book)) }
    when (name) {
        "account" -> AccountPage(remember { Accounts(GuestGateway("Visitor")) }, AccountLabels(
            "Account", "Name", "Password", "Show password", "Hide password", "Sign in", "Register",
            "Verification code", "Send code", "Sent", "Saved password", "Guest", "Switch", "Sign out", "Try again",
        ))
        "inbox" -> MessagePage(remember { Messages(listOf(
            Message("1", "Books", "New chapter", "The river bank"),
            Message("2", "Books", "Saved", "Your notes are ready", true),
        )) }, MessageLabels("Messages", "Empty", "Read", "Unread", "Mark read", "Mark unread", "Read all"))
        "favorites" -> FavoritesPage(Favorites(store), "Favorites", "Empty", "Remove") {}
        "history" -> HistoryPage(History(store), "History", "Empty", "Clear") {}
        "lookup" -> SearchPage(remember { Search(store, LocalSearch(listOf(book))) }, SearchLabels(
            "Search", "Keyword", "Find", "Recent", "Clear", "Empty", "Try again", "Loading",
        ), onOpen = {})
        "preferences" -> SettingsPage(remember { MemorySettings(listOf(Setting("dark", "Dark theme", true))) }, "Settings")
        "profile" -> AboutPage("About", "Dusk Reader", "2.7.0", "A place for your books and notes.")
        "agreement" -> AgreementPage("Terms", "Reading history stays on this device. You can clear it at any time.")
        "feedback" -> FeedbackPage(remember { LocalFeedback() }, "Feedback", "Your ideas", "Submit", "Saved", "Try again")
        else -> error(name)
    }
}
