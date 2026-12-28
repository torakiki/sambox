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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.graphics.color.PDColor;
import org.sejda.sambox.pdmodel.graphics.color.PDDeviceRGB;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceCharacteristicsDictionary;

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
        // the font as it was loaded: read back from the resources of the form, a font that was
        // loaded from a file has no font file before the document is saved
        field.setAppearanceOverrideFont(font);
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
    public void automaticFontSizeIsTheOneOfAcrobat() throws IOException
    {
        // 10 cells of 12 points: 0.7 of a cell, in a field that is high enough for more
        float fontSize = Float.parseFloat(textStartOf("iWi", 120, 30, 10, 0).group(1));

        assertEquals(8.4, fontSize, 0.001);
    }

    @Test
    public void aFontSizeThatIsSetIsOnlyMadeSmallerUntilTheWidestCharacterFitsItsCell()
            throws IOException
    {
        // 3 characters in 10 cells of 12 points: at 20 points they would be wider than their cells
        float fontSize = Float.parseFloat(textStartOf("iWi", 120, 30, 10, 20).group(1));

        assertTrue(widthOf("W", fontSize) <= 12, "font size " + fontSize);
        assertTrue(widthOf("W", fontSize) > 10, "font size " + fontSize);

        // and one that fits is kept, also above the size Auto would give
        assertEquals(10, Float.parseFloat(textStartOf("iii", 120, 30, 10, 10).group(1)), 0.001);
    }

    @Test
    public void automaticFontSizeOfTextWrittenRightToLeftFitsTheWidestCharacterInItsCell()
            throws IOException
    {
        font = PDType0Font.load(document, PDFont.class.getResourceAsStream(
                "/org/sejda/sambox/pdmodel/font/NotoNaskhArabic-Regular.ttf"));
        // mim, reh, hah
        String arabic = "\u0645\u0631\u062D";
        float widest = 0;
        for (char c : arabic.toCharArray())
        {
            widest = Math.max(widest, font.getStringWidth(String.valueOf(c)) / 1000);
        }
        // 10 cells of 30 points, in a field that is high enough for more
        float fontSize = Float.parseFloat(textStartOf(arabic, 300, 80, 10, 0).group(1));

        // larger than the 21 points of text written left to right, and no wider than its cell
        assertTrue(fontSize > 0.7f * 30 + 1, "font size " + fontSize);
        assertTrue(widest * fontSize <= 30, "font size " + fontSize);
        assertTrue(widest * fontSize > 28, "font size " + fontSize);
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

    // The x of the lines drawn from the bottom to the top of the field: "x y m" followed by "x y l"
    private static final Pattern VERTICAL_LINE = Pattern.compile(
            "([-\\d.]+) ([-\\d.]+) m\\s+([-\\d.]+) ([-\\d.]+) l");

    private List<Float> dividersOf(float width, int cells, boolean border, boolean comb)
            throws IOException
    {
        PDTextField field = new PDTextField(form);
        field.setPartialName("field" + form.getFields().size());
        PDAnnotationWidget widget = field.getWidgets().get(0);
        widget.setRectangle(new PDRectangle(50, 700, width, 18));
        widget.setPage(page);
        page.getAnnotations().add(widget);
        form.addFields(List.of(field));
        String name = form.getDefaultResources().add(font).getName();
        field.setDefaultAppearance("/" + name + " 0 Tf 0 g");
        PDAppearanceCharacteristicsDictionary characteristics = new PDAppearanceCharacteristicsDictionary(
                new COSDictionary());
        characteristics.setBackground(
                new PDColor(new float[] { 0.8f, 0.97f, 1 }, PDDeviceRGB.INSTANCE));
        if (border)
        {
            characteristics.setBorderColour(
                    new PDColor(new float[] { 0, 0, 0.66f }, PDDeviceRGB.INSTANCE));
        }
        widget.setAppearanceCharacteristics(characteristics);
        field.setMaxLen(cells);
        field.setComb(comb);
        field.setValue("AB");

        String appearance = new String(
                widget.getNormalAppearanceStream().getCOSObject().getUnfilteredStream()
                        .readAllBytes(), StandardCharsets.ISO_8859_1);
        // drawn before the text, which goes on top of them
        String beforeText = appearance.substring(0, appearance.indexOf("BMC"));
        assertFalse(VERTICAL_LINE.matcher(appearance.substring(beforeText.length())).find(),
                appearance);
        List<Float> dividers = new ArrayList<>();
        Matcher matcher = VERTICAL_LINE.matcher(beforeText);
        while (matcher.find())
        {
            assertEquals(matcher.group(1), matcher.group(3), appearance);
            // from the border at the bottom to the border at the top, 18 points apart
            assertEquals(0.5, Float.parseFloat(matcher.group(2)), 0.001, appearance);
            assertEquals(17.5, Float.parseFloat(matcher.group(4)), 0.001, appearance);
            dividers.add(Float.parseFloat(matcher.group(1)));
        }
        return dividers;
    }

    @Test
    public void aFieldWithABorderHasALineBetweenItsCells() throws IOException
    {
        // 4 cells of 25 points
        List<Float> dividers = dividersOf(100, 4, true, true);

        assertEquals(3, dividers.size(), dividers.toString());
        assertEquals(25, dividers.get(0), 0.001);
        assertEquals(50, dividers.get(1), 0.001);
        assertEquals(75, dividers.get(2), 0.001);
    }

    @Test
    public void noLinesBetweenTheCellsWithoutABorder() throws IOException
    {
        assertTrue(dividersOf(100, 4, false, true).isEmpty());
    }

    @Test
    public void noLinesInAFieldThatIsNotAComb() throws IOException
    {
        assertTrue(dividersOf(100, 4, true, false).isEmpty());
    }

    @Test
    public void noLinesInAFieldOfOneCell() throws IOException
    {
        assertTrue(dividersOf(18, 1, true, true).isEmpty());
    }

    @Test
    public void aFieldOfAThousandCellsHasALineBetweenItsCells() throws IOException
    {
        assertEquals(999, dividersOf(2000, 1000, true, true).size());
    }

    @Test
    public void noLinesInAFieldOfMoreThanAThousandCells() throws IOException
    {
        assertTrue(dividersOf(2000, 1001, true, true).isEmpty());
        // one line per cell would not fit in memory
        assertTrue(dividersOf(2000, Integer.MAX_VALUE, true, true).isEmpty());
    }
}
