package com.example.duskmvx.catalog.architectureremaining;

import androidx.test.core.app.ApplicationProvider;
import com.example.duskmvx.gradual.ExistingApplication;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.Binding;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.DefaultNetworkApplication;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.MvvmModel;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.PlainMvvmView;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.RootModel;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.RootRepository;
import com.lzq.dawn.base.app.BaseApplication;
import com.lzq.dawn.base.controller.BaseRootViewModel;
import com.lzq.dawn.base.controller.IBaseRootViewModel;
import com.lzq.dawn.base.model.BaseRootRepository;
import com.lzq.dawn.base.model.IBaseRootRepository;
import com.lzq.dawn.base.state.BaseViewState;
import com.lzq.dawn.base.view.IBaseRootView;
import com.lzq.dawn.mvvm.IViewModelResultCallBack;
import com.lzq.dawn.mvvm.v.BaseMvvmView;
import com.lzq.dawn.mvvm.vm.IBaseMvvmViewModel;
import com.lzq.dawn.util.network.NetworkType;
import com.lzq.dawn.util.network.NetworkUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** 精确静态接口接收者和外部构造链。未采用、未编译、没有执行结果。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = ExistingApplication.class)
public class ArchitectureRemainingContractsTest {
    @Test public void rootViewModelInterfaceReturnsItsOwnedRepositoryAndUsesPublicConstructor() {
        RootModel owned = new RootModel();
        BaseRootViewModel<RootRepository> root = owned;
        IBaseRootViewModel<RootRepository> contract = root;

        assertTrue(root instanceof BaseRootViewModel);
        assertTrue(root instanceof IBaseRootViewModel);
        assertEquals(0, owned.createCalls);
        IBaseRootRepository repository = contract.createModel();
        assertSame(owned.repository, repository);
        assertTrue(repository instanceof BaseRootRepository);
        assertTrue(repository instanceof IBaseRootRepository);
        assertEquals(1, owned.createCalls);
    }

    @Test public void rootAndMvvmViewInterfacesCallTheExactFactoriesAndEachInitializationMethod() {
        Binding binding = new Binding(ApplicationProvider.getApplicationContext());
        MvvmModel model = new MvvmModel();
        PlainMvvmView implementation = new PlainMvvmView(binding, model);
        BaseMvvmView<Binding, MvvmModel> view = implementation;
        IBaseRootView root = view;

        assertTrue(view instanceof BaseMvvmView);
        assertTrue(root instanceof IBaseRootView);
        assertSame(binding, view.createBinding());
        assertSame(model, view.createViewModel());
        assertEquals(0, view.getLayoutId());
        root.initView();
        root.initData();
        root.initRequest();
        root.initObserver();
        assertEquals(Arrays.asList("view", "data", "request", "observer"), implementation.events);
        assertTrue(model instanceof IBaseMvvmViewModel);
    }

    @Test public void callbackInterfacesDeliverOriginalPayloadsWithoutBecomingTheSealedMarker() {
        List<Integer> values = new ArrayList<>();
        List<Throwable> failures = new ArrayList<>();
        IViewModelResultCallBack.OnSuccess<Integer> success = values::add;
        IViewModelResultCallBack.OnFailure<Throwable> failure = failures::add;
        IllegalArgumentException original = new IllegalArgumentException("owned-callback-failure");

        success.onSuccess(31);
        success.onSuccess(32);
        failure.onFailure(original);
        assertEquals(Arrays.asList(31, 32), values);
        assertEquals(1, failures.size());
        assertSame(original, failures.get(0));
        assertTrue(success instanceof IViewModelResultCallBack.OnSuccess);
        assertTrue(failure instanceof IViewModelResultCallBack.OnFailure);
        assertFalse(((Object) success) instanceof IViewModelResultCallBack);
        assertFalse(((Object) failure) instanceof IViewModelResultCallBack);
    }

    @Test public void baseApplicationDefaultNetworkHookDoesNotRegisterAnUnstartedApplication() {
        DefaultNetworkApplication owned = new DefaultNetworkApplication();
        BaseApplication application = owned;
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(application));

        application.isNetWorkConnected(true);
        application.isNetWorkConnected(false);
        application.onConnected(NetworkType.NETWORK_WIFI);
        application.onDisconnected();

        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(application));
        assertTrue(application instanceof BaseApplication);
    }

    @Test public void publicErrorCompanionIsTheSamePubliclyReachableSingleton() {
        Object companion = BaseViewState.Error.Companion;

        assertTrue(companion instanceof BaseViewState.Error.Companion);
        assertSame(companion, BaseViewState.Error.Companion);
    }
}
