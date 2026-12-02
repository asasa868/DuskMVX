package com.example.duskmvx.catalog.mviremaining;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;
import androidx.viewbinding.ViewBinding;
import com.lzq.dawn.base.state.BaseViewState;
import com.lzq.dawn.mvi.view.i.BaseMviIntent;
import com.lzq.dawn.mvi.view.i.IMviFlowResult;
import com.lzq.dawn.mvi.view.i.IMviViewStateFlowResult;
import com.lzq.dawn.mvi.view.m.BaseMviRepository;
import com.lzq.dawn.mvi.view.v.AcknowledgedIntentFlow;
import com.lzq.dawn.mvi.view.v.BaseMviActivity;
import com.lzq.dawn.mvi.view.v.BaseMviFragment;
import com.lzq.dawn.mvi.view.v.BaseMviViewModel;
import com.lzq.dawn.mvi.view.v.IBaseMviView;
import com.lzq.dawn.mvi.view.v.IBaseMviViewModel;
import com.lzq.dawn.util.network.NetworkType;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.flow.FlowCollector;
import kotlinx.coroutines.flow.StateFlow;

/** 仅使用外部消费者调用，不反射或声明框架同包类。 */
public final class MviConsumerBridge {
    private MviConsumerBridge() {}

    public static BaseMviIntent defaultIntent() { return new BaseMviIntent(); }
    public static BaseViewState readState(BaseMviIntent intent) { return intent.getMViewState(); }
    public static void writeState(BaseMviIntent intent, BaseViewState state) { intent.setMViewState(state); }

    public static Object convert(IMviFlowResult<BaseMviIntent, String> callback, String value,
            Continuation<? super BaseMviIntent> continuation) { return callback.onResult(value, continuation); }
    public static Object consume(IMviViewStateFlowResult<BaseMviIntent> callback, BaseMviIntent value,
            Continuation<? super Unit> continuation) { return callback.onResult(value, continuation); }

    /** 语言元数据的内部标记不阻止外部直接调用字节码真实公开的成员。 */
    public static final class Acknowledgements<T> {
        private final AcknowledgedIntentFlow<T> delegate = new AcknowledgedIntentFlow<>();
        public Object emitFromJava(T value, Continuation<? super Unit> continuation) { return delegate.emit(value, continuation); }
        public Object collect(FlowCollector<? super T> collector, Continuation<?> continuation) {
            return delegate.collect(collector, continuation);
        }
        public List<T> replayCache() { return delegate.getReplayCache(); }
    }

    public static StateFlow<Boolean> loadingState(BaseMviViewModel<?, ?> model) { return model.getLoadingState$dawn(); }
    public static BaseMviRepository repository() { return new Repository(); }

    public static final class Repository extends BaseMviRepository {
        public Repository() { super(); }
    }

    /** 本层不重写受保护抽象方法，以保留真实继承派发关系。 */
    public abstract static class ModelAccess extends BaseMviViewModel<BaseMviIntent, Repository> {
        public final void dispatchProtected(BaseMviIntent value) { handleIntent(value); }
        public final Repository repositoryFromBase() { return getMModel(); }
    }

    public static final class CountingModel extends ModelAccess {
        public final List<BaseMviIntent> inputs = new ArrayList<>();
        public int repositoryCreations;
        @Override public Repository createModel() { repositoryCreations++; return new Repository(); }
        @Override protected void handleIntent(BaseMviIntent intent) { inputs.add(intent); }
    }

    public static final class TextBinding implements ViewBinding {
        public final TextView text;
        public TextBinding(Context context) { text = new TextView(context); text.setText("mvi-draft-root"); }
        @Override public View getRoot() { return text; }
    }

    /** 本层保留继承派发，编译调用图必须能定位原抽象回调。 */
    public abstract static class ActivityAccess
            extends BaseMviActivity<Repository, CountingModel, TextBinding, BaseMviIntent> {
        private boolean baseDestroyDelivered;
        public final TextBinding bindingFromBase() { return getMViewBinding(); }
        public final CountingModel modelFromBase() { return getMViewModel(); }
        public final void contentReadyFromConsumer() { super.onRootContentReady(); }
        public final void dispatchAbstractOutput(BaseMviIntent value) { outputIntentModel(value); }
        public final void destroyBaseOnceFromConsumer() {
            if (baseDestroyDelivered) throw new IllegalStateException("base destroy already delivered");
            baseDestroyDelivered = true;
            super.onDestroy();
        }
        @Override protected void onDestroy() {
            // 受保护回调仅直接执行一次，随后由控制器完成其余生命周期。
            if (!baseDestroyDelivered) { baseDestroyDelivered = true; super.onDestroy(); }
        }
    }

    public static final class DraftActivity extends ActivityAccess {
        public final CountingModel model = new CountingModel();
        public final List<String> outputs = new ArrayList<>();
        public int bindingCreations;
        public int modelCreations;
        @Override protected void onCreate(Bundle state) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat);
            super.onCreate(state);
        }
        @Override public TextBinding createBinding() { bindingCreations++; return new TextBinding(this); }
        @Override public CountingModel createViewModel() { modelCreations++; return model; }
        @Override public void outputIntentModel(BaseMviIntent intent) {
            outputs.add(intent.getMViewState().getClass().getSimpleName());
        }
        @Override public void initView() {}
        @Override public void initData() {}
        @Override public void initRequest() {}
        @Override public void initObserver() {}
        @Override public void showLoading(String content) {}
        @Override public void hideLoading() {}
    }

    public abstract static class FragmentAccess
            extends BaseMviFragment<Repository, CountingModel, TextBinding, BaseMviIntent> {
        private boolean baseDestroyDelivered;
        public final TextBinding bindingFromBase() { return getMViewBinding(); }
        public final void dispatchAbstractOutput(BaseMviIntent value) { outputViewIntent(value); }
        public final void viewLifecycleFromConsumer(View view, Bundle state) {
            super.onViewLifecycleCreated(view, state);
        }
        @Override public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
            baseDestroyDelivered = false;
            return super.onCreateView(inflater, container, state);
        }
        public final void destroyBaseViewOnceFromConsumer() {
            if (baseDestroyDelivered) throw new IllegalStateException("base view destroy already delivered");
            baseDestroyDelivered = true;
            super.onDestroyView();
        }
        @Override public void onDestroyView() {
            if (!baseDestroyDelivered) { baseDestroyDelivered = true; super.onDestroyView(); }
        }
    }

    public static final class DraftFragment extends FragmentAccess {
        public final CountingModel model = new CountingModel();
        public final List<String> outputs = new ArrayList<>();
        public Context standaloneContext;
        private Boolean connected;
        @Override public TextBinding createBinding() {
            return new TextBinding(standaloneContext != null ? standaloneContext : requireContext());
        }
        @Override public CountingModel createViewModel() { return model; }
        @Override public void outputViewIntent(BaseMviIntent intent) {
            outputs.add(intent.getMViewState().getClass().getSimpleName());
        }
        @Override public void initView() {}
        @Override public void initData() {}
        @Override public void initRequest() {}
        @Override public void initObserver() {}
        @Override public void showLoading(String content) {}
        @Override public void hideLoading() {}
        @Override public Boolean getNetConnected() { return connected; }
        @Override public void onConnected(NetworkType type) { connected = true; }
        @Override public void onDisconnected() { connected = false; }
    }

    public static final class FragmentHost extends FragmentActivity {
        public static final int CONTAINER = 0x7f0e0027;
        @Override protected void onCreate(Bundle state) {
            super.onCreate(state);
            FrameLayout root = new FrameLayout(this);
            root.setId(CONTAINER);
            setContentView(root);
        }
    }

    public static View createFragmentView(BaseMviFragment<?, ?, ?, ?> fragment,
            LayoutInflater inflater, ViewGroup container, Bundle state) {
        return fragment.onCreateView(inflater, container, state);
    }

    // 使用准确的接口接收类型，避免把具体实现的重写调用冒充接口签名。
    public static ViewBinding interfaceBinding(IBaseMviView<?, ?, ?, ?> view) { return view.createBinding(); }
    public static IBaseMviViewModel<?, ?> interfaceModel(IBaseMviView<?, ?, ?, ?> view) { return view.createViewModel(); }
    public static int interfaceLayout(IBaseMviView<?, ?, ?, ?> view) { return view.getLayoutId(); }
    public static void interfaceOutput(IBaseMviView<?, ?, ?, ?> view, Lifecycle.State state) { view.onOutput(state); }
    public static void interfaceInput(IBaseMviViewModel<BaseMviIntent, ?> model, BaseMviIntent intent) { model.inputIntent(intent); }
    public static Object interfaceObserve(IBaseMviViewModel<BaseMviIntent, ?> model,
            IMviViewStateFlowResult<BaseMviIntent> callback, Continuation<? super Unit> continuation) {
        return model.outputIntent(callback, continuation);
    }
}
