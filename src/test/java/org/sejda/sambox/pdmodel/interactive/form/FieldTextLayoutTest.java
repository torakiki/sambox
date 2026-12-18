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
import java.util.Arrays;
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
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;

/**
 * The text of a field appearance is written the way the {@link FieldTextLayout} of the form lays
 * it out, and as it always was without one. The layout of these tests is a made up one: a line
 * with a # is drawn as its two halves, the second one first.
 */
public class FieldTextLayoutTest
{
    private static final String ARABIC_FONT = "/org/sejda/sambox/pdmodel/font/NotoNaskhArabic-Regular.ttf";
    // mim, reh, hah
    private static final String ARABIC = "\u0645\u0631\u062D";

    private PDDocument document;
    private PDAcroForm form;
    private PDPage page;
    private final List<Boolean> directions = new ArrayList<>();

    private final FieldTextLayout swapsHalves = (line, font, rightToLeft) -> {
        int at = line.indexOf('#');
        if (at < 0)
        {
            return null;
        }
        directions.add(rightToLeft);
        String first = ascii(line.substring(0, at));
        String second = ascii(line.substring(at + 1));
        List<FieldTextLayout.Part> parts = new ArrayList<>();
        parts.add(new FieldTextLayout.Part(second, font, null, font.getStringWidth(second)));
        parts.add(new FieldTextLayout.Part(first, font, null, font.getStringWidth(first)));
        return parts;
    };

    private static String ascii(String text)
    {
        return text.replaceAll("[^\\x20-\\x7E]", "x");
    }

    @BeforeEach
    public void setUp()
    {
        document = new PDDocument();
        page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        form = new PDAcroForm(document);
        document.getDocumentCatalog().setAcroForm(form);
        form.setDefaultResources(new PDResources());
    }

    @AfterEach
    public void tearDown() throws IOException
    {
        document.close();
    }

    private PDTextField field(PDFont font) throws IOException
    {
        PDTextField field = new PDTextField(form);
        field.setPartialName("field" + form.getFields().size());
        PDAnnotationWidget widget = field.getWidgets().get(0);
        widget.setRectangle(new PDRectangle(50, 700, 300, 24));
        widget.setPage(page);
        page.getAnnotations().add(widget);
        form.addFields(List.of(field));
        String name = form.getDefaultResources().add(font).getName();
        field.setDefaultAppearance("/" + name + " 12 Tf 0 g");
        return field;
    }

    private static String appearanceOf(PDTextField field) throws IOException
    {
        return new String(
                field.getWidgets().get(0).getNormalAppearanceStream().getCOSObject()
                        .getUnfilteredStream().readAllBytes(), StandardCharsets.ISO_8859_1);
    }

    // where the first line of text starts
    private static float startOf(String appearance)
    {
        Matcher matcher = Pattern.compile("([-\\d.]+) [-\\d.]+ Td").matcher(appearance);
        assertTrue(matcher.find(), appearance);
        return Float.parseFloat(matcher.group(1));
    }

    @Test
    public void withoutALayoutTextIsWrittenAsItIs() throws IOException
    {
        PDTextField field = field(PDType1Font.HELVETICA());
        field.setValue("one#two");
        assertTrue(appearanceOf(field).contains("(one#two) Tj"), appearanceOf(field));
    }

    @Test
    public void aLineTheLayoutLeavesAloneIsWrittenAsItIs() throws IOException
    {
        form.setTextLayout(swapsHalves);
        PDTextField field = field(PDType1Font.HELVETICA());
        field.setValue("one two");
        assertTrue(appearanceOf(field).contains("(one two) Tj"), appearanceOf(field));
    }

    @Test
    public void aLineIsWrittenAsTheParts() throws IOException
    {
        form.setTextLayout(swapsHalves);
        PDTextField field = field(PDType1Font.HELVETICA());
        field.setValue("one#two");
        String appearance = appearanceOf(field);
        assertTrue(appearance.contains("(two) Tj\n(one) Tj"), appearance);
        assertFalse(appearance.contains("#"), appearance);
    }

    @Test
    public void aLineIsAlignedByTheWidthOfItsParts() throws IOException
    {
        PDTextField asItIs = field(PDType1Font.HELVETICA());
        asItIs.setQ(PDVariableText.QUADDING_RIGHT);
        asItIs.setValue("twoone");
        PDTextField centeredAsItIs = field(PDType1Font.HELVETICA());
        centeredAsItIs.setQ(PDVariableText.QUADDING_CENTERED);
        centeredAsItIs.setValue("twoone");

        form.setTextLayout(swapsHalves);
        PDTextField right = field(PDType1Font.HELVETICA());
        right.setQ(PDVariableText.QUADDING_RIGHT);
        right.setValue("one#two");
        PDTextField centered = field(PDType1Font.HELVETICA());
        centered.setQ(PDVariableText.QUADDING_CENTERED);
        centered.setValue("one#two");

        assertTrue(startOf(appearanceOf(right)) > 200);
        assertEquals(startOf(appearanceOf(asItIs)), startOf(appearanceOf(right)), 0.01);
        assertEquals(startOf(appearanceOf(centeredAsItIs)), startOf(appearanceOf(centered)), 0.01);
    }

    @Test
    public void theFontSizeThatFitsIsTheOneOfTheParts() throws IOException
    {
        String wide = "a long text that does not fit the field at twelve points, so it is made smaller";
        PDTextField asItIs = field(PDType1Font.HELVETICA());
        asItIs.setValue(wide + wide);

        // the parts are half as wide as the text: twice the font size fits
        form.setTextLayout((line, font, rightToLeft) -> List.of(
                new FieldTextLayout.Part(line, font, null, font.getStringWidth(line) / 2)));
        PDTextField halfAsWide = field(PDType1Font.HELVETICA());
        halfAsWide.setValue(wide + wide);

        // the size the text is written at, after the one of the field
        Pattern size = Pattern.compile("q\\n/\\w+ ([\\d.]+) Tf");
        Matcher before = size.matcher(appearanceOf(asItIs));
        Matcher after = size.matcher(appearanceOf(halfAsWide));
        assertTrue(before.find() && after.find(), appearanceOf(asItIs) + appearanceOf(halfAsWide));
        assertTrue(Float.parseFloat(before.group(1)) < 6);
        assertEquals(Float.parseFloat(before.group(1)) * 2, Float.parseFloat(after.group(1)), 0.01);
    }

    @Test
    public void theLinesOfAParagraphAreWrittenAsTheirParts() throws IOException
    {
        form.setTextLayout(swapsHalves);
        PDTextField field = field(PDType1Font.HELVETICA());
        field.getWidgets().get(0).setRectangle(new PDRectangle(50, 600, 300, 100));
        field.setMultiline(true);
        field.setValue("aa#bb cc\nplain line");
        String appearance = appearanceOf(field);
        // the whole line at once, not word by word
        assertTrue(appearance.contains("(bb cc) Tj\n(aa) Tj"), appearance);
        assertTrue(appearance.contains("(plain ) Tj"), appearance);
        assertTrue(appearance.contains("(line) Tj"), appearance);
    }

    @Test
    public void aWrappedLineIsNotWiderThanTheField() throws IOException
    {
        // every line has a # and is laid out: wrapped by the width of the parts
        form.setTextLayout((line, font, rightToLeft) -> List.of(
                new FieldTextLayout.Part(line, font, null, font.getStringWidth(line))));
        PDTextField field = field(PDType1Font.HELVETICA());
        field.getWidgets().get(0).setRectangle(new PDRectangle(50, 600, 100, 100));
        field.setMultiline(true);
        field.setValue("one two three four five six seven eight nine ten eleven twelve");
        Matcher lines = Pattern.compile("\\((.*)\\) Tj").matcher(appearanceOf(field));
        int count = 0;
        while (lines.find())
        {
            count++;
            assertTrue(PDType1Font.HELVETICA().getStringWidth(lines.group(1)) * 12 / 1000 <= 100,
                    lines.group(1));
            // without the space it ends with
            assertFalse(lines.group(1).endsWith(" "), lines.group(1));
        }
        assertTrue(count > 2, appearanceOf(field));
    }

    @Test
    public void theDirectionOfTheParagraphIsTheOneOfItsFirstLetter() throws IOException
    {
        form.setTextLayout(swapsHalves);
        PDTextField field = field(PDType1Font.HELVETICA());
        // alef first, then latin. The line is laid out last, after it was measured
        field.setValue("\u05D0#abc");
        assertTrue(directions.get(directions.size() - 1));
        field.setValue("abc#\u05D0");
        assertFalse(directions.get(directions.size() - 1));
        // a number has no direction of its own
        field.setValue("2026 \u05D0#abc");
        assertTrue(directions.get(directions.size() - 1));
    }

    @Test
    public void aPartCanHaveAFontOfItsOwn() throws IOException
    {
        PDFont other = PDType1Font.TIMES_ROMAN();
        form.setTextLayout((line, font, rightToLeft) -> List.of(
                new FieldTextLayout.Part("in the font of the field", font, null, 0),
                new FieldTextLayout.Part("in another font", other, null, 0)));
        PDTextField field = field(PDType1Font.HELVETICA());
        field.setValue("anything");
        String appearance = appearanceOf(field);
        Matcher matcher = Pattern.compile(
                        "\\(in the font of the field\\) Tj\\n/(\\w+) [\\d.]+ Tf\\n\\(in another font\\) Tj\\n/(\\w+) [\\d.]+ Tf")
                .matcher(appearance);
        assertTrue(matcher.find(), appearance);
        PDResources resources = field.getWidgets().get(0).getNormalAppearanceStream()
                .getResources();
        assertEquals("Times-Roman",
                resources.getFont(org.sejda.sambox.cos.COSName.getPDFName(matcher.group(1)))
                        .getName());
        assertEquals("Helvetica",
                resources.getFont(org.sejda.sambox.cos.COSName.getPDFName(matcher.group(2)))
                        .getName());
    }

    @Test
    public void combCellsAreInTheOrderTheyAreRead() throws IOException
    {
        PDFont arabic = PDType0Font.load(document, PDFont.class.getResourceAsStream(ARABIC_FONT));
        String reversed = new StringBuilder(ARABIC).reverse().toString();

        PDTextField asItIs = comb(arabic);
        asItIs.setValue(ARABIC);
        String leftToRight = appearanceOf(asItIs);
        asItIs.setValue(reversed);
        String leftToRightReversed = appearanceOf(asItIs);
        assertFalse(leftToRight.equals(leftToRightReversed));

        form.setTextLayout(swapsHalves);
        PDTextField field = comb(arabic);
        field.setValue(ARABIC);
        // the first letter is in the cell on the right
        assertEquals(leftToRightReversed, appearanceOf(field));
    }

    private PDTextField comb(PDFont font) throws IOException
    {
        PDTextField field = field(font);
        // the font as it was loaded: read back from the resources of the form it has no font file
        // before the document is saved, and a font of the system, with other glyphs, takes its place
        field.setAppearanceOverrideFont(font);
        field.setMaxLen(6);
        field.setComb(true);
        return field;
    }

    @Test
    public void shapedTextIsReplacedAsAWhole() throws IOException
    {
        PDType0Font arabic = PDType0Font.load(document,
                PDFont.class.getResourceAsStream(ARABIC_FONT));
        int beh = arabic.getCmapLookup().getGlyphId(0x0628);
        int meem = arabic.getCmapLookup().getGlyphId(0x0645);
        int fatha = arabic.getCmapLookup().getGlyphId(0x064E);
        // meem, then a beh drawn with two glyphs: it is written in marked content of its own
        ShapedText shaped = new ShapedText("\u0645\u0628",
                Arrays.asList(new ShapedGlyph(fatha, 0, 0, 1, 2), new ShapedGlyph(beh, 0, 0, 1, 2),
                        new ShapedGlyph(meem, 600, 0, 0, 1)), 1200, true);
        form.setTextLayout((line, font, rightToLeft) -> List.of(
                new FieldTextLayout.Part(line, font, shaped, shaped.getWidth())));

        PDTextField field = field(arabic);
        // the font as it was loaded, which can show glyphs by their id: not the one read back
        // from the resources of the form
        field.setAppearanceOverrideFont(arabic);
        field.setValue("\u0645\u0628");
        String appearance = appearanceOf(field);
        assertTrue(appearance.contains("/Span <</ActualText <FEFF0628>>> BDC"), appearance);

        // set again: all of the text is replaced, not only what comes before the end of the
        // marked content inside it
        field.setValue("\u0645\u0628");
        assertEquals(appearance, appearanceOf(field));

        form.setTextLayout(null);
        field.setValue("\u0645");
        appearance = appearanceOf(field);
        assertFalse(appearance.contains("BDC"), appearance);
        assertEquals(1, appearance.split("\\bBT\\b", -1).length - 1, appearance);
        assertEquals(1, appearance.split("\\bEMC\\b", -1).length - 1, appearance);
    }
}
