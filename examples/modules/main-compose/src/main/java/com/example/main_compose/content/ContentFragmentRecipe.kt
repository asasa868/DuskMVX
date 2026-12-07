package com.example.main_compose.content

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner

/** 片段宿主的导航边界，回调仅由当前视图组合持有。 */
interface ContentNavigationHost {
    fun openContent(id: Int, url: String)
}

/** 可复制的片段配方，明确模型所有者与收集所有者承担不同职责。 */
class ContentFragmentRecipe : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val modelOwner: ViewModelStoreOwner = this
        val collectionOwner: LifecycleOwner = viewLifecycleOwner
        val dependencies = requireActivity().application as ContentDemoDependencies
        val model = ViewModelProvider(modelOwner, dependencies.contentViewModelFactory())[ContentListViewModel::class.java]
        val host = requireActivity() as ContentNavigationHost
        (view as ComposeView).setContent {
            MaterialTheme {
                ContentListRoute(model.state, model.tasks, model.effects, model::onQueryChanged,
                    { model.refresh() }, { model.retry() },
                    { Toast.makeText(view.context, it, Toast.LENGTH_SHORT).show() }, host::openContent, collectionOwner)
            }
        }
    }
}
