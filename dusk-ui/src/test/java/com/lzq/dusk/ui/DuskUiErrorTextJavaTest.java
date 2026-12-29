package com.lzq.dusk.ui;

import android.app.Application;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "zh-rCN")
public class DuskUiErrorTextJavaTest {
    @Test
    public void staticResolveAcceptsJavaStringKey() {
        Application application = ApplicationProvider.getApplicationContext();

        assertEquals(
                "请提供图片描述",
                DuskUiErrorText.resolve(application, "dusk_ui_error_gallery_provide_image_description")
        );
    }
}
