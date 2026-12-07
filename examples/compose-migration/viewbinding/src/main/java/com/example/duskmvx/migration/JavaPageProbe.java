package com.example.duskmvx.migration;

import com.lzq.dawn.page.PageStateSource;
import com.lzq.dawn.page.PageEffectSource;
import com.lzq.dawn.page.TaskPolicy;

/** 传统消费者实际编译和调用既有公开接口。 */
public final class JavaPageProbe {
    public static void verify(PageStateSource<?> state, PageEffectSource<?> effects) {
        if (state.getState().getValue() == null || effects.getEffects().getReplayCache().size() != 0
                || TaskPolicy.valueOf("LATEST") != TaskPolicy.LATEST) {
            throw new AssertionError("公开接口的运行语义不符");
        }
    }
}
