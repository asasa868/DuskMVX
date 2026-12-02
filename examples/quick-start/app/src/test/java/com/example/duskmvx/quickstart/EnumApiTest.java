package com.example.duskmvx.quickstart;

import com.lzq.dawn.util.image.ImageType;
import com.lzq.dawn.util.network.NetworkType;
import com.lzq.dawn.view.ShapeLoadingView.Shape;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** 九个公开生成成员分别直接调用；固定枚举顺序、非法名称与返回容器行为独立断言。 */
public class EnumApiTest {
    private static final String[] IMAGE_NAMES = {"TYPE_JPG", "TYPE_PNG", "TYPE_GIF", "TYPE_TIFF", "TYPE_BMP", "TYPE_WEBP", "TYPE_ICO", "TYPE_UNKNOWN"};
    private static final String[] NETWORK_NAMES = {"NETWORK_ETHERNET", "NETWORK_WIFI", "NETWORK_5G", "NETWORK_4G", "NETWORK_3G", "NETWORK_2G", "NETWORK_UNKNOWN", "NETWORK_NO"};
    private static final String[] SHAPE_NAMES = {"SHAPE_TRIANGLE", "SHAPE_RECT", "SHAPE_CIRCLE"};

    @Test public void imageValuesAreOrderedAndDefensivelyCopied() {
        ImageType[] values = ImageType.values();
        assertArrayEquals(IMAGE_NAMES, Arrays.stream(values).map(Enum::name).toArray(String[]::new));
        values[0] = ImageType.TYPE_UNKNOWN;
        assertSame(ImageType.TYPE_JPG, ImageType.values()[0]);
    }
    @Test public void imageValueOfAcceptsExactNameAndRejectsUnknownName() {
        assertSame(ImageType.TYPE_PNG, ImageType.valueOf("TYPE_PNG"));
        assertThrows(IllegalArgumentException.class, () -> ImageType.valueOf("png"));
    }
    @Test public void imageEntriesRetainAllNamesAndAreImmutable() {
        assertArrayEquals(IMAGE_NAMES, ImageType.getEntries().stream().map(Enum::name).toArray(String[]::new));
        assertThrows(UnsupportedOperationException.class, () -> ImageType.getEntries().clear());
    }
    @Test public void networkValuesAreOrderedAndDefensivelyCopied() {
        NetworkType[] values = NetworkType.values();
        assertArrayEquals(NETWORK_NAMES, Arrays.stream(values).map(Enum::name).toArray(String[]::new));
        values[0] = NetworkType.NETWORK_NO;
        assertSame(NetworkType.NETWORK_ETHERNET, NetworkType.values()[0]);
    }
    @Test public void networkValueOfAcceptsExactNameAndRejectsUnknownName() {
        assertSame(NetworkType.NETWORK_5G, NetworkType.valueOf("NETWORK_5G"));
        assertThrows(IllegalArgumentException.class, () -> NetworkType.valueOf("5G"));
    }
    @Test public void networkEntriesRetainAllNamesAndAreImmutable() {
        assertArrayEquals(NETWORK_NAMES, NetworkType.getEntries().stream().map(Enum::name).toArray(String[]::new));
        assertThrows(UnsupportedOperationException.class, () -> NetworkType.getEntries().clear());
    }
    @Test public void shapeValuesAreOrderedAndDefensivelyCopied() {
        Shape[] values = Shape.values();
        assertArrayEquals(SHAPE_NAMES, Arrays.stream(values).map(Enum::name).toArray(String[]::new));
        values[0] = Shape.SHAPE_CIRCLE;
        assertSame(Shape.SHAPE_TRIANGLE, Shape.values()[0]);
    }
    @Test public void shapeValueOfAcceptsExactNameAndRejectsUnknownName() {
        assertSame(Shape.SHAPE_RECT, Shape.valueOf("SHAPE_RECT"));
        assertThrows(IllegalArgumentException.class, () -> Shape.valueOf("RECT"));
    }
    @Test public void shapeEntriesRetainAllNamesAndAreImmutable() {
        assertArrayEquals(SHAPE_NAMES, Shape.getEntries().stream().map(Enum::name).toArray(String[]::new));
        assertThrows(UnsupportedOperationException.class, () -> Shape.getEntries().clear());
    }
}
