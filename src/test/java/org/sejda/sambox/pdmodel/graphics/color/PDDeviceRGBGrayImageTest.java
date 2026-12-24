/*
 * Copyright 2015 The Apache Software Foundation.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.sejda.sambox.pdmodel.graphics.color;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.util.Random;

import org.junit.Test;

/**
 * The conversion of DeviceRGB and DeviceGray rasters to RGB images reads the samples directly from
 * the byte arrays when it can: these tests make sure the outcome is the same we get going through
 * the generic raster API, for the rasters taking the fast path and for those that don't.
 */
public class PDDeviceRGBGrayImageTest
{
    private static final int WIDTH = 37;
    private static final int HEIGHT = 23;

    @Test
    public void rgbBandedRaster() throws IOException
    {
        assertRGB(fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, WIDTH, HEIGHT, 3,
                new Point(0, 0))));
    }

    @Test
    public void rgbInterleavedRaster() throws IOException
    {
        assertRGB(fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, WIDTH, HEIGHT, 3,
                new Point(0, 0))));
    }

    @Test
    public void rgbInterleavedRasterWithPaddingAndReversedBands() throws IOException
    {
        assertRGB(fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, WIDTH, HEIGHT,
                WIDTH * 4 + 5, 4, new int[] { 2, 1, 0 }, new Point(0, 0))));
    }

    @Test
    public void rgbRasterOfAnImage() throws IOException
    {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
        assertRGB(fill(image.getRaster()));
    }

    @Test
    public void rgbChildRaster() throws IOException
    {
        WritableRaster parent = fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE,
                WIDTH + 10, HEIGHT + 10, 3, new Point(0, 0)));
        assertRGB(parent.createWritableChild(4, 6, WIDTH, HEIGHT, 0, 0, null));
    }

    @Test
    public void rgbUShortRaster() throws IOException
    {
        // not a byte raster, goes through the generic path
        WritableRaster raster = Raster.createInterleavedRaster(DataBuffer.TYPE_USHORT, WIDTH,
                HEIGHT, 3, new Point(0, 0));
        Random random = new Random(7);
        for (int y = 0; y < HEIGHT; y++)
        {
            for (int x = 0; x < WIDTH; x++)
            {
                for (int b = 0; b < 3; b++)
                {
                    raster.setSample(x, y, b, random.nextInt(256));
                }
            }
        }
        assertRGB(raster);
    }

    @Test
    public void rgbSinglePixelAndSingleRow() throws IOException
    {
        assertRGB(fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, 1, 1, 3, new Point(0, 0))));
        assertRGB(fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, WIDTH, 1, 3,
                new Point(0, 0))));
        assertRGB(fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, 1, HEIGHT, 3,
                new Point(0, 0))));
    }

    @Test
    public void grayBandedRaster() throws IOException
    {
        assertGray(fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, WIDTH, HEIGHT, 1,
                new Point(0, 0))));
    }

    @Test
    public void grayInterleavedRasterWithPadding() throws IOException
    {
        assertGray(fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, WIDTH, HEIGHT,
                WIDTH + 3, 1, new int[] { 0 }, new Point(0, 0))));
    }

    @Test
    public void grayChildRaster() throws IOException
    {
        WritableRaster parent = fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, WIDTH + 10,
                HEIGHT + 10, 1, new Point(0, 0)));
        assertGray(parent.createWritableChild(4, 6, WIDTH, HEIGHT, 0, 0, null));
    }

    @Test
    public void grayRasterOfAnImage() throws IOException
    {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_BYTE_GRAY);
        assertGray(fill(image.getRaster()));
    }

    private static WritableRaster fill(WritableRaster raster)
    {
        Random random = new Random(42);
        for (int y = 0; y < raster.getHeight(); y++)
        {
            for (int x = 0; x < raster.getWidth(); x++)
            {
                for (int b = 0; b < raster.getNumBands(); b++)
                {
                    raster.setSample(x, y, b, random.nextInt(256));
                }
            }
        }
        return raster;
    }

    private static void assertRGB(WritableRaster raster) throws IOException
    {
        int width = raster.getWidth();
        int height = raster.getHeight();
        BufferedImage expected = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        expected.setData(raster);

        BufferedImage actual = PDDeviceRGB.INSTANCE.toRGBImage(raster);
        assertEquals(BufferedImage.TYPE_INT_RGB, actual.getType());
        assertSamePixels(expected, actual);
        // and the raw values, alpha bits included
        assertArrayEquals((int[]) expected.getRaster().getDataElements(0, 0, width, height, null),
                (int[]) actual.getRaster().getDataElements(0, 0, width, height, null));
    }

    private static void assertGray(WritableRaster raster) throws IOException
    {
        int width = raster.getWidth();
        int height = raster.getHeight();
        BufferedImage expected = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int gray = raster.getSample(x, y, 0);
                expected.getRaster().setPixel(x, y, new int[] { gray, gray, gray });
            }
        }
        BufferedImage actual = PDDeviceGray.INSTANCE.toRGBImage(raster);
        assertEquals(BufferedImage.TYPE_INT_RGB, actual.getType());
        assertSamePixels(expected, actual);
    }

    private static void assertSamePixels(BufferedImage expected, BufferedImage actual)
    {
        assertEquals(expected.getWidth(), actual.getWidth());
        assertEquals(expected.getHeight(), actual.getHeight());
        int width = expected.getWidth();
        int height = expected.getHeight();
        assertArrayEquals(expected.getRGB(0, 0, width, height, null, 0, width),
                actual.getRGB(0, 0, width, height, null, 0, width));
    }
}
