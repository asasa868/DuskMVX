package com.example.main_compose.content

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 视图销毁停止收集，但不把同一片段的模型寿命绑到一次视图寿命。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FragmentOwnerContractTest {
    class ProbeFragment : Fragment() {
        lateinit var factory: ViewModelProvider.Factory
        lateinit var model: ContentListViewModel
        lateinit var collectionOwner: LifecycleOwner
        var active = 0
        override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = FrameLayout(requireContext())
        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            val modelOwner: ViewModelStoreOwner = this
            collectionOwner = viewLifecycleOwner
            model = ViewModelProvider(modelOwner, factory)[ContentListViewModel::class.java]
            collectionOwner.lifecycleScope.launch {
                collectionOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    active++
                    try { model.state.collect {} } finally { active-- }
                }
            }
        }
    }

    @Test fun r1_fragmentViewOwnerStopsWhileFragmentModelSurvivesViewRecreation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val controller = Robolectric.buildActivity(FragmentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val container = FrameLayout(activity).apply { id = View.generateViewId() }
            activity.setContentView(container)
            var requests = 0
            val fragment = ProbeFragment().apply {
                factory = object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return ContentListViewModel(
                            ContentRepository { requests++; listOf(ContentItem(1, "Kotlin", "https://example.com/1")) },
                            dispatcher = dispatcher,
                        ) as T
                    }
                }
            }
            activity.supportFragmentManager.beginTransaction().add(container.id, fragment).commitNow()
            advanceUntilIdle()
            val firstModel = fragment.model
            val firstViewOwner = fragment.collectionOwner
            firstModel.onQueryChanged("Kotlin"); advanceUntilIdle()
            assertEquals(1, fragment.active); assertEquals(1, requests)

            activity.supportFragmentManager.beginTransaction().detach(fragment).commitNow(); advanceUntilIdle()
            assertEquals(Lifecycle.State.DESTROYED, firstViewOwner.lifecycle.currentState)
            assertEquals(0, fragment.active)
            activity.supportFragmentManager.beginTransaction().attach(fragment).commitNow(); advanceUntilIdle()
            assertSame(firstModel, fragment.model); assertNotSame(firstViewOwner, fragment.collectionOwner)
            assertEquals("Kotlin", fragment.model.state.value.query); assertEquals(1, requests); assertEquals(1, fragment.active)
            activity.supportFragmentManager.beginTransaction().remove(fragment).commitNow(); advanceUntilIdle()
            assertEquals(0, fragment.active); assertTrue(firstModel.tasks.value.activeByKey.isEmpty())
        } finally { controller.pause().stop().destroy(); Dispatchers.resetMain() }
    }
}
