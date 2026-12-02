package com.example.duskmvx.catalog.componentsremaining;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import com.lzq.dawn.util.components.intent.IntentUtils;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** 只构造意图，不发出安装、拨号、关机或分享请求。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class IntentRemainingApiTest extends OwnedComponentFixture {
    private static final String TARGET_PACKAGE = "com.example.components.target";
    private static final String TARGET_CLASS = "com.example.components.target.EntryActivity";

    @Test public void publicIntentTypeCreatesTheFixedTextChooser() throws Exception {
        IntentUtils utils = IntentUtils.INSTANCE;
        Intent actual = utils.getShareTextIntent("type proof");
        assertEquals("com.lzq.dawn.util.components.intent.IntentUtils", utils.getClass().getName());
        assertEquals(Intent.ACTION_CHOOSER, actual.getAction());
        Intent nested = actual.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(nested);
        assertEquals("type proof", nested.getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void callIntentRetainsEncodedNumberAndNewTaskWithoutStartingIt() throws Exception {
        Intent actual = IntentUtils.getCallIntent("+15550102000");
        assertEquals("android.intent.action.CALL", actual.getAction());
        assertEquals(Uri.parse("tel:%2B15550102000"), actual.getData());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
        assertNull(actual.getComponent());
        assertNull(actual.getExtras());
    }

    @Test public void installUriUsesExactMimeGrantAndNullableInput() throws Exception {
        Uri supplied = Uri.parse("content://consumer.example/packages/update.apk");
        Intent actual = IntentUtils.getInstallAppIntent(supplied);
        assertNotNull(actual);
        assertEquals(Intent.ACTION_VIEW, actual.getAction());
        assertEquals(Uri.parse("content://consumer.example/packages/update.apk"), actual.getData());
        assertEquals("application/vnd.android.package-archive", actual.getType());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION, actual.getFlags());
        assertNull(IntentUtils.getInstallAppIntent((Uri) null));
    }





    @Test public void detailsOverloadsPreserveThePackageAndControlOnlyNewTask() throws Exception {
        Intent defaultTask = IntentUtils.INSTANCE.getLaunchAppDetailsSettingsIntent(TARGET_PACKAGE);
        Intent newTask = IntentUtils.getLaunchAppDetailsSettingsIntent(TARGET_PACKAGE, true);
        Intent explicitSameTask = IntentUtils.getLaunchAppDetailsSettingsIntent(TARGET_PACKAGE, false);
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, defaultTask.getAction());
        assertEquals(Uri.parse("package:com.example.components.target"), defaultTask.getData());
        assertEquals(0, defaultTask.getFlags());
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, newTask.getAction());
        assertEquals(Uri.parse("package:com.example.components.target"), newTask.getData());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, newTask.getFlags());
        assertEquals(0, explicitSameTask.getFlags());
        assertNull(explicitSameTask.getExtras());
    }

    @Test public void launchIntentUsesOneControlledLauncherAndReturnsNullWhenMissing() throws Exception {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(TARGET_PACKAGE);
        ComponentName expected = registerOwnedResolver(query, TARGET_CLASS);
        assertEquals(1, application.getPackageManager().queryIntentActivities(query, 0).size());
        Intent actual = IntentUtils.getLaunchAppIntent(TARGET_PACKAGE);
        assertNotNull(actual);
        assertEquals(expected, actual.getComponent());
        assertEquals(Intent.ACTION_MAIN, actual.getAction());
        assertEquals(java.util.Collections.singleton(Intent.CATEGORY_LAUNCHER), actual.getCategories());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
        assertNull(IntentUtils.getLaunchAppIntent("com.example.components.missing"));
    }

    @Test public void availabilityReadsTheControlledResolverAndRejectsAnUnregisteredAction() throws Exception {
        Intent available = new Intent("com.example.components.action.AVAILABLE").addCategory(Intent.CATEGORY_DEFAULT);
        registerOwnedResolver(available, TARGET_CLASS);
        assertEquals(1, application.getPackageManager().queryIntentActivities(available, PackageManager.MATCH_DEFAULT_ONLY).size());
        assertTrue(IntentUtils.isIntentAvailable(available));
        assertFalse(IntentUtils.isIntentAvailable(new Intent("com.example.components.action.MISSING")));
    }

    @Test public void shareImageUriPreservesPayloadReadGrantAndNewTask() throws Exception {
        Uri supplied = Uri.parse("content://consumer.example/images/alpha.png");
        Intent chooser = IntentUtils.INSTANCE.getShareImageIntent(supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Uri.parse("content://consumer.example/images/alpha.png"), share.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }





    @Test public void shareImageUrisPreservesPayloadReadGrantAndNewTask() throws Exception {
        ArrayList<Uri> supplied = new ArrayList<>(Arrays.asList(Uri.parse("content://consumer.example/images/alpha.png"), Uri.parse("content://consumer.example/images/beta.png")));
        Intent chooser = IntentUtils.INSTANCE.getShareImageIntent(supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Arrays.asList(Uri.parse("content://consumer.example/images/alpha.png"), Uri.parse("content://consumer.example/images/beta.png")), share.<Uri>getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }









    @Test public void shareTextImageUrisPreservesPayloadReadGrantAndNewTask() throws Exception {
        ArrayList<Uri> supplied = new ArrayList<>(Arrays.asList(Uri.parse("content://consumer.example/images/alpha.png"), Uri.parse("content://consumer.example/images/beta.png")));
        Intent chooser = IntentUtils.INSTANCE.getShareTextImageIntent("fixed caption", supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("fixed caption", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Arrays.asList(Uri.parse("content://consumer.example/images/alpha.png"), Uri.parse("content://consumer.example/images/beta.png")), share.<Uri>getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }





    @Test public void uninstallIntentContainsOnlyThePackageRequestAndNewTask() throws Exception {
        Intent actual = IntentUtils.getUninstallAppIntent(TARGET_PACKAGE);
        assertEquals(Intent.ACTION_DELETE, actual.getAction());
        assertEquals(Uri.parse("package:com.example.components.target"), actual.getData());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
        assertNull(actual.getComponent());
        assertNull(actual.getExtras());
    }

    @Test public void shutdownIntentIsOnlyARequestWithConfirmationDisabled() throws Exception {
        Intent actual = IntentUtils.INSTANCE.getShutdownIntent();
        assertEquals("com.android.internal.intent.action.REQUEST_SHUTDOWN", actual.getAction());
        assertFalse(actual.getBooleanExtra("android.intent.extra.KEY_CONFIRM", true));
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
        assertNull(actual.getComponent());
        assertNull(actual.getData());
    }
}
