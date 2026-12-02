package com.example.duskmvx.catalog.architectureremaining;

import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.RootActivity;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.tools.EventBusUtils;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** 观察正常创建时由公开运行时注解触发的同一宿主注册，不申领销毁证明。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class RegisterEventBusCreationEvidenceTest {
    private ActivityController<RootActivity> ownedController;

    @Before
    public void initializePublicBridge() {
        DawnBridge.INSTANCE.init(RuntimeEnvironment.getApplication(), true);
    }

    @Test
    public void normalCreationRegistersTheSameAnnotatedHost() {
        ActivityController<RootActivity> controller = Robolectric.buildActivity(RootActivity.class).setup();
        ownedController = controller;
        RootActivity host = controller.get();
        Assert.assertTrue(EventBusUtils.INSTANCE.isRegistered(host));
    }

    @After
    public void releaseOwnedController() {
        if (ownedController != null) {
            ownedController.pause().stop().destroy();
            ownedController = null;
        }
    }
}
