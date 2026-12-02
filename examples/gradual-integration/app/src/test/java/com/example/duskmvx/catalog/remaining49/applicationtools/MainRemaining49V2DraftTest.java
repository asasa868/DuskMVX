package com.example.duskmvx.catalog.remaining49.applicationtools;

import com.lzq.dawn.MainKt;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * @projectName DuskMVX 私有剩余入口草稿
 * @author DuskMVX 示例
 * @date 2026-11-30T00:00:00+08:00
 * @version 1.0.0
 * @description 真实调用 MainKt.main，受控捕获 UTF-8 stdout 并按顺序核对三行固定输出。
 */
public final class MainRemaining49V2DraftTest {
    @Test(timeout = 10000L)
    public void mainPrintsAllThreePairsInOrder() throws Exception {
        PrintStream originalOut = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream captured = new PrintStream(bytes, true, StandardCharsets.UTF_8.name());
        try {
            System.setOut(captured);
            MainKt.main();
            String actual = bytes.toString(StandardCharsets.UTF_8.name()).replace("\r\n", "\n");
            String expected =
                    "------(Server A list 1, Async data from Server A list 1)-------\n"
                            + "------(from Async data from Server A list 1, Async data from from Async data from Server A list 1)-------\n"
                            + "------(from Async data from from Async data from Server A list 1, Async data from from Async data from from Async data from Server A list 1)-------\n";
            assertEquals(expected, actual);
        } finally {
            System.setOut(originalOut);
            captured.close();
        }
    }
}
