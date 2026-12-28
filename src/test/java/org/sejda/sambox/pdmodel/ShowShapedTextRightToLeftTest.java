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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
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
import org.sejda.sambox.pdmodel.font.shaping.ComplexScripts;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.font.shaping.TextShaper;
import org.sejda.sambox.text.PDFTextStripper;

/**
 * Text written right to left (arabic): shown as shaped glyphs in the order they are drawn.
 */
public class ShowShapedTextRightToLeftTest
{
    private static final String ARABIC_FONT = "/org/sejda/sambox/pdmodel/font/NotoNaskhArabic-Regular.ttf";
    // salam: seen, lam, alef, meem. Lam and alef are drawn as one ligature
    private static final String SALAM = "\u0633\u0644\u0627\u0645";
    // beh three times: the same letter in its initial, medial and final form
    private static final String BEH_BEH_BEH = "\u0628\u0628\u0628";
    private static final int BEH = 0x0628;
    // beh with a fatha above it, beh
    private static final String BEH_FATHA_BEH = "\u0628\u064E\u0628";

    private static PDType0Font arabic(PDDocument document) throws IOException
    {
        return PDType0Font.load(document, PDFont.class.getResourceAsStream(ARABIC_FONT));
    }

    /**
     * What an application does to shape a run of text written right to left, here with the text
     * layout of the JDK (HarfBuzz), which returns the glyphs in the order they are drawn. Enough
     * for the texts of these tests: every glyph is a cluster with the characters up to the one of
     * the glyph drawn before it (which comes later in the text).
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
                text.toCharArray(), 0, text.length(), Font.LAYOUT_RIGHT_TO_LEFT);
        int count = vector.getNumGlyphs();
        List<ShapedGlyph> glyphs = new ArrayList<>();
        int end = text.length();
        for (int i = 0; i < count; i++)
        {
            int start = vector.getGlyphCharIndex(i);
            Point2D position = vector.getGlyphPosition(i);
            glyphs.add(new ShapedGlyph(vector.getGlyphCode(i), (float) position.getX(),
                    (float) -position.getY(), start, end));
            end = start;
        }
        return new ShapedText(text, glyphs, (float) vector.getGlyphPosition(count).getX(), true);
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
            PDType0Font font = arabic(document);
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

    // letters instead of the forms they take in a word
    private static String letters(String text)
    {
        return Normalizer.normalize(text, Normalizer.Form.NFKC);
    }

    @Test
    public void lettersJoinAndAreWrittenInTheOrderTheyAreDrawn() throws IOException
    {
        int[] glyphIds = new int[3];
        int[] isolated = new int[1];
        try (PDDocument document = written((stream, font) -> {
            ShapedText shaped = shape(BEH_BEH_BEH, font);
            assertTrue(shaped.isRightToLeft());
            assertEquals(3, shaped.getGlyphs().size());
            isolated[0] = font.getCmapLookup().getGlyphId(BEH);
            for (int i = 0; i < 3; i++)
            {
                glyphIds[i] = shaped.getGlyphs().get(i).getGlyphId();
                // none is the glyph the character maps to, which is the letter by itself
                assertNotEquals(isolated[0], glyphIds[i]);
            }
            // three forms of the letter
            assertEquals(3, Arrays.stream(glyphIds).distinct().count());
            // the last letter of the text is drawn first, on the left
            assertEquals(2, shaped.getGlyphs().get(0).getClusterStart());
            assertEquals(0, shaped.getGlyphs().get(2).getClusterStart());
            stream.showShapedText(shaped);
        }))
        {
            String content = contentOf(document);
            assertTrue(content.contains(hex(glyphIds[0]) + hex(glyphIds[1]) + hex(glyphIds[2])),
                    content);
            // every glyph has the text of its letter: nothing to mark
            assertFalse(content.contains("ActualText"), content);

            PDType0Font font = fontOf(document);
            assertTrue(font.isEmbedded());
            for (int glyphId : glyphIds)
            {
                assertNotEquals(0, font.codeToGID(glyphId));
                assertEquals("\u0628", letters(font.toUnicode(glyphId)));
            }
            assertEquals(BEH_BEH_BEH, letters(new PDFTextStripper().getText(document).trim()));
        }
    }

    @Test
    public void wordIsReadBackInTheOrderOfTheText() throws IOException
    {
        try (PDDocument document = written(
                (stream, font) -> stream.showShapedText(shape(SALAM, font))))
        {
            assertFalse(contentOf(document).contains("ActualText"));
            assertEquals(SALAM, letters(new PDFTextStripper().getText(document).trim()));
        }
    }

    @Test
    public void marksAreMovedWhereTheShaperPlacedThem() throws IOException
    {
        try (PDDocument document = written((stream, font) -> {
            ShapedText shaped = shape(BEH_FATHA_BEH, font);
            assertEquals(3, shaped.getGlyphs().size());
            // the mark is raised above its letter
            assertTrue(shaped.getGlyphs().stream().anyMatch(glyph -> glyph.getY() != 0));
            stream.showShapedText(shaped);
        }))
        {
            String content = contentOf(document);
            // raised, and back on the line after the text
            assertTrue(content.matches("(?s).*\\d Ts\n.*\n0 Ts\n.*"), content);
            assertFalse(content.contains("ActualText"), content);
            assertEquals(BEH_FATHA_BEH, letters(new PDFTextStripper().getText(document).trim()));
        }
    }

    @Test
    public void clusterWhoseGlyphsCannotEachHaveATextIsMarked() throws IOException
    {
        try (PDDocument document = written((stream, font) -> {
            int beh = font.getCmapLookup().getGlyphId(BEH);
            int meem = font.getCmapLookup().getGlyphId(0x0645);
            int fatha = font.getCmapLookup().getGlyphId(0x064E);
            // meem, then a beh drawn with two glyphs
            List<ShapedGlyph> glyphs = Arrays.asList(new ShapedGlyph(fatha, 0, 0, 1, 2),
                    new ShapedGlyph(beh, 0, 0, 1, 2), new ShapedGlyph(meem, 600, 0, 0, 1));
            stream.showShapedText(new ShapedText("\u0645\u0628", glyphs, 1200, true));
        }))
        {
            String content = contentOf(document);
            // only the cluster of the beh is marked, with its text
            assertTrue(content.contains("/Span <</ActualText <FEFF0628>>> BDC"), content);
            assertEquals(1, content.split("BDC", -1).length - 1, content);
            assertTrue(content.contains("EMC"), content);
        }
    }

    @Test
    public void clustersOfRightToLeftTextAreInReverseOrder()
    {
        List<ShapedGlyph> reversed = Arrays.asList(new ShapedGlyph(1, 0, 0, 1, 2),
                new ShapedGlyph(2, 500, 0, 0, 1));
        assertNotNull(new ShapedText("ab", reversed, 1000, true));
        assertThrows(IllegalArgumentException.class, () -> new ShapedText("ab", reversed, 1000));
        assertThrows(IllegalArgumentException.class,
                () -> new ShapedText("ab", reversed, 1000, false));

        List<ShapedGlyph> ordered = Arrays.asList(new ShapedGlyph(1, 0, 0, 0, 1),
                new ShapedGlyph(2, 500, 0, 1, 2));
        assertFalse(new ShapedText("ab", ordered, 1000).isRightToLeft());
        assertThrows(IllegalArgumentException.class,
                () -> new ShapedText("ab", ordered, 1000, true));
    }

    @Test
    public void shapersThatOnlyShapeLeftToRightDoNotShapeRightToLeft() throws IOException
    {
        ShapedText shaped = new ShapedText("a", Arrays.asList(new ShapedGlyph(1, 0, 0, 0, 1)), 500);
        TextShaper leftToRight = (text, font) -> shaped;
        assertEquals(shaped, leftToRight.shape("a", null, false));
        assertNull(leftToRight.shape("a", null, true));
    }

    @Test
    public void arabicRequiresShaping()
    {
        assertTrue(ComplexScripts.requiresShaping(SALAM));
        // persian and urdu letters, syriac
        assertTrue(ComplexScripts.requiresShaping("\u06AF\u06CC"));
        assertTrue(ComplexScripts.requiresShaping("\u0710"));
        // the line that stretches a word joins its letters
        assertTrue(ComplexScripts.requiresShaping(0x0640));
        // letters already in the form they are drawn in
        assertFalse(ComplexScripts.requiresShaping("\uFE91\uFEE0\uFB58"));
        // hebrew letters do not change
        assertFalse(ComplexScripts.requiresShaping("\u05E9\u05DC\u05D5\u05DD"));
    }

    @Test
    public void directionOfARun()
    {
        assertTrue(ComplexScripts.isRightToLeft(SALAM));
        assertTrue(ComplexScripts.isRightToLeft("\u05E9\u05DC\u05D5\u05DD"));
        // marks and digits have no direction of their own
        assertTrue(ComplexScripts.isRightToLeft("\u064E12 " + SALAM));
        assertFalse(ComplexScripts.isRightToLeft("abc " + SALAM));
        assertFalse(ComplexScripts.isRightToLeft("\u0915\u093E"));
        assertFalse(ComplexScripts.isRightToLeft("123"));
        assertFalse(ComplexScripts.isRightToLeft(""));
        assertFalse(ComplexScripts.isRightToLeft((String) null));
    }
}
