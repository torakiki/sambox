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
package org.sejda.sambox.contentstream.operator.color;

import static org.sejda.commons.util.RequireUtils.require;

import java.io.IOException;
import java.util.List;

import org.sejda.sambox.contentstream.operator.MissingOperandException;
import org.sejda.sambox.contentstream.operator.Operator;
import org.sejda.sambox.contentstream.operator.OperatorProcessor;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSBase;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSNumber;
import org.sejda.sambox.pdmodel.graphics.color.PDColor;
import org.sejda.sambox.pdmodel.graphics.color.PDColorSpace;
import org.sejda.sambox.pdmodel.graphics.color.PDPattern;

/**
 * sc,scn,SC,SCN: Sets the color to use for stroking or non-stroking operations.
 *
 * @author John Hewson
 */
public abstract class SetColor extends OperatorProcessor
{
    @Override
    public void process(Operator operator, List<COSBase> arguments) throws IOException
    {
        PDColorSpace colorSpace = getColorSpace();
        if (colorSpace instanceof PDPattern pattern)
        {
            colorSpace = patternColorSpace(pattern, arguments);
        }
        else
        {
            require(arguments.size() >= colorSpace.getNumberOfComponents(),
                    () -> new MissingOperandException(operator, arguments));
            if (!checkArrayTypesClass(arguments, COSNumber.class))
            {
                return;
            }
        }
        setColor(new PDColor(new COSArray(arguments), colorSpace));
    }

    /**
     * The pattern name is an entry of the resources of the content stream being processed, while
     * the color space looks it up in the resources of the stream where it was selected. They differ
     * when the color space is inherited, e.g. selected in a page and used in a form xobject. If the
     * current resources have the pattern, the color gets a color space that uses them, otherwise we
     * leave things as they are.
     * <p>
     * Leaving things as they are is a fallback for a malformed stream, one that names a pattern
     * its resources do not have: the name is then looked up where the color space was selected.
     * Viewers differ here. Acrobat and PDF.js take the pattern as missing. PDFium uses the one of
     * the page, but only when the current resources have no Pattern dictionary at all.
     */
    private PDPattern patternColorSpace(PDPattern colorSpace, List<COSBase> arguments)
    {
        if (!arguments.isEmpty() && arguments.get(arguments.size() - 1) instanceof COSName name)
        {
            PDPattern current = colorSpace.withResources(getContext().getResources());
            if (current != colorSpace && current.hasPattern(name))
            {
                return current;
            }
        }
        return colorSpace;
    }

    /**
     * @return The stroking or non-stroking color value.
     */
    public abstract PDColor getColor();

    /**
     * Sets either the stroking or non-stroking color value.
     * 
     * @param color The stroking or non-stroking color value.
     */
    protected abstract void setColor(PDColor color);

    /**
     * @return The stroking or non-stroking color space.
     */
    public abstract PDColorSpace getColorSpace();
}
