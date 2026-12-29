package com.lzq.dusk.core.i18n;

import android.app.Application;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dusk.storage.crypto.DuskCryptoException;
import com.lzq.dusk.work.runtime.DuskWorkException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "zh-rCN")
public class DuskErrorTextJavaTest {
    @Test
    public void staticResolveAndExceptionGettersAreCallableFromJava() {
        Application application = ApplicationProvider.getApplicationContext();

        assertEquals(
                "缺少权限：CAMERA",
                DuskErrorText.resolve(application, "dusk_error_camera_missing_permission", "CAMERA")
        );

        DuskWorkException work = new DuskWorkException("自定义", null);
        assertEquals("dusk_error_work_failed", work.getErrorKey());
        assertEquals("后台任务失败", work.localizedMessage(application));

        DuskCryptoException.KeysetUnavailable keyset = new DuskCryptoException.KeysetUnavailable();
        assertEquals("dusk_error_crypto_encryption_keyset_unavailable", keyset.getErrorKey());
        assertEquals("加密密钥集不可用", keyset.localizedMessage(application));
    }
}
