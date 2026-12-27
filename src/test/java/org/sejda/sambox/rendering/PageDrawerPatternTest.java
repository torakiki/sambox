/*
 * Copyright 2026 by Sober Lemur S.r.l.
 * Copyright 2026 Sejda BV
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.sejda.sambox.rendering;

import static org.junit.Assert.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSFloat;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.common.PDStream;
import org.sejda.sambox.pdmodel.graphics.form.PDFormXObject;
import org.sejda.sambox.pdmodel.graphics.pattern.PDShadingPattern;

public class PageDrawerPatternTest
{
    private static final COSName P1 = COSName.getPDFName("P1");
    private static final COSName FM1 = COSName.getPDFName("Fm1");
    private static final int WHITE = Color.WHITE.getRGB();
    private static final int RED = Color.RED.getRGB();
    private static final int BLUE = Color.BLUE.getRGB();

    @Test
    public void missingPatternPaintsNothingAndTheRestOfThePageIsRendered() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            // the path filled with the missing pattern must not be painted by the following fill
            PDPage page = page(doc,
                    "/Pattern cs /Pattern1 scn 0 0 100 100 re f 1 0 0 rg 100 100 100 100 re f");
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(WHITE, image.getRGB(50, 150));
            assertEquals(RED, image.getRGB(150, 50));
        }
    }

    @Test
    public void missingPatternWhenStroking() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            page(doc,
                    "/Pattern CS /Pattern1 SCN 20 w 0 50 m 100 50 l S 1 0 0 rg 100 100 100 100 re f");
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(WHITE, image.getRGB(50, 150));
            assertEquals(RED, image.getRGB(150, 50));
        }
    }

    @Test
    public void patternColorSpaceWithoutAPatternPaintsNothing() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            // no scn: the color is the initial one of the Pattern color space
            page(doc, "/Pattern cs 0 0 100 100 re f 1 0 0 rg 100 100 100 100 re f");
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(WHITE, image.getRGB(50, 150));
            assertEquals(RED, image.getRGB(150, 50));
        }
    }

    @Test
    public void patternColorSpaceWithoutAPatternWhenStroking() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            page(doc, "/Pattern CS 20 w 0 50 m 100 50 l S 1 0 0 rg 100 100 100 100 re f");
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(WHITE, image.getRGB(50, 150));
            assertEquals(RED, image.getRGB(150, 50));
        }
    }

    @Test
    public void patternOfAFormThatInheritsTheColorSpace() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            PDPage page = page(doc, "/Pattern cs /Fm1 Do");
            PDResources formResources = new PDResources();
            formResources.put(P1, pattern(0, 0, 1));
            page.getResources().put(FM1, form("/P1 scn 0 0 100 100 re f", formResources));
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(BLUE, image.getRGB(50, 150));
        }
    }

    @Test
    public void patternNameIsLookedUpWhereTheColorIsSet() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            // same name in the page and in the form, the form sets the color
            PDPage page = page(doc, "/Pattern cs /Fm1 Do");
            page.getResources().put(P1, pattern(1, 0, 0));
            PDResources formResources = new PDResources();
            formResources.put(P1, pattern(0, 0, 1));
            page.getResources().put(FM1, form("/P1 scn 0 0 100 100 re f", formResources));
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(BLUE, image.getRGB(50, 150));
        }
    }

    @Test
    public void patternSetInThePageIsUsedInTheForm() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            // same name in the page and in the form, the page sets the color
            PDPage page = page(doc, "/Pattern cs /P1 scn /Fm1 Do");
            page.getResources().put(P1, pattern(1, 0, 0));
            PDResources formResources = new PDResources();
            formResources.put(P1, pattern(0, 0, 1));
            page.getResources().put(FM1, form("0 0 100 100 re f", formResources));
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(RED, image.getRGB(50, 150));
        }
    }

    @Test
    public void patternMissingInTheFormIsLookedUpWhereTheColorSpaceWasSelected() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            PDPage page = page(doc, "/Pattern cs /Fm1 Do");
            page.getResources().put(P1, pattern(1, 0, 0));
            page.getResources().put(FM1, form("/P1 scn 0 0 100 100 re f", new PDResources()));
            BufferedImage image = new PDFRenderer(doc).renderImage(0);
            assertEquals(RED, image.getRGB(50, 150));
        }
    }

    private static PDPage page(PDDocument doc, String content) throws IOException
    {
        PDPage page = new PDPage(new PDRectangle(200, 200));
        page.setResources(new PDResources());
        page.setContents(List.of(stream(content)));
        doc.addPage(page);
        return page;
    }

    private static PDFormXObject form(String content, PDResources resources) throws IOException
    {
        PDFormXObject form = new PDFormXObject(stream(content));
        form.setBBox(new PDRectangle(200, 200));
        form.setResources(resources);
        return form;
    }

    private static PDStream stream(String content) throws IOException
    {
        return new PDStream(new ByteArrayInputStream(content.getBytes(StandardCharsets.US_ASCII)));
    }

    /**
     * @return an axial shading pattern of a single color
     */
    private static PDShadingPattern pattern(float r, float g, float b)
    {
        COSArray color = new COSArray(new COSFloat(r), new COSFloat(g), new COSFloat(b));
        COSDictionary function = new COSDictionary();
        function.setInt(COSName.FUNCTION_TYPE, 2);
        function.setItem(COSName.DOMAIN, new COSArray(COSInteger.ZERO, COSInteger.ONE));
        function.setItem(COSName.C0, color);
        function.setItem(COSName.C1, color);
        function.setInt(COSName.N, 1);
        COSDictionary shading = new COSDictionary();
        shading.setInt(COSName.SHADING_TYPE, 2);
        shading.setItem(COSName.COLORSPACE, COSName.DEVICERGB);
        shading.setItem(COSName.COORDS,
                new COSArray(COSInteger.ZERO, COSInteger.ZERO, COSInteger.get(200),
                        COSInteger.ZERO));
        shading.setItem(COSName.FUNCTION, function);
        COSDictionary pattern = new COSDictionary();
        pattern.setInt(COSName.PATTERN_TYPE, 2);
        pattern.setItem(COSName.SHADING, shading);
        return new PDShadingPattern(pattern);
    }
}
