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
package org.sejda.sambox.pdmodel.interactive.form;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;

/**
 * The text of a field that has a cell per character
 */
public class CombFieldAppearanceTest
{
    private static final Pattern TEXT_START = Pattern.compile(
            "/\\w+ ([\\d.]+) Tf\\s+([-\\d.]+) ([-\\d.]+) Td");

    private PDDocument document;
    private PDPage page;
    private PDAcroForm form;
    private PDFont font;

    @BeforeEach
    public void setUp()
    {
        document = new PDDocument();
        page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        form = new PDAcroForm(document);
        document.getDocumentCatalog().setAcroForm(form);
        form.setDefaultResources(new PDResources());
        font = PDType1Font.HELVETICA();
    }

    @AfterEach
    public void tearDown() throws IOException
    {
        document.close();
    }

    private Matcher textStartOf(String value, float width, float height, int cells, int fontSize)
            throws IOException
    {
        PDTextField field = new PDTextField(form);
        field.setPartialName("field" + form.getFields().size());
        PDAnnotationWidget widget = field.getWidgets().get(0);
        widget.setRectangle(new PDRectangle(50, 700, width, height));
        widget.setPage(page);
        page.getAnnotations().add(widget);
        form.addFields(List.of(field));
        String name = form.getDefaultResources().add(font).getName();
        field.setDefaultAppearance("/" + name + " " + fontSize + " Tf 0 g");
        field.setMaxLen(cells);
        field.setComb(true);
        field.setValue(value);

        String appearance = new String(
                widget.getNormalAppearanceStream().getCOSObject().getUnfilteredStream()
                        .readAllBytes(), StandardCharsets.ISO_8859_1);
        Matcher matcher = TEXT_START.matcher(appearance);
        assertTrue(matcher.find(), appearance);
        return matcher;
    }

    private float widthOf(String text, float fontSize) throws IOException
    {
        return font.getStringWidth(text) / 1000 * fontSize;
    }

    @Test
    public void automaticFontSizeFitsTheWidestCharacterInItsCell() throws IOException
    {
        // 3 characters in 10 cells of 12 points: as large as the height of the field allows,
        // they would be wider than their cells
        float fontSize = Float.parseFloat(textStartOf("iWi", 120, 30, 10, 0).group(1));

        assertTrue(widthOf("W", fontSize) <= 12, "font size " + fontSize);
        assertTrue(widthOf("W", fontSize) > 10, "font size " + fontSize);
    }

    @Test
    public void automaticFontSizeIsLimitedByTheHeightWhenTheCellsAreWide() throws IOException
    {
        float narrowCells = Float.parseFloat(textStartOf("iWi", 120, 30, 10, 0).group(1));
        float wideCells = Float.parseFloat(textStartOf("iWi", 500, 30, 10, 0).group(1));

        assertTrue(wideCells > narrowCells);
        assertTrue(wideCells < 30, "font size " + wideCells);
    }

    @Test
    public void aCharacterIsInTheMiddleOfItsCell() throws IOException
    {
        // cells of 25 points
        Matcher start = textStartOf("W", 200, 24, 8, 12);

        assertEquals(12, Float.parseFloat(start.group(1)), 0.001);
        assertEquals((25 - widthOf("W", 12)) / 2, Float.parseFloat(start.group(2)), 0.01);
    }

    @Test
    public void maxLenZeroIsNotComb() throws IOException
    {
        assertEquals(textStartWithoutMaxLen(), textStartOf("iWi", 200, 24, 0, 12).group());
    }

    @Test
    public void negativeMaxLenIsNotComb() throws IOException
    {
        assertEquals(textStartWithoutMaxLen(), textStartOf("iWi", 200, 24, -5, 12).group());
    }

    /**
     * @return where the text starts when it is not laid out into cells: -1 is the MaxLen of a field
     * that has none
     */
    private String textStartWithoutMaxLen() throws IOException
    {
        return textStartOf("iWi", 200, 24, -1, 12).group();
    }

    @Test
    public void whatHangsBelowTheBaselineIsNotCutOff() throws IOException
    {
        Matcher start = textStartOf("g", 300, 30, 6, 0);

        float fontSize = Float.parseFloat(start.group(1));
        float descent = Math.abs(font.getFontDescriptor().getDescent()) / 1000 * fontSize;
        // inside the field, which is clipped 1 point from its border
        assertTrue(Float.parseFloat(start.group(3)) - descent >= 0.99, start.group(0));
    }
}
