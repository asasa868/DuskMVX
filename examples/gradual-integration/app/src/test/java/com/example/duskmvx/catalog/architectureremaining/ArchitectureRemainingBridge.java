package com.example.duskmvx.catalog.architectureremaining;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.viewbinding.ViewBinding;
import com.lzq.dawn.base.RegisterEventBus;
import com.lzq.dawn.base.app.BaseApplication;
import com.lzq.dawn.base.controller.BaseRootViewModel;
import com.lzq.dawn.base.model.BaseRootRepository;
import com.lzq.dawn.base.view.BaseRootActivity;
import com.lzq.dawn.base.view.BaseRootFragment;
import com.lzq.dawn.mvvm.m.BaseMvvmRepository;
import com.lzq.dawn.mvvm.v.BaseMvvmActivity;
import com.lzq.dawn.mvvm.v.BaseMvvmFragment;
import com.lzq.dawn.mvvm.v.BaseMvvmView;
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel;
import com.lzq.dawn.util.network.NetworkType;
import java.util.ArrayList;
import java.util.List;
import org.greenrobot.eventbus.Subscribe;

/** 外部消费者的合法继承桥；没有反射、框架同包或运行时替换。当前仅私人未编译草稿。 */
public final class ArchitectureRemainingBridge {
    private ArchitectureRemainingBridge() {}
    public static final int ROOT_CONTAINER = 0x270702;

    public static final class RootRepository extends BaseRootRepository {
        public RootRepository() { super(); }
    }

    public static final class RootModel extends BaseRootViewModel<RootRepository> {
        public final RootRepository repository = new RootRepository();
        public int createCalls;
        public RootModel() { super(); }
        @Override public RootRepository createModel() { createCalls++; return repository; }
    }

    public static final class MvvmRepository extends BaseMvvmRepository {
        public MvvmRepository() { super(); }
    }

    public static final class MvvmModel extends BaseMvvmViewModel<MvvmRepository> {
        public final MvvmRepository repository = new MvvmRepository();
        public int createCalls;
        public MvvmModel() { super(); }
        @Override public MvvmRepository createModel() { createCalls++; return repository; }
        public MvvmRepository modelForConsumer() { return super.getMModel(); }
    }

    public static final class Binding implements ViewBinding {
        public final TextView text;
        public Binding(Context context) { text = new TextView(context); }
        @Override public TextView getRoot() { return text; }
    }

    /** 不覆写默认网络回调，确保直接调用库中声明的空实现。 */
    public static final class DefaultNetworkApplication extends BaseApplication {
        public DefaultNetworkApplication() { super(); }
    }

    public static final class OwnedEvent {
        public final int value;
        public OwnedEvent(int value) { this.value = value; }
    }

    @RegisterEventBus
    public static final class RootActivity extends BaseRootActivity {
        public final List<String> events = new ArrayList<>();
        public final List<Integer> received = new ArrayList<>();
        public int defaultHookCompletions;
        public RootActivity() { super(); }
        @Override public void onCreate(Bundle state) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar);
            super.onCreate(state);
        }
        @Override public void onDestroy() { super.onDestroy(); }
        @Override protected void onRootContentReady() {
            super.onRootContentReady();
            events.add("ready");
            FrameLayout container = new FrameLayout(this);
            container.setId(ROOT_CONTAINER);
            setContentView(container);
        }
        public void defaultRootHookForConsumer() {
            super.onRootContentReady();
            defaultHookCompletions++;
        }
        @Override public int getLayoutId() { return 0; }
        @Override public void initView() { events.add("view"); }
        @Override public void initData() { events.add("data"); }
        @Override public void initRequest() { events.add("request"); }
        @Override public void initObserver() { events.add("observer"); }
        @Subscribe public void receive(OwnedEvent event) { received.add(event.value); }
    }

    @RegisterEventBus
    public static final class RootFragment extends BaseRootFragment {
        public final List<String> events = new ArrayList<>();
        public final List<Integer> received = new ArrayList<>();
        public int defaultHookCompletions;
        private Boolean connected;
        public RootFragment() { super(); }
        @Override public int getLayoutId() { return android.R.layout.simple_list_item_1; }
        @Override protected void onViewLifecycleCreated(View view, Bundle state) {
            super.onViewLifecycleCreated(view, state);
            events.add("owner-hook");
        }
        public void defaultViewHookForConsumer(View view, Bundle state) {
            super.onViewLifecycleCreated(view, state);
            defaultHookCompletions++;
        }
        @Override public void initView() { events.add("view"); }
        @Override public void initData() { events.add("data"); }
        @Override public void initRequest() { events.add("request"); }
        @Override public void initObserver() { events.add("observer"); }
        @Override public void onConnected(NetworkType type) { connected = true; }
        @Override public void onDisconnected() { connected = false; }
        @Override public Boolean getNetConnected() { return connected; }
        @Subscribe public void receive(OwnedEvent event) { received.add(event.value); }
    }

    public static final class MvvmActivity extends BaseMvvmActivity<Binding, MvvmModel> {
        public final MvvmModel model = new MvvmModel();
        public int bindingCreations;
        public MvvmActivity() { super(); }
        @Override public void onCreate(Bundle state) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar);
            super.onCreate(state);
        }
        @Override public void onDestroy() { super.onDestroy(); }
        @Override public Binding createBinding() { bindingCreations++; return new Binding(this); }
        @Override public MvvmModel createViewModel() { return model; }
        @Override public void initView() { getMViewBinding().text.setText("activity-root"); }
        @Override public void initData() {}
        @Override public void initRequest() {}
        @Override public void initObserver() {}
        public Binding bindingForConsumer() { return super.getMViewBinding(); }
        public MvvmModel modelForConsumer() { return super.getMViewModel(); }
    }

    /**
     * 默认入口仅暂存钩子，待真实 Fragment 视图所有者存在后由公开桥恰好调用一次库钩子。
     * 这样选定测试能形成显式消费者调用路径，而不是把框架的反射生命周期派发算作直接调用。
     */
    public static final class MvvmFragment extends BaseMvvmFragment<Binding, MvvmModel> {
        public final MvvmModel model = new MvvmModel();
        public int bindingCreations;
        public int deferredHooks;
        private boolean observing;
        private Boolean connected;
        public MvvmFragment() { super(); }
        @Override public Binding createBinding() { bindingCreations++; return new Binding(requireContext()); }
        @Override public MvvmModel createViewModel() { return model; }
        @Override public void initView() { getMViewBinding().text.setText("fragment-root"); }
        @Override public void initData() {}
        @Override public void initRequest() {}
        @Override public void initObserver() {}
        @Override public void onConnected(NetworkType type) { connected = true; }
        @Override public void onDisconnected() { connected = false; }
        @Override public Boolean getNetConnected() { return connected; }
        @Override protected void onViewLifecycleCreated(View view, Bundle state) { deferredHooks++; }
        public void beginObservationForConsumer() {
            if (observing) throw new IllegalStateException("one observation per view");
            super.onViewLifecycleCreated(requireView(), null);
            observing = true;
        }
        @Override public void onDestroyView() {
            super.onDestroyView();
            observing = false;
        }
        public View inflateForConsumer(LayoutInflater inflater, ViewGroup parent, Bundle state) {
            return super.onCreateView(inflater, parent, state);
        }
        public void releaseBindingForConsumer() { super.onDestroyView(); observing = false; }
        public Binding bindingForConsumer() { return super.getMViewBinding(); }
        public MvvmModel modelForConsumer() { return super.getMViewModel(); }
    }

    /** 使用接口默认 getLayoutId，并通过静态接口类型调用工厂和根初始化契约。 */
    public static final class PlainMvvmView implements BaseMvvmView<Binding, MvvmModel> {
        public final List<String> events = new ArrayList<>();
        public final Binding binding;
        public final MvvmModel model;
        public PlainMvvmView(Binding binding, MvvmModel model) {
            this.binding = binding; this.model = model;
        }
        @Override public Binding createBinding() { return binding; }
        @Override public MvvmModel createViewModel() { return model; }
        @Override public void initView() { events.add("view"); }
        @Override public void initData() { events.add("data"); }
        @Override public void initRequest() { events.add("request"); }
        @Override public void initObserver() { events.add("observer"); }
        @Override public void showLoading(String content) { events.add("show:" + content); }
        @Override public void hideLoading() { events.add("hide"); }
        @Override public Boolean getNetConnected() { return null; }
    }
}
