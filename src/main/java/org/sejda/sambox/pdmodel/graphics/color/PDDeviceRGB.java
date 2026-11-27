/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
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

import org.sejda.sambox.cos.COSName;

import java.awt.image.BufferedImage;
import java.awt.image.ComponentSampleModel;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.awt.image.WritableRaster;
import java.io.IOException;

/**
 * Colours in the DeviceRGB colour space are specified according to the additive RGB
 * (red-green-blue) colour model.
 *
 * @author Ben Litchfield
 * @author John Hewson
 */
public final class PDDeviceRGB extends PDDeviceColorSpace
{
    /**
     * This is the single instance of this class.
     */
    public static final PDDeviceRGB INSTANCE = new PDDeviceRGB();

    private final PDColor initialColor = new PDColor(new float[] { 0, 0, 0 }, this);

    private PDDeviceRGB()
    {
    }

    @Override
    public String getName()
    {
        return COSName.DEVICERGB.getName();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getNumberOfComponents()
    {
        return 3;
    }

    @Override
    public float[] getDefaultDecode(int bitsPerComponent)
    {
        return new float[] { 0, 1, 0, 1, 0, 1 };
    }

    @Override
    public PDColor getInitialColor()
    {
        return initialColor;
    }

    @Override
    public float[] toRGB(float[] value)
    {
        return value;
    }

    @Override
    public BufferedImage toRGBImage(WritableRaster raster) throws IOException
    {
        //
        // WARNING: this method is performance sensitive, modify with care!
        //
        // Please read PDFBOX-3854 and PDFBOX-2092 and look at the related commits first.
        // The current code returns TYPE_INT_RGB images which prevents slowness due to threads
        // blocking each other when TYPE_CUSTOM images are used.
        BufferedImage image = new BufferedImage(raster.getWidth(), raster.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        if (!copyBytesToRGB(raster, image))
        {
            image.setData(raster);
        }
        return image;
    }

    /**
     * Same outcome as {@link BufferedImage#setData(java.awt.image.Raster)} for the rasters we get
     * from the image readers (8 bit samples in byte arrays, banded or interleaved), without going
     * through the generic getPixels/setPixels that convert every sample to int and back and take
     * most of the time it takes to read an image.
     *
     * @return false if the raster is not one we can read directly, nothing is written in that case
     */
    private static boolean copyBytesToRGB(WritableRaster raster, BufferedImage image)
    {
        if (!(raster.getDataBuffer() instanceof DataBufferByte)
                || !(raster.getSampleModel() instanceof ComponentSampleModel)
                || raster.getNumBands() != 3 || raster.getMinX() != 0 || raster.getMinY() != 0
                || raster.getSampleModelTranslateX() != 0 || raster.getSampleModelTranslateY() != 0)
        {
            return false;
        }
        DataBufferByte buffer = (DataBufferByte) raster.getDataBuffer();
        ComponentSampleModel model = (ComponentSampleModel) raster.getSampleModel();
        int width = raster.getWidth();
        int height = raster.getHeight();
        int pixelStride = model.getPixelStride();
        int scanlineStride = model.getScanlineStride();
        int[] bankIndices = model.getBankIndices();
        int[] bandOffsets = model.getBandOffsets();
        int[] offsets = buffer.getOffsets();
        byte[] red = buffer.getData(bankIndices[0]);
        byte[] green = buffer.getData(bankIndices[1]);
        byte[] blue = buffer.getData(bankIndices[2]);
        int redOffset = offsets[bankIndices[0]] + bandOffsets[0];
        int greenOffset = offsets[bankIndices[1]] + bandOffsets[1];
        int blueOffset = offsets[bankIndices[2]] + bandOffsets[2];
        if (width == 0 || height == 0)
        {
            return true;
        }
        // index of the last sample we are going to read
        long last = (long) (height - 1) * scanlineStride + (long) (width - 1) * pixelStride;
        if (pixelStride < 0 || scanlineStride < 0 || redOffset < 0 || greenOffset < 0
                || blueOffset < 0 || last + redOffset >= red.length
                || last + greenOffset >= green.length || last + blueOffset >= blue.length)
        {
            return false;
        }
        int[] rgb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        int out = 0;
        for (int y = 0; y < height; y++)
        {
            int in = y * scanlineStride;
            for (int x = 0; x < width; x++, in += pixelStride)
            {
                rgb[out++] = (red[in + redOffset] & 0xFF) << 16
                        | (green[in + greenOffset] & 0xFF) << 8 | (blue[in + blueOffset] & 0xFF);
            }
        }
        return true;
    }

    @Override
    public BufferedImage toRawImage(WritableRaster raster) throws IOException
    {
        // Device RGB is not specified, as its the colors of whatever device you use. The user
        // should use the toRGBImage().
        return null;
    }
}
