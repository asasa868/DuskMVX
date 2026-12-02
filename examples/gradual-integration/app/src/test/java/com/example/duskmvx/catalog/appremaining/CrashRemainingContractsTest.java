package com.example.duskmvx.catalog.appremaining;

import android.os.Environment;
import com.lzq.dawn.util.app.CrashInfo;
import com.lzq.dawn.util.app.CrashUtils;
import com.lzq.dawn.util.app.OnCrashListener;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowEnvironment;

import static org.junit.Assert.*;

/** 外部直接调用公开字节码构造器。处理器以空线程验证报告与监听器；致命转发须独立进程证明。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = OwnedAppFixture.RecordingApplication.class)
public final class CrashRemainingContractsTest extends OwnedAppFixture {
    @Test public void crashInfoJavaConstructorRetainsTheExactThrowableAndFixedTime() {
        IllegalStateException failure = ownedFailure("fixed-constructor");

        CrashInfo info = new CrashInfo("2026_11_29-12_34_56", failure);

        assertSame(failure, info.getThrowable());
        String report = info.toString().replace("\r\n", "\n");
        assertTrue(report.startsWith("************* Crash Head ****************\n"));
        assertTrue(report.contains("Time Of Crash      : 2026_11_29-12_34_56\n"));
        assertTrue(report.contains("java.lang.IllegalStateException: fixed-constructor\n"));
        assertTrue(report.contains("\tat consumer.OwnedOperation.execute(OwnedOperation.java:57)"));
    }

    @Test public void stringExtraHeadOverloadPreservesTheFixedKeyAndValueInTheReport() {
        CrashInfo info = new CrashInfo("2026_11_29-12_34_56", null);

        info.addExtraHead("Consumer-Key", "owned-value");

        String report = info.toString().replace("\r\n", "\n");
        assertTrue(report.contains("Consumer-Key       : owned-value\n"));
        assertTrue(report.contains("Time Of Crash      : 2026_11_29-12_34_56\n"));
        assertNull(info.getThrowable());
    }

    @Test public void mapExtraHeadOverloadPreservesBothFixedEntriesAndTheirOrder() {
        CrashInfo info = new CrashInfo("2026_11_29-12_34_56", null);
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("Env", "staged");
        extra.put("Build", "57");

        info.addExtraHead(extra);

        String report = info.toString().replace("\r\n", "\n");
        assertTrue(report.contains("Env                : staged\nBuild              : 57\n"));
        assertNull(info.getThrowable());
    }

    @Test public void noArgumentCrashInitializerWritesTheOwnedDefaultInternalReport() throws Exception {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED);
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            CrashUtils.INSTANCE.init();

            invokeOwnedReport(previous, ownedFailure("no-argument"));
            String report = readReport(onlyCrashFile(new File(app.getFilesDir(), "crash")));
            assertTrue(report.contains("java.lang.IllegalStateException: no-argument\n"));
            assertTrue(report.contains("\tat consumer.OwnedOperation.execute(OwnedOperation.java:57)"));
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test public void fileCrashInitializerWritesOnlyInsideTheExplicitOwnedDirectory() throws Exception {
        File directory = new File(app.ownedRoot(), "crash-file");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            CrashUtils.INSTANCE.init(directory);

            invokeOwnedReport(previous, ownedFailure("file-argument"));
            String report = readReport(onlyCrashFile(directory));
            assertTrue(report.contains("java.lang.IllegalStateException: file-argument\n"));
            assertFalse(new File(app.getFilesDir(), "crash").exists());
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test public void stringCrashInitializerUsesTheExplicitPathWithoutATrailingSeparator() throws Exception {
        File directory = new File(app.ownedRoot(), "crash-string");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            CrashUtils.INSTANCE.init(directory.getAbsolutePath());

            invokeOwnedReport(previous, ownedFailure("string-argument"));
            String report = readReport(onlyCrashFile(directory));
            assertTrue(report.contains("java.lang.IllegalStateException: string-argument\n"));
            assertFalse(new File(app.getFilesDir(), "crash").exists());
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test public void listenerCrashInitializerReportsTheExactThrowableOnce() throws Exception {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED);
        List<CrashInfo> observed = new ArrayList<>();
        OnCrashListener listener = observed::add;
        IllegalStateException failure = ownedFailure("listener-argument");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            CrashUtils.INSTANCE.init(listener);

            invokeOwnedReport(previous, failure);
            assertEquals(1, observed.size());
            assertSame(failure, observed.get(0).getThrowable());
            assertTrue(readReport(onlyCrashFile(new File(app.getFilesDir(), "crash")))
                    .contains("java.lang.IllegalStateException: listener-argument\n"));
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test public void fileAndListenerCrashInitializerWritesAndNotifiesTheSameOwnedFailure() throws Exception {
        File directory = new File(app.ownedRoot(), "crash-file-listener");
        List<CrashInfo> observed = new ArrayList<>();
        OnCrashListener listener = observed::add;
        IllegalStateException failure = ownedFailure("file-listener-argument");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            CrashUtils.INSTANCE.init(directory, listener);

            invokeOwnedReport(previous, failure);
            assertEquals(1, observed.size());
            assertSame(failure, observed.get(0).getThrowable());
            assertTrue(readReport(onlyCrashFile(directory)).contains("java.lang.IllegalStateException: file-listener-argument\n"));
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test public void stringAndListenerCrashInitializerAcceptsTheExplicitTrailingSeparator() throws Exception {
        File directory = new File(app.ownedRoot(), "crash-string-listener");
        List<CrashInfo> observed = new ArrayList<>();
        OnCrashListener listener = observed::add;
        IllegalStateException failure = ownedFailure("string-listener-argument");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            CrashUtils.INSTANCE.init(directory.getAbsolutePath() + File.separator, listener);

            invokeOwnedReport(previous, failure);
            assertEquals(1, observed.size());
            assertSame(failure, observed.get(0).getThrowable());
            assertTrue(readReport(onlyCrashFile(directory)).contains("java.lang.IllegalStateException: string-listener-argument\n"));
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test public void crashListenerInterfaceReceivesTheProvidedInfoAndNullableBoundary() {
        CrashInfo info = new CrashInfo("2026_11_29-12_34_56", null);
        List<CrashInfo> observed = new ArrayList<>();
        OnCrashListener listener = observed::add;

        listener.onCrash(info);
        listener.onCrash(null);

        assertEquals(2, observed.size());
        assertSame(info, observed.get(0));
        assertNull(observed.get(1));
    }

    /** 堆栈报告使用宿主换行符，按逻辑行核对完整报告。 */
    private static String readReport(File file) throws java.io.IOException {
        return read(file).replace("\r\n", "\n");
    }

    private static IllegalStateException ownedFailure(String message) {
        IllegalStateException failure = new IllegalStateException(message);
        failure.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("consumer.OwnedOperation", "execute", "OwnedOperation.java", 57)
        });
        return failure;
    }

    private static void invokeOwnedReport(Thread.UncaughtExceptionHandler previous, Throwable failure) {
        Thread.UncaughtExceptionHandler installed = Thread.getDefaultUncaughtExceptionHandler();
        assertNotNull(installed);
        assertNotSame(previous, installed);
        installed.uncaughtException(null, failure);
    }

    private static File onlyCrashFile(File directory) {
        assertTrue(directory.isDirectory());
        File[] reports = directory.listFiles((parent, name) -> name.endsWith(".txt"));
        assertNotNull(reports);
        assertEquals(1, reports.length);
        assertTrue(reports[0].getName().matches("[0-9]{4}_[0-9]{2}_[0-9]{2}-[0-9]{2}_[0-9]{2}_[0-9]{2}\\.txt"));
        return reports[0];
    }
}
