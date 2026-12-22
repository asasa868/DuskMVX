/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:04
 * @version 2.10.0
 * @description: 业务页面交互和无障碍断言
 *
 * 验证角色、朗读状态、最小触控尺寸以及提交异常后的重试。
 */
package com.example.duskmvx.wanandroid.ui.modules

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.example.duskmvx.wanandroid.ui.modules.settings.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModuleUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun accountHidesSecretAndAllowsGuest() {
        compose.setContent { ModuleScene("account") }
        compose.onNodeWithContentDescription("Show password").assertHasClickAction()
        compose.onNodeWithText("Sign in").assertIsNotEnabled()
        compose.onNodeWithText("Guest").performScrollTo().assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        compose.onNodeWithText("Visitor").assertExists()
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.onNodeWithText("Visitor").assertDoesNotExist()
    }

    @Test fun readStatusChangesOnEntireRow() {
        compose.setContent { ModuleScene("inbox") }
        val row = compose.onNodeWithText("New chapter")
        row.assertHeightIsAtLeast(48.dp).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unread"))
        row.performClick()
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Read"))
        compose.onNodeWithText("Read all Books").assertIsNotEnabled()
    }

    @Test fun recentQueryLoadsRealResults() {
        compose.setContent { ModuleScene("lookup") }
        compose.onNodeWithText("The wind in the willows").performClick()
        compose.onNodeWithText("Recent").assertDoesNotExist()
        compose.onNode(hasText("The wind in the willows") and hasClickAction() and !hasSetTextAction()).assertExists()
    }

    @Test fun settingsExposeSwitchAndHeading() {
        compose.setContent { ModuleScene("preferences") }
        compose.onNodeWithText("Settings").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val item = compose.onNodeWithText("Dark theme")
        item.assertHeightIsAtLeast(48.dp).assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).performClick()
        item.assertIsOff()
    }

    @Test fun feedbackRetainsDraftOnFailure() {
        var requests = 0
        val gateway = FeedbackGateway { text ->
            assertEquals("hello", text)
            if (++requests == 1) error("离线")
            true
        }
        compose.setContent { FeedbackPage(gateway, "Feedback", "Ideas", "Send", "Done", "Retry") }
        val send = compose.onNodeWithText("Send")
        send.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("hello")
        send.performClick()
        compose.onNodeWithText("Retry").assertExists()
        send.performClick()
        compose.onNodeWithText("Done").assertExists()
        send.assertIsNotEnabled()
        assertEquals(2, requests)
    }
}
