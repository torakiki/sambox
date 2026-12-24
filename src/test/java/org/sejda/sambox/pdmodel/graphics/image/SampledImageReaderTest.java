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
package org.sejda.sambox.pdmodel.graphics.image;

import static org.junit.Assert.assertEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

import org.junit.Test;
import org.sejda.sambox.pdmodel.graphics.color.PDColorSpace;
import org.sejda.sambox.pdmodel.graphics.color.PDDeviceGray;
import org.sejda.sambox.pdmodel.graphics.color.PDDeviceRGB;

public class SampledImageReaderTest
{
    private static final int WIDTH = 31;
    private static final int HEIGHT = 19;

    @Test
    public void rgb8Bit() throws IOException
    {
        byte[] samples = randomSamples(WIDTH * HEIGHT * 3);
        assertPixels(samples, 3, image(samples, PDDeviceRGB.INSTANCE));
    }

    @Test
    public void gray8Bit() throws IOException
    {
        byte[] samples = randomSamples(WIDTH * HEIGHT);
        assertPixels(samples, 1, image(samples, PDDeviceGray.INSTANCE));
    }

    @Test
    public void rgb8BitMissingSamplesAreSetToMax() throws IOException
    {
        // cut in the middle of a pixel: its red is there, green and blue are missing
        for (int length : new int[] { WIDTH * 5 * 3 + 1, WIDTH * 5 * 3 + 2, WIDTH * 5 * 3, 1, 0 })
        {
            byte[] samples = randomSamples(length);
            if (length == 0)
            {
                // an empty stream is rejected before getting to the samples
                continue;
            }
            byte[] expected = Arrays.copyOf(samples, WIDTH * HEIGHT * 3);
            Arrays.fill(expected, length, expected.length, (byte) 0xFF);
            assertPixels(expected, 3, image(samples, PDDeviceRGB.INSTANCE));
        }
    }

    @Test
    public void gray8BitMissingSamplesAreSetToMax() throws IOException
    {
        byte[] samples = randomSamples(WIDTH * 7 + 3);
        byte[] expected = Arrays.copyOf(samples, WIDTH * HEIGHT);
        Arrays.fill(expected, samples.length, expected.length, (byte) 0xFF);
        assertPixels(expected, 1, image(samples, PDDeviceGray.INSTANCE));
    }

    @Test
    public void rgb8BitExtraSamplesAreIgnored() throws IOException
    {
        byte[] samples = randomSamples(WIDTH * HEIGHT * 3 + 50);
        assertPixels(samples, 3, image(samples, PDDeviceRGB.INSTANCE));
    }

    private static BufferedImage image(byte[] samples, PDColorSpace colorSpace) throws IOException
    {
        return new PDImageXObject(new ByteArrayInputStream(samples), null, WIDTH, HEIGHT, 8,
                colorSpace).getImage();
    }

    private static byte[] randomSamples(int length)
    {
        byte[] samples = new byte[length];
        new Random(3).nextBytes(samples);
        return samples;
    }

    private static void assertPixels(byte[] samples, int components, BufferedImage image)
    {
        assertEquals(WIDTH, image.getWidth());
        assertEquals(HEIGHT, image.getHeight());
        for (int y = 0; y < HEIGHT; y++)
        {
            for (int x = 0; x < WIDTH; x++)
            {
                int i = (y * WIDTH + x) * components;
                int r = samples[i] & 0xFF;
                int g = components == 3 ? samples[i + 1] & 0xFF : r;
                int b = components == 3 ? samples[i + 2] & 0xFF : r;
                assertEquals("pixel " + x + "," + y, (r << 16) | (g << 8) | b,
                        image.getRGB(x, y) & 0xFFFFFF);
            }
        }
    }
}
