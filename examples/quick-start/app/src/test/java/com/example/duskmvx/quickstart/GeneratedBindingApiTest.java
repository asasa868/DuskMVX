package com.example.duskmvx.quickstart;

import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dawn.databinding.DawnLayoutDialogBinding;
import com.lzq.dawn.databinding.DawnLoadViewBinding;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** 公开AAR内生成的ViewBinding同样是消费者入口；真实inflate/bind并核对挂载和字段身份。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = QuickStartApplication.class)
public class GeneratedBindingApiTest {
    @Test public void dialogBindingSupportsBothInflatersAttachAndRebinding() {
        LayoutInflater inflater = LayoutInflater.from(ApplicationProvider.getApplicationContext());
        FrameLayout parent = new FrameLayout(inflater.getContext());
        DawnLayoutDialogBinding standalone = DawnLayoutDialogBinding.inflate(inflater);
        assertNull(standalone.getRoot().getParent());
        DawnLayoutDialogBinding detached = DawnLayoutDialogBinding.inflate(inflater, parent, false);
        assertEquals(0, parent.getChildCount());
        assertNull(detached.getRoot().getParent());
        DawnLayoutDialogBinding attached = DawnLayoutDialogBinding.inflate(inflater, parent, true);
        try {
            assertSame(parent, attached.getRoot().getParent());
            assertSame(attached.getRoot(), parent.getChildAt(0));
            assertSame(attached.getRoot().findViewById(com.lzq.dawn.R.id.dawn_loading_view), attached.dawnLoadingView);
            DawnLayoutDialogBinding rebound = DawnLayoutDialogBinding.bind(attached.getRoot());
            assertSame(attached.getRoot(), rebound.getRoot());
            assertSame(attached.dawnLoadingView, rebound.dawnLoadingView);
            rebound.dawnLoadingView.setLoadingText("绑定文本");
            assertEquals("绑定文本", attached.dawnLoadingView.getLoadingText().toString());
        } finally { parent.removeAllViews(); }
    }

    @Test public void mergeBindingUsesSuppliedParentAndMatchesEachPublicField() {
        LayoutInflater inflater = LayoutInflater.from(ApplicationProvider.getApplicationContext());
        FrameLayout parent = new FrameLayout(inflater.getContext());
        DawnLoadViewBinding binding = DawnLoadViewBinding.inflate(inflater, parent);
        try {
            assertSame(parent, binding.getRoot());
            assertEquals(3, parent.getChildCount());
            assertSame(parent.findViewById(com.lzq.dawn.R.id.dawn_loading_dialog), binding.dawnLoadingDialog);
            assertSame(parent.findViewById(com.lzq.dawn.R.id.dawn_iv_indication), binding.dawnIvIndication);
            assertSame(parent.findViewById(com.lzq.dawn.R.id.dawn_tv_prompt), binding.dawnTvPrompt);
            binding.dawnTvPrompt.setText("绑定后的提示");
            binding.dawnTvPrompt.setVisibility(View.VISIBLE);
            DawnLoadViewBinding rebound = DawnLoadViewBinding.bind(parent);
            assertSame(parent, rebound.getRoot());
            assertSame(binding.dawnLoadingDialog, rebound.dawnLoadingDialog);
            assertSame(binding.dawnIvIndication, rebound.dawnIvIndication);
            assertSame(binding.dawnTvPrompt, rebound.dawnTvPrompt);
            assertEquals("绑定后的提示", rebound.dawnTvPrompt.getText().toString());
            assertEquals(View.VISIBLE, rebound.dawnTvPrompt.getVisibility());
        } finally { parent.removeAllViews(); }
    }
}
