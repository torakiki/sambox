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

import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.MissingResourceException;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.graphics.pattern.PDAbstractPattern;

import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.IOException;

/**
 * A Pattern color space is either a Tiling pattern or a Shading pattern.
 *
 * @author John Hewson
 * @author Ben Litchfield
 */
public final class PDPattern extends PDSpecialColorSpace
{
    /**
     * A pattern which leaves no marks on the page.
     */
    private static PDColor EMPTY_PATTERN = new PDColor(new float[] {}, null);

    private final PDResources resources;
    private PDColorSpace underlyingColorSpace;

    /**
     * Creates a new pattern color space.
     *
     * @param resources The current resources.
     */
    public PDPattern(PDResources resources)
    {
        this.resources = resources;
        this.array = new COSArray();
        this.array.add(COSName.PATTERN);
    }

    /**
     * Creates a new uncolored tiling pattern color space.
     *
     * @param resources  The current resources.
     * @param colorSpace The underlying color space.
     */
    public PDPattern(PDResources resources, PDColorSpace colorSpace)
    {
        this.resources = resources;
        this.underlyingColorSpace = colorSpace;
        this.array = new COSArray();
        this.array.add(COSName.PATTERN);
        this.array.add(colorSpace);
    }

    @Override
    public String getName()
    {
        return COSName.PATTERN.getName();
    }

    @Override
    public int getNumberOfComponents()
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public float[] getDefaultDecode(int bitsPerComponent)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public PDColor getInitialColor()
    {
        return EMPTY_PATTERN;
    }

    @Override
    public float[] toRGB(float[] value)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public BufferedImage toRGBImage(WritableRaster raster) throws IOException
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public BufferedImage toRawImage(WritableRaster raster) throws IOException
    {
        throw new UnsupportedOperationException();
    }

    /**
     * Returns the pattern for the given color.
     *
     * @param color color containing a pattern name
     * @return pattern for the given color
     * @throws MissingResourceException if the pattern name was not found.
     * @throws java.io.IOException      if the pattern could not be read.
     */
    public PDAbstractPattern getPattern(PDColor color) throws IOException
    {
        PDAbstractPattern pattern =
                resources != null ? resources.getPattern(color.getPatternName()) : null;
        if (pattern == null)
        {
            throw new MissingResourceException(
                    "pattern " + color.getPatternName() + " was not found");
        }
        return pattern;
    }

    /**
     * Returns true if the resources of this color space have a pattern with the given name.
     *
     * @param name name of the pattern resource
     */
    public boolean hasPattern(COSName name)
    {
        if (resources == null || name == null)
        {
            return false;
        }
        COSDictionary patterns = resources.getCOSObject()
                .getDictionaryObject(COSName.PATTERN, COSDictionary.class);
        return patterns != null && patterns.getDictionaryObject(name) != null;
    }

    /**
     * Returns a pattern color space like this one that looks up the patterns in the given
     * resources. A pattern name is an entry of the resources of the content stream where the color
     * is set (scn, SCN), and that is not always the stream where the color space was selected (cs,
     * CS): a form xobject inherits the color space of the stream that shows it.
     *
     * @param resources the resources where patterns are looked up
     * @return this color space if it already uses the given resources, otherwise a new one
     */
    public PDPattern withResources(PDResources resources)
    {
        if (resources == null || resources == this.resources)
        {
            return this;
        }
        if (underlyingColorSpace != null)
        {
            return new PDPattern(resources, underlyingColorSpace);
        }
        return new PDPattern(resources);
    }

    /**
     * Returns the underlying color space, if this is an uncolored tiling pattern, otherwise null.
     */
    public PDColorSpace getUnderlyingColorSpace()
    {
        return underlyingColorSpace;
    }

    @Override
    public String toString()
    {
        return "Pattern";
    }
}
