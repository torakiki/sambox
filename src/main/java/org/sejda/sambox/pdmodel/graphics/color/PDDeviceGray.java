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
 * A color space with black, white, and intermediate shades of gray.
 *
 * @author Ben Litchfield
 * @author John Hewson
 */
public final class PDDeviceGray extends PDDeviceColorSpace
{
    /**
     * The single instance of this class.
     */
    public static final PDDeviceGray INSTANCE = new PDDeviceGray();

    private final PDColor initialColor = new PDColor(new float[] { 0 }, this);

    private PDDeviceGray()
    {
    }

    @Override
    public String getName()
    {
        return COSName.DEVICEGRAY.getName();
    }

    @Override
    public int getNumberOfComponents()
    {
        return 1;
    }

    @Override
    public float[] getDefaultDecode(int bitsPerComponent)
    {
        return new float[] { 0, 1 };
    }

    @Override
    public PDColor getInitialColor()
    {
        return initialColor;
    }

    @Override
    public float[] toRGB(float[] value)
    {
        return new float[] { value[0], value[0], value[0] };
    }

    @Override
    public BufferedImage toRawImage(WritableRaster raster) throws IOException
    {
        // DeviceGray is whatever the output device chooses. We have no Java colorspace
        // for this.
        return null;
    }

    @Override
    public BufferedImage toRGBImage(WritableRaster raster) throws IOException
    {
        int width = raster.getWidth();
        int height = raster.getHeight();

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        if (copyBytesToRGB(raster, image))
        {
            return image;
        }

        int[] gray = new int[1];
        int[] rgb = new int[3];
        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                raster.getPixel(x, y, gray);
                rgb[0] = gray[0];
                rgb[1] = gray[0];
                rgb[2] = gray[0];
                image.getRaster().setPixel(x, y, rgb);
            }
        }

        return image;
    }

    /**
     * Fast path for the rasters we get from the image readers (8 bit samples in a byte array),
     * same outcome as setting the pixels one by one.
     *
     * @return false if the raster is not one we can read directly, nothing is written in that case
     */
    private static boolean copyBytesToRGB(WritableRaster raster, BufferedImage image)
    {
        if (!(raster.getDataBuffer() instanceof DataBufferByte)
                || !(raster.getSampleModel() instanceof ComponentSampleModel)
                || raster.getNumBands() != 1 || raster.getMinX() != 0 || raster.getMinY() != 0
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
        int bank = model.getBankIndices()[0];
        byte[] gray = buffer.getData(bank);
        int offset = buffer.getOffsets()[bank] + model.getBandOffsets()[0];
        if (width == 0 || height == 0)
        {
            return true;
        }
        // index of the last sample we are going to read
        long last = (long) (height - 1) * scanlineStride + (long) (width - 1) * pixelStride;
        if (pixelStride < 0 || scanlineStride < 0 || offset < 0 || last + offset >= gray.length)
        {
            return false;
        }
        int[] rgb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        int out = 0;
        for (int y = 0; y < height; y++)
        {
            int in = y * scanlineStride + offset;
            for (int x = 0; x < width; x++, in += pixelStride)
            {
                rgb[out++] = (gray[in] & 0xFF) * 0x010101;
            }
        }
        return true;
    }
}
