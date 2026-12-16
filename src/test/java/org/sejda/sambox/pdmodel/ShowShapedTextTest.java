/*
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
package org.sejda.sambox.pdmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.apache.fontbox.ttf.TrueTypeFont;
import org.junit.jupiter.api.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDCIDFontType2;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.font.shaping.ComplexScripts;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.graphics.form.PDFormXObject;
import org.sejda.sambox.rendering.PDFRenderer;
import org.sejda.sambox.text.PDFTextStripper;
import org.sejda.sambox.text.TextPosition;

public class ShowShapedTextTest
{
    private static final String DEVANAGARI_FONT = "/org/sejda/sambox/pdmodel/font/NotoSansDevanagari-Regular.ttf";
    // kshetra: ksha (क + ् + ष, one glyph), e, tra (त + ् + र, one glyph)
    private static final String KSHETRA = "क्षेत्र";
    // ka, aa: 2 characters and their 2 glyphs
    private static final String KA_AA = "का";

    private static PDType0Font devanagari(PDDocument document) throws IOException
    {
        return PDType0Font.load(document, PDFont.class.getResourceAsStream(DEVANAGARI_FONT));
    }

    /**
     * What an application does to shape text, here with the text layout of the JDK (HarfBuzz).
     * Enough for the texts of these tests: glyphs of a cluster are those the JDK gives the same
     * character index.
     */
    private static ShapedText shape(String text, PDType0Font font) throws IOException
    {
        TrueTypeFont ttf = ((PDCIDFontType2) font.getDescendantFont()).getTrueTypeFont();
        Font awtFont;
        try (InputStream data = ttf.getOriginalData())
        {
            awtFont = Font.createFont(Font.TRUETYPE_FONT, data).deriveFont(1000f);
        }
        catch (FontFormatException e)
        {
            throw new IOException(e);
        }
        GlyphVector vector = awtFont.layoutGlyphVector(new FontRenderContext(null, true, true),
                text.toCharArray(), 0, text.length(), Font.LAYOUT_LEFT_TO_RIGHT);
        int count = vector.getNumGlyphs();
        List<ShapedGlyph> glyphs = new ArrayList<>();
        for (int i = 0; i < count; i++)
        {
            if (vector.getGlyphCode(i) >= 0xFFFE)
            {
                // what the JDK returns for the characters it draws nothing for (a tab, a line
                // break): not glyphs of the font
                continue;
            }
            int start = vector.getGlyphCharIndex(i);
            int end = text.length();
            for (int j = i + 1; j < count; j++)
            {
                if (vector.getGlyphCharIndex(j) > start)
                {
                    end = vector.getGlyphCharIndex(j);
                    break;
                }
            }
            Point2D position = vector.getGlyphPosition(i);
            glyphs.add(new ShapedGlyph(vector.getGlyphCode(i), (float) position.getX(),
                    (float) -position.getY(), start, end));
        }
        return new ShapedText(text, glyphs, (float) vector.getGlyphPosition(count).getX());
    }

    private interface Content
    {
        void write(PDPageContentStream stream, PDType0Font font) throws IOException;
    }

    /**
     * Writes a page, saves and loads the document again
     */
    private static PDDocument written(Content content) throws IOException
    {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage(new PDRectangle(300, 100));
            document.addPage(page);
            PDType0Font font = devanagari(document);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                stream.beginText();
                stream.setFont(font, 20);
                stream.newLineAtOffset(10, 40);
                content.write(stream, font);
                stream.endText();
            }
            document.writeTo(out);
        }
        return PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(out.toByteArray()));
    }

    private static String contentOf(PDDocument document) throws IOException
    {
        try (InputStream in = document.getPage(0).getContents())
        {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    private static PDType0Font fontOf(PDDocument document) throws IOException
    {
        PDResources resources = document.getPage(0).getResources();
        COSName name = resources.getFontNames().iterator().next();
        return (PDType0Font) resources.getFont(name);
    }

    private static String hex(int glyphId)
    {
        return String.format("<%04X>", glyphId);
    }

    private static String sorted(String text)
    {
        return text.codePoints().sorted().collect(StringBuilder::new,
                StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }

    @Test
    public void glyphsNoCharacterMapsToAreEmbeddedAndReadBack() throws IOException
    {
        int[] ligature = new int[1];
        try (PDDocument document = written((stream, font) -> {
            ShapedText shaped = shape(KSHETRA, font);
            // 3 glyphs for 7 characters, the conjuncts are glyphs no character maps to
            assertEquals(3, shaped.getGlyphs().size());
            ligature[0] = shaped.getGlyphs().get(0).getGlyphId();
            assertNull(font.getCmapLookup().getCharCodes(ligature[0]));
            stream.showShapedText(shaped);
        }))
        {
            String content = contentOf(document);
            assertTrue(content.contains(hex(ligature[0])), content);
            // the word is marked with its text
            assertTrue(content.contains(
                            "/Span <</ActualText <FEFF0915094D093709470924094D0930>>> BDC"),
                    content);
            assertTrue(content.contains("EMC"), content);

            PDType0Font font = fontOf(document);
            assertTrue(font.isEmbedded());
            // the ligature is in the subset, and stands for the 3 characters it replaced
            assertNotEquals(0, font.codeToGID(ligature[0]));
            assertEquals("क्ष", font.toUnicode(ligature[0]));

            // text extraction goes by glyph: all the characters come back, in the order glyphs
            // are drawn
            String extracted = new PDFTextStripper().getText(document).trim();
            assertEquals(sorted(KSHETRA), sorted(extracted));

            assertSomethingIsDrawn(document);
        }
    }

    @Test
    public void plainTextIsNotMarked() throws IOException
    {
        try (PDDocument document = written(
                (stream, font) -> stream.showShapedText(shape(KA_AA, font))))
        {
            String content = contentOf(document);
            assertFalse(content.contains("ActualText"), content);
            assertTrue(content.contains("] TJ"), content);
            assertEquals(KA_AA, new PDFTextStripper().getText(document).trim());
        }
    }

    @Test
    public void glyphsAreMovedWhereTheShaperPlacedThem() throws IOException
    {
        int[] glyphIds = new int[2];
        float[] width = new float[1];
        try (PDDocument document = written((stream, font) -> {
            // ka and anusvara
            glyphIds[0] = font.getCmapLookup().getGlyphId(0x0915);
            glyphIds[1] = font.getCmapLookup().getGlyphId(0x0902);
            width[0] = font.getWidth(glyphIds[0]);
            // the second glyph is a mark: 150 back and 80 up, and the text is 30 wider than its
            // glyphs
            List<ShapedGlyph> glyphs = Arrays.asList(new ShapedGlyph(glyphIds[0], 0, 0, 0, 1),
                    new ShapedGlyph(glyphIds[1], width[0] - 150, 80, 1, 2));
            float advance = width[0] + font.getWidth(glyphIds[1]) + 30;
            stream.showShapedText(new ShapedText("कं", glyphs, advance));
        }))
        {
            String content = contentOf(document);
            // rise in text space units: 80 / 1000 * font size 20
            String expected = "[" + hex(glyphIds[0]) + "] TJ\n1.6 Ts\n[ 150 " + hex(glyphIds[1])
                    + " -180 ] TJ\n0 Ts\n";
            assertTrue(content.contains(expected), content);
        }
    }

    @Test
    public void sameAsShowTextWhenNothingIsSubstituted() throws IOException
    {
        // ka, aa, na
        String text = "कान";
        float[] end = new float[2];
        for (int i = 0; i < 2; i++)
        {
            boolean shapedText = i == 0;
            try (PDDocument document = written((stream, font) -> {
                if (shapedText)
                {
                    stream.showShapedText(shape(text, font));
                }
                else
                {
                    stream.showText(text);
                }
            }))
            {
                assertEquals(text, new PDFTextStripper().getText(document).trim());
                end[i] = lastTextPositionEnd(document);
            }
        }
        assertEquals(end[1], end[0], 0.05);
    }

    private static float lastTextPositionEnd(PDDocument document) throws IOException
    {
        float[] end = new float[1];
        PDFTextStripper stripper = new PDFTextStripper()
        {
            @Override
            protected void processTextPosition(TextPosition text)
            {
                end[0] = Math.max(end[0], text.getEndX());
            }
        };
        stripper.getText(document);
        return end[0];
    }

    @Test
    public void onlyFontsCreatedForEmbeddingCanShowGlyphs() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);
            PDType0Font font = devanagari(document);
            ShapedText shaped = shape(KSHETRA, font);
            try (PDPageContentStream stream = new PDPageContentStream(document, page))
            {
                assertThrows(IllegalStateException.class, () -> stream.showShapedText(shaped));
                stream.beginText();
                assertThrows(IllegalStateException.class, () -> stream.showShapedText(shaped));
                stream.setFont(PDType1Font.HELVETICA(), 12);
                assertThrows(IllegalArgumentException.class, () -> stream.showShapedText(shaped));
                // a font read from a document: its codes are not glyph ids
                PDType0Font fromDocument = new PDType0Font(font.getCOSObject());
                assertNull(fromDocument.getCmapLookup());
                stream.setFont(fromDocument, 12);
                assertThrows(IllegalArgumentException.class, () -> stream.showShapedText(shaped));
                stream.endText();
            }
        }
    }

    @Test
    public void idsThatAreNotGlyphsOfTheFontAreRejected() throws IOException
    {
        try (PDDocument document = written((stream, font) -> {
            int ka = font.getCmapLookup().getGlyphId(0x0915);
            int glyphCount = ((PDCIDFontType2) font.getDescendantFont()).getTrueTypeFont()
                    .getNumberOfGlyphs();
            // 65535 is what the text layout of the JDK returns for a tab
            for (int notAGlyph : new int[] { 0xFFFF, glyphCount })
            {
                ShapedText shaped = new ShapedText("क\t",
                        Arrays.asList(new ShapedGlyph(ka, 0, 0, 0, 1),
                                new ShapedGlyph(notAGlyph, 600, 0, 1, 2)), 1200);
                assertThrows(IllegalArgumentException.class, () -> stream.showShapedText(shaped));
                assertThrows(IllegalArgumentException.class,
                        () -> font.addGlyphsToSubset(Collections.singleton(notAGlyph)));
                assertThrows(IllegalArgumentException.class,
                        () -> font.addClusterToSubset(Arrays.asList(ka, notAGlyph), "क\t"));
            }
            stream.showShapedText(shape(KSHETRA, font));
        }))
        {
            // nothing of the rejected texts was written, the font is subset and embedded
            String content = contentOf(document);
            assertFalse(content.contains("<FFFF>"), content);
            assertEquals(1, content.split("TJ", -1).length - 1, content);
            PDType0Font font = fontOf(document);
            assertTrue(font.isEmbedded());
            assertTrue(font.getName().matches("[A-Z]{6}\\+.+"), font.getName());
            assertEquals(sorted(KSHETRA), sorted(new PDFTextStripper().getText(document).trim()));
        }
    }

    @Test
    public void textOfGlyphsDoesNotDependOnTheOrderOfTheText() throws IOException
    {
        // in the first word the syllable is one cluster with 3 glyphs that no character maps to,
        // in the second word 2 of them are the only such glyph of their cluster
        String striyan = "स्त्रियाँ";
        String stri = "स्त्री";
        for (String[] texts : new String[][] { { striyan + " " + stri }, { stri + " " + striyan },
                { striyan, stri }, { stri, striyan }, { striyan } })
        {
            int[] glyphIds = new int[2];
            try (PDDocument document = written((stream, font) -> {
                List<ShapedGlyph> glyphs = shape(stri, font).getGlyphs();
                glyphIds[0] = glyphs.get(0).getGlyphId();
                glyphIds[1] = glyphs.get(1).getGlyphId();
                assertNull(font.getCmapLookup().getCharCodes(glyphIds[0]));
                assertNull(font.getCmapLookup().getCharCodes(glyphIds[1]));
                for (String text : texts)
                {
                    stream.showShapedText(shape(text, font));
                }
            }))
            {
                String message = String.join(", ", texts);
                PDType0Font font = fontOf(document);
                // half sa, and the conjunct of ta and ra
                assertEquals("स्", font.toUnicode(glyphIds[0]), message);
                assertEquals("त्र", font.toUnicode(glyphIds[1]), message);
                String extracted = new PDFTextStripper().getText(document).trim();
                assertEquals(sorted(String.join("", texts).replaceAll("\\s", "")),
                        sorted(extracted.replaceAll("\\s", "")), message);
            }
        }
    }

    @Test
    public void formContentStream() throws IOException
    {
        try (PDDocument document = new PDDocument())
        {
            PDType0Font font = devanagari(document);
            PDFormXObject form = new PDFormXObject();
            form.setResources(new PDResources());
            try (PDFormContentStream stream = new PDFormContentStream(form))
            {
                stream.beginText();
                stream.setFont(font, 10);
                stream.showShapedText(shape(KSHETRA, font));
                stream.endText();
            }
            String content = new String(form.getContentStream().toByteArray(),
                    StandardCharsets.ISO_8859_1);
            assertTrue(content.contains("ActualText"), content);
        }
    }

    @Test
    public void scriptsThatRequireShaping()
    {
        // devanagari, bengali, tamil
        assertTrue(ComplexScripts.requiresShaping("abc क"));
        assertTrue(ComplexScripts.requiresShaping("ক"));
        assertTrue(ComplexScripts.requiresShaping("த"));
        // latin, cyrillic, chinese
        assertFalse(ComplexScripts.requiresShaping("abc é Ж 中"));
        // right to left and Thai are handled elsewhere
        assertFalse(ComplexScripts.requiresShaping("سلام ไทย"));
        assertFalse(ComplexScripts.requiresShaping(""));
        assertFalse(ComplexScripts.requiresShaping((String) null));
    }

    private static void assertSomethingIsDrawn(PDDocument document) throws IOException
    {
        BufferedImage image = new PDFRenderer(document).renderImageWithDPI(0, 72);
        assertNotNull(image);
        int dark = 0;
        for (int x = 0; x < image.getWidth(); x++)
        {
            for (int y = 0; y < image.getHeight(); y++)
            {
                if ((image.getRGB(x, y) & 0xFF) < 128)
                {
                    dark++;
                }
            }
        }
        assertTrue(dark > 100, "dark pixels: " + dark);
    }
}
