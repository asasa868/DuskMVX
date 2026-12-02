package com.example.duskmvx.catalog.javaextras;

import android.app.Application;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.convert.ConvertUtils;
import com.lzq.dawn.util.encode.EncodeUtils;
import com.lzq.dawn.util.file.FileIOUtils;
import com.lzq.dawn.util.file.FileUtils;
import com.lzq.dawn.util.file.SDCardInfo;
import com.lzq.dawn.util.time.TimeUtils;
import com.lzq.dawn.util.zip.ZipUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * @projectName DuskMVX
 * @version 1.0.0候选
 * @description 由独立Java消费者验证文件、转换、时间与压缩工具的实际重载。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
public final class JavaFileExtrasCatalogTest {
    private static final Charset UTF_8 = StandardCharsets.UTF_8;

    @Before
    public void initializePublishedConsumer() {
        DawnBridge.INSTANCE.init(RuntimeEnvironment.getApplication(), true);
    }

    @Test
    public void fileIoJavaOverloadsReadAndWriteOwnedFiles() throws IOException {
        File root = newRoot();
        File source = write(root, "lines.txt", "alpha\nbeta\ngamma\n");

        assertArrayEquals("alpha\nbeta\ngamma\n".getBytes(UTF_8), FileIOUtils.INSTANCE.readFile2BytesByStream(source));
        assertEquals(Arrays.asList("alpha", "beta", "gamma"), FileIOUtils.INSTANCE.readFile2List(source));
        assertEquals(Arrays.asList("beta", "gamma"), FileIOUtils.INSTANCE.readFile2List(source, 2));
        assertEquals(Collections.singletonList("beta"), FileIOUtils.INSTANCE.readFile2List(source, 2, 2));
        assertNull(FileIOUtils.INSTANCE.readFile2List(source, 4, 2));
        assertEquals("alpha\nbeta\ngamma\n", FileIOUtils.INSTANCE.readFile2String(source));
        assertNull(FileIOUtils.INSTANCE.readFile2BytesByStream(new File(root, "missing.bin")));

        File bytes = new File(root, "bytes.bin");
        assertTrue(FileIOUtils.INSTANCE.writeFileFromBytesByStream(bytes, new byte[] {65, 66}));
        assertArrayEquals(new byte[] {65, 66}, Files.readAllBytes(bytes.toPath()));
        assertTrue(FileIOUtils.INSTANCE.writeFileFromBytesByStream(bytes, new byte[] {67}, true));
        assertArrayEquals(new byte[] {65, 66, 67}, Files.readAllBytes(bytes.toPath()));
        assertFalse(FileIOUtils.INSTANCE.writeFileFromBytesByStream(new File(root, "null-bytes.bin"), null));

        File stream = new File(root, "stream.bin");
        ClosingInputStream overwrite = new ClosingInputStream(new byte[] {68, 69});
        assertTrue(FileIOUtils.INSTANCE.writeFileFromIS(stream, overwrite));
        assertTrue(overwrite.closed);
        assertArrayEquals(new byte[] {68, 69}, Files.readAllBytes(stream.toPath()));
        ClosingInputStream append = new ClosingInputStream(new byte[] {70});
        assertTrue(FileIOUtils.INSTANCE.writeFileFromIS(stream, append, true));
        assertTrue(append.closed);
        assertArrayEquals(new byte[] {68, 69, 70}, Files.readAllBytes(stream.toPath()));

        File text = new File(root, "text.txt");
        assertTrue(FileIOUtils.INSTANCE.writeFileFromString(text, "catalog text"));
        assertEquals("catalog text", new String(Files.readAllBytes(text.toPath()), Charset.defaultCharset()));
    }

    @Test
    public void fileUtilsJavaOverloadsCopyFilterListAndMoveInsideOwnedRoot() throws IOException {
        File root = newRoot();
        File alpha = write(root, "alpha.txt", "A");
        write(root, "beta.bin", "B");
        File nested = new File(root, "nested");
        assertTrue(nested.mkdirs());
        write(nested, "child.txt", "C");

        assertEquals(Arrays.asList("alpha.txt", "beta.bin", "nested"), fileNames(FileUtils.INSTANCE.listFilesInDir(root)));
        assertEquals(Arrays.asList("alpha.txt", "beta.bin", "child.txt", "nested"),
                fileNames(FileUtils.INSTANCE.listFilesInDir(root, true)));
        assertEquals(Arrays.asList("alpha.txt", "beta.bin", "nested"),
                fileNames(FileUtils.INSTANCE.listFilesInDir(root.getAbsolutePath())));
        assertEquals(Collections.singletonList("alpha.txt"),
                fileNames(FileUtils.INSTANCE.listFilesInDirWithFilter(root, (FileFilter) file -> file.getName().endsWith(".txt"))));
        assertEquals(Arrays.asList("alpha.txt", "child.txt"),
                fileNames(FileUtils.INSTANCE.listFilesInDirWithFilter(root,
                        (FileFilter) file -> file.getName().endsWith(".txt"), true)));

        File copy = new File(root, "copy.txt");
        assertTrue(FileUtils.INSTANCE.copy(alpha, copy));
        assertEquals("A", new String(Files.readAllBytes(copy.toPath()), UTF_8));
        assertTrue(alpha.isFile());
        assertFalse(FileUtils.INSTANCE.copy(null, new File(root, "null-copy.txt")));

        File moved = new File(root, "moved.txt");
        assertTrue(FileUtils.INSTANCE.move(alpha, moved));
        assertFalse(alpha.exists());
        assertEquals("A", new String(Files.readAllBytes(moved.toPath()), UTF_8));
        assertFalse(FileUtils.INSTANCE.move(null, new File(root, "null-move.txt")));
    }

    @Test
    public void sdCardInfoJavaVisibleConstructorPreservesPathAndState() throws IOException {
        File root = newRoot();
        File mounted = new File(root, "mounted-volume");
        assertTrue(mounted.mkdirs());

        SDCardInfo info = new SDCardInfo(mounted.getAbsolutePath(), "mounted", true);

        assertEquals(mounted.getAbsolutePath(), info.path);
        assertEquals("mounted", info.state);
        assertTrue(info.toString().contains("isRemovable = true"));
    }

    @Test
    public void convertUtilsJavaOverloadsUseFixedHexUtf8AndLines() {
        assertEquals("00AB", ConvertUtils.bytes2HexString(new byte[] {0, (byte) 0xab}));
        assertArrayEquals("Aé".getBytes(UTF_8), ConvertUtils.string2Bytes("Aé"));
        assertNull(ConvertUtils.string2Bytes(null));
        assertEquals("", ConvertUtils.bytes2HexString(null));

        ClosingInputStream input = new ClosingInputStream("alpha\nbeta\n".getBytes(UTF_8));
        assertEquals(Arrays.asList("alpha", "beta"), ConvertUtils.inputStream2Lines(input));
        assertTrue(input.closed);
    }

    @Test
    public void encodeUtilsJavaOverloadsPreserveFormEncodingAndUtf8() {
        assertEquals("a+b", EncodeUtils.INSTANCE.urlEncode("a b"));
        assertEquals("a b", EncodeUtils.INSTANCE.urlDecode("a%20b"));
        assertEquals("中+A", EncodeUtils.INSTANCE.urlDecode("%E4%B8%AD%2BA"));
        assertEquals("", EncodeUtils.INSTANCE.urlEncode(""));
        assertEquals("", EncodeUtils.INSTANCE.urlDecode(""));
    }

    @Test
    public void timeUtilsJavaOverloadsRoundTripEpochAndNullMillisInput() {
        String epoch = TimeUtils.INSTANCE.millis2String(0L);
        assertTrue(epoch.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"));
        assertEquals(0L, TimeUtils.INSTANCE.string2Millis(epoch));
        assertEquals(new Date(0L), TimeUtils.INSTANCE.string2Date(epoch));
        assertEquals(epoch, TimeUtils.INSTANCE.date2String(new Date(0L)));
        assertEquals(0L, TimeUtils.INSTANCE.string2Millis(null));
        assertNull(TimeUtils.INSTANCE.string2Date(null));
    }

    @Test
    public void zipUtilsJavaOverloadsCreateReadableArchivesWithinOwnedRoot() throws IOException {
        File root = newRoot();
        File alpha = write(root, "alpha.txt", "A");
        File singleArchive = new File(root, "single.zip");
        assertTrue(ZipUtils.INSTANCE.zipFile(alpha, singleArchive));
        try (ZipFile archive = new ZipFile(singleArchive)) {
            ZipEntry entry = archive.getEntry("alpha.txt");
            assertTrue(entry != null);
            assertArrayEquals(new byte[] {65}, readAll(archive.getInputStream(entry)));
        }

        File beta = write(root, "beta.txt", "BC");
        File batchArchive = new File(root, "batch.zip");
        assertTrue(ZipUtils.INSTANCE.zipFiles(Arrays.asList(alpha, beta), batchArchive));
        try (ZipFile archive = new ZipFile(batchArchive)) {
            assertEquals(Arrays.asList("alpha.txt", "beta.txt"), zipEntryNames(archive));
            assertArrayEquals(new byte[] {65}, readAll(archive.getInputStream(archive.getEntry("alpha.txt"))));
            assertArrayEquals(new byte[] {66, 67}, readAll(archive.getInputStream(archive.getEntry("beta.txt"))));
        }
        assertFalse(ZipUtils.INSTANCE.zipFile((File) null, (File) null));
        File emptyArchive = new File(root, "empty.zip");
        assertTrue(ZipUtils.INSTANCE.zipFiles(Collections.<File>emptyList(), emptyArchive));
        try (ZipFile archive = new ZipFile(emptyArchive)) {
            assertEquals(0, archive.size());
        }
    }

    private static File newRoot() {
        File root = new File("build/reports/java-extras/fixtures", UUID.randomUUID().toString()).getAbsoluteFile();
        if (!root.mkdirs()) {
            throw new IllegalStateException("无法创建本用例专属临时目录：" + root);
        }
        return root;
    }

    private static File write(File parent, String name, String content) throws IOException {
        File file = new File(parent, name);
        Files.write(file.toPath(), content.getBytes(UTF_8));
        return file;
    }

    private static List<String> fileNames(List<File> files) {
        List<String> names = new ArrayList<>();
        for (File file : files) {
            names.add(file.getName());
        }
        Collections.sort(names);
        return names;
    }

    private static List<String> zipEntryNames(ZipFile archive) {
        List<String> names = new ArrayList<>();
        java.util.Enumeration<? extends ZipEntry> entries = archive.entries();
        while (entries.hasMoreElements()) {
            names.add(entries.nextElement().getName());
        }
        Collections.sort(names);
        return names;
    }

    private static byte[] readAll(java.io.InputStream input) throws IOException {
        try (java.io.InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[64];
            int size;
            while ((size = stream.read(buffer)) != -1) {
                output.write(buffer, 0, size);
            }
            return output.toByteArray();
        }
    }

    private static final class ClosingInputStream extends ByteArrayInputStream {
        private boolean closed;

        private ClosingInputStream(byte[] bytes) {
            super(bytes);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }
}
