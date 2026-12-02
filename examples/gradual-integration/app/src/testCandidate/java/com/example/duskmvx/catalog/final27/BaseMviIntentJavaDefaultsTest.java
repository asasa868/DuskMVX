package com.example.duskmvx.catalog.final27;

import com.lzq.dawn.base.state.BaseViewState;
import com.lzq.dawn.mvi.view.i.BaseMviIntent;
import org.junit.Test;

import static org.junit.Assert.assertSame;

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T21:10:00+08:00
 * @version 1.0.0
 * @description BaseMviIntent Java 无参构造的默认状态消费者示例。
 *
 * 前置条件：纯 JVM。
 * 限制：仅验证默认状态实例，不覆盖自定义状态写入。
 */
public class BaseMviIntentJavaDefaultsTest {
    @Test
    public void javaNoArgConstructorDefaultsToDefaultState() {
        BaseMviIntent intent = new BaseMviIntent();
        assertSame(BaseViewState.Default.INSTANCE, intent.getMViewState());
    }
}
