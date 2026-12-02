package com.example.duskmvx.catalog.remaining49.network;

import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import com.lzq.dawn.util.network.LocalNetworkPermission;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.RobolectricTestRunner;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 03:25:10
 * @version 待审草稿
 * @description 以Java消费者入口补充系统版本低于阈值时的授权短路断言；未执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 37, manifest = Config.NONE, application = Application.class)
public final class RemainingNetworkContractTest {
    @Test
    public void internalGrantHelperShortCircuitsBelowRuntimeBoundary() {
        Application app = RuntimeEnvironment.getApplication();
        int previousTarget = app.getApplicationInfo().targetSdkVersion;
        boolean previousGrant = ContextCompat.checkSelfPermission(
                app, LocalNetworkPermission.PERMISSION) == PackageManager.PERMISSION_GRANTED;
        try {
            app.getApplicationInfo().targetSdkVersion = 37;
            Shadows.shadowOf(app).denyPermissions(LocalNetworkPermission.PERMISSION);
            assertTrue(LocalNetworkPermission.INSTANCE.isGranted$dawn(app, 36));
        } finally {
            app.getApplicationInfo().targetSdkVersion = previousTarget;
            if (previousGrant) {
                Shadows.shadowOf(app).grantPermissions(LocalNetworkPermission.PERMISSION);
            } else {
                Shadows.shadowOf(app).denyPermissions(LocalNetworkPermission.PERMISSION);
            }
        }
    }
}
