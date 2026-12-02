package com.example.duskmvx.catalog.remaining49.viewinsets;

import android.app.Application;
import com.lzq.dawn.view.DawnLoadingView;
import com.lzq.dawn.view.LoadingView;
import com.lzq.dawn.view.ShapeLoadingView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX 私有候选草稿
 * @author DuskMVX 示例
 * @date 2026-11-30T03:23:37+08:00
 * @version 1.0.0
 * @description 直接引用三个公开伴生类型和实例，不推定其私有常量可调用，尚未编译和执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = Application.class)
public class ViewCompanionsRemaining49DraftTest {
    @Test public void dawnCompanionIsTheDeclaredPublicSingleton() {
        DawnLoadingView.Companion value = DawnLoadingView.Companion;
        assertNotNull(value);
        assertSame(DawnLoadingView.Companion.class, value.getClass());
        assertSame(value, DawnLoadingView.Companion);
    }

    @Test public void compatibilityCompanionIsTheDeclaredPublicSingleton() {
        LoadingView.Companion value = LoadingView.Companion;
        assertNotNull(value);
        assertSame(LoadingView.Companion.class, value.getClass());
        assertSame(value, LoadingView.Companion);
    }

    @Test public void shapeCompanionIsTheDeclaredPublicSingleton() {
        ShapeLoadingView.Companion value = ShapeLoadingView.Companion;
        assertNotNull(value);
        assertSame(ShapeLoadingView.Companion.class, value.getClass());
        assertSame(value, ShapeLoadingView.Companion);
    }
}
