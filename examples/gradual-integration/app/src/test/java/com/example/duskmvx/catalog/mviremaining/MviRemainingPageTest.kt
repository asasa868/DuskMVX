package com.example.duskmvx.catalog.mviremaining

import android.os.Looper
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = ExistingApplication::class)
class MviRemainingPageTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun installMain() { Dispatchers.setMain(dispatcher) }
    @After fun restoreMain() { Dispatchers.resetMain(); BaseViewState.Result.data = null }

    @Test fun activityBaseConstructionBindingAndProtectedCallbacksKeepOneSubscriptionAndCancelOnDestroy() = runTest(dispatcher) {
        // 外部直接构造绑定父类构造器，仅提供控制器的类字面量不能证明该调用。
        val unbound = MviConsumerBridge.DraftActivity()
        assertEquals(0, unbound.bindingCreations)
        assertEquals(0, unbound.modelCreations)
        val controller = Robolectric.buildActivity(MviConsumerBridge.DraftActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val store = ViewModelStore().also { it.put("activity-draft", activity.model) }
        var frameworkDestroyed = false
        try {
            val binding = activity.bindingFromBase()
            assertSame(binding, activity.bindingFromBase())
            assertSame(activity.model, activity.modelFromBase())
            assertEquals(1, activity.bindingCreations)
            assertEquals(1, activity.modelCreations)
            assertEquals("mvi-draft-root", binding.text.text.toString())
            activity.contentReadyFromConsumer()
            assertSame(binding.root, activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0))
            val marker = BaseMviIntent(BaseViewState.Empty)
            activity.dispatchAbstractOutput(marker)
            assertEquals(listOf("Empty"), activity.outputs)
            activity.outputs.clear()
            activity.model.flowResult(BaseMviIntent(), flowOf(101)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), activity.outputs)
            controller.pause().stop()
            shadowOf(Looper.getMainLooper()).idle()
            activity.destroyBaseOnceFromConsumer()
            controller.destroy()
            frameworkDestroyed = true
            runCurrent()
            activity.model.flowResult(BaseMviIntent(), flowOf(103)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), activity.outputs)
            assertFalse(MviConsumerBridge.loadingState(activity.model).value)
        } finally {
            if (!frameworkDestroyed) controller.pause().stop().destroy()
            store.clear()
            runCurrent()
        }
    }

    @Test fun interfaceTypedViewFactoriesUseFixedRootAndLifecycleGateStopsBackgroundDelivery() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(MviConsumerBridge.DraftActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val store = ViewModelStore().also { it.put("view-interface", activity.model) }
        try {
            val created = MviConsumerBridge.interfaceBinding(activity)
            assertEquals("mvi-draft-root", (created.root as TextView).text.toString())
            assertEquals(2, activity.bindingCreations)
            assertSame(activity.model, MviConsumerBridge.interfaceModel(activity))
            assertEquals(0, MviConsumerBridge.interfaceLayout(activity))
            MviConsumerBridge.interfaceOutput(activity, Lifecycle.State.STARTED)
            runCurrent()
            activity.model.flowResult(BaseMviIntent(), flowOf(107)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), activity.outputs)
            controller.pause().stop()
            shadowOf(Looper.getMainLooper()).idle()
            runCurrent()
            activity.outputs.clear()
            activity.model.flowResult(BaseMviIntent(), flowOf(109)) { BaseMviIntent() }
            runCurrent()
            assertTrue(activity.outputs.isEmpty())
            controller.start().resume()
            shadowOf(Looper.getMainLooper()).idle()
            runCurrent()
            assertTrue(activity.outputs.isEmpty())
        } finally { controller.pause().stop().destroy(); store.clear(); runCurrent() }
    }

    @Test fun fragmentPublicCreateViewUsesTheBindingRootWithoutInventingAnAttachedLifecycle() {
        val fragment = MviConsumerBridge.DraftFragment()
        val context: android.app.Application = RuntimeEnvironment.getApplication()
        fragment.standaloneContext = context
        val created = MviConsumerBridge.createFragmentView(fragment, LayoutInflater.from(context), null, null)
        assertSame(fragment.bindingFromBase().root, created)
        assertEquals("mvi-draft-root", (created as TextView).text.toString())
        fragment.destroyBaseViewOnceFromConsumer()
        assertThrows(IllegalStateException::class.java) { fragment.bindingFromBase() }
    }

    @Test fun fragmentProtectedHookAbstractDispatchAndDestroyViewReleaseCollectorsAndRecreateBinding() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(MviConsumerBridge.FragmentHost::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val fragment = MviConsumerBridge.DraftFragment()
        val manager = controller.get().supportFragmentManager
        val store = ViewModelStore().also { it.put("fragment-draft", fragment.model) }
        try {
            manager.beginTransaction().add(MviConsumerBridge.FragmentHost.CONTAINER, fragment, "mvi-remaining").commitNow()
            runCurrent()
            val first = fragment.bindingFromBase()
            fragment.viewLifecycleFromConsumer(requireNotNull(fragment.view), null)
            fragment.dispatchAbstractOutput(BaseMviIntent(BaseViewState.Empty))
            assertEquals(listOf("Empty"), fragment.outputs)
            fragment.outputs.clear()
            fragment.model.flowResult(BaseMviIntent(), flowOf(113)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), fragment.outputs)
            manager.beginTransaction().detach(fragment).commitNow()
            runCurrent()
            assertThrows(IllegalStateException::class.java) { fragment.bindingFromBase() }
            fragment.model.flowResult(BaseMviIntent(), flowOf(127)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), fragment.outputs)
            manager.beginTransaction().attach(fragment).commitNow()
            runCurrent()
            assertNotSame(first, fragment.bindingFromBase())
            assertSame(fragment.model, fragment.createViewModel())
            fragment.outputs.clear()
            fragment.model.flowResult(BaseMviIntent(), flowOf(131)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), fragment.outputs)
        } finally {
            if (fragment.isAdded) manager.beginTransaction().remove(fragment).commitNow()
            controller.pause().stop().destroy()
            store.clear()
            runCurrent()
        }
    }
}
