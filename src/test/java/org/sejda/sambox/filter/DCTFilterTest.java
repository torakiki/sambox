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
package org.sejda.sambox.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.Test;
import org.sejda.sambox.cos.COSDictionary;

public class DCTFilterTest
{
    @Test
    public void swapInPlaceSameAsGeneric()
    {
        // what the JDK JPEG reader returns for RGB images
        BufferedImage image = randomImage(BufferedImage.TYPE_3BYTE_BGR, 41, 17);
        byte[] expected = ((DataBufferByte) DCTFilter.fromBGRtoRGBGeneric(image.getRaster())
                .getDataBuffer()).getData();
        assertTrue(DCTFilter.swapFirstAndLastBand(image.getRaster()));
        assertArrayEquals(expected, ((DataBufferByte) image.getRaster().getDataBuffer()).getData());
    }

    @Test
    public void swapInPlaceSameAsGenericForRGBOrder()
    {
        WritableRaster raster = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 41, 17, 3,
                new Point(0, 0));
        fill(raster);
        byte[] expected = ((DataBufferByte) DCTFilter.fromBGRtoRGBGeneric(raster)
                .getDataBuffer()).getData();
        assertTrue(DCTFilter.swapFirstAndLastBand(raster));
        assertArrayEquals(expected, ((DataBufferByte) raster.getDataBuffer()).getData());
    }

    @Test
    public void rastersThatAreNotPlainAreLeftAlone()
    {
        // padding at the end of the rows
        WritableRaster padded = fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 10, 10,
                34, 3, new int[] { 2, 1, 0 }, new Point(0, 0)));
        assertUntouched(padded);
        // part of a larger raster
        WritableRaster parent = fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 20, 20,
                3, new Point(0, 0)));
        assertUntouched(parent.createWritableChild(2, 2, 10, 10, 0, 0, null));
        // 4 bands
        assertUntouched(fill(Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 10, 10, 4,
                new Point(0, 0))));
        // banded
        assertUntouched(fill(Raster.createBandedRaster(DataBuffer.TYPE_BYTE, 10, 10, 3,
                new Point(0, 0))));
    }

    @Test
    public void decodeRGBJpeg() throws IOException
    {
        BufferedImage image = randomImage(BufferedImage.TYPE_INT_RGB, 64, 48);
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", jpeg);

        // what the JDK decodes, as RGB bytes
        BufferedImage decodedImage = ImageIO.read(new ByteArrayInputStream(jpeg.toByteArray()));
        byte[] expected = new byte[64 * 48 * 3];
        int i = 0;
        for (int y = 0; y < 48; y++)
        {
            for (int x = 0; x < 64; x++)
            {
                int rgb = decodedImage.getRGB(x, y);
                expected[i++] = (byte) (rgb >> 16);
                expected[i++] = (byte) (rgb >> 8);
                expected[i++] = (byte) rgb;
            }
        }

        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        new DCTFilter().decode(new ByteArrayInputStream(jpeg.toByteArray()), decoded,
                new COSDictionary(), 0);
        assertArrayEquals(expected, decoded.toByteArray());
    }

    private static void assertUntouched(WritableRaster raster)
    {
        byte[][] before = ((DataBufferByte) raster.getDataBuffer()).getBankData();
        byte[][] copy = new byte[before.length][];
        for (int i = 0; i < before.length; i++)
        {
            copy[i] = before[i].clone();
        }
        assertFalse(DCTFilter.swapFirstAndLastBand(raster));
        for (int i = 0; i < before.length; i++)
        {
            assertArrayEquals(copy[i], before[i]);
        }
    }

    private static BufferedImage randomImage(int type, int width, int height)
    {
        BufferedImage image = new BufferedImage(width, height, type);
        Random random = new Random(11);
        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        return image;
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
}
