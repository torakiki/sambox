/*
 * Created on 27/12/26
 * Copyright 2026 by Sober Lemur S.r.l. (info@soberlemur.com).
 *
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
package org.sejda.sambox.pdmodel.font;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The tests for PDFBOX-2854, PDFBOX-3757 and PDFBOX-5230 come from the TTFSubsetterTest of
 * FontBox.
 */
class TTFSubsetterTest
{
    private static final String LIBERATION_SANS = "/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf";

    @Test
    void os2TableWithTheFieldsOfItsVersion() throws IOException
    {
        try (var font = liberationSans())
        {
            var subsetter = new TTFSubsetter(font);
            subsetter.add('A');
            subsetter.add('B');
            try (var subset = subsetOf(subsetter))
            {
                var fontTable = font.getOS2Windows();
                var table = subset.getOS2Windows();
                assertEquals(3, table.getVersion());
                assertEquals(96, table.getLength());
                assertEquals('A', table.getFirstCharIndex());
                assertEquals('B', table.getLastCharIndex());
                assertEquals(fontTable.getCodePageRange1(), table.getCodePageRange1());
                assertEquals(fontTable.getCodePageRange2(), table.getCodePageRange2());
                assertEquals(fontTable.getHeight(), table.getHeight());
                assertEquals(fontTable.getCapHeight(), table.getCapHeight());
                assertEquals(fontTable.getDefaultChar(), table.getDefaultChar());
                assertEquals(fontTable.getBreakChar(), table.getBreakChar());
                assertEquals(fontTable.getMaxContext(), table.getMaxContext());
            }
        }
    }

    @Test
    @DisplayName("PDFBOX-2854: empty subset with all the tables")
    void emptySubset() throws IOException
    {
        try (var font = liberationSans(); var subset = subsetOf(new TTFSubsetter(font)))
        {
            assertEquals(1, subset.getNumberOfGlyphs());
            assertEquals(0, subset.nameToGID(".notdef"));
            assertNotNull(subset.getGlyph().getGlyph(0));
        }
    }

    @Test
    @DisplayName("PDFBOX-2854: empty subset with selected tables")
    void emptySubsetWithSelectedTables() throws IOException
    {
        var tables = List.of("head", "hhea", "loca", "maxp", "cvt ", "prep", "glyf", "hmtx", "fpgm",
                "gasp");
        try (var font = liberationSans(); var subset = subsetOf(new TTFSubsetter(font, tables)))
        {
            assertEquals(1, subset.getNumberOfGlyphs());
            assertEquals(0, subset.nameToGID(".notdef"));
            assertNotNull(subset.getGlyph().getGlyph(0));
        }
    }

    @Test
    @DisplayName("PDFBOX-2854: subset with one glyph")
    void subsetWithOneGlyph() throws IOException
    {
        try (var font = liberationSans())
        {
            var subsetter = new TTFSubsetter(font);
            subsetter.add('a');
            try (var subset = subsetOf(subsetter))
            {
                assertEquals(2, subset.getNumberOfGlyphs());
                assertEquals(0, subset.nameToGID(".notdef"));
                assertEquals(1, subset.nameToGID("a"));
                assertNotNull(subset.getGlyph().getGlyph(0));
                assertNotNull(subset.getGlyph().getGlyph(1));
                assertNull(subset.getGlyph().getGlyph(2));
                assertEquals(font.getAdvanceWidth(font.nameToGID("a")),
                        subset.getAdvanceWidth(subset.nameToGID("a")));
                assertEquals(font.getHorizontalMetrics().getLeftSideBearing(font.nameToGID("a")),
                        subset.getHorizontalMetrics().getLeftSideBearing(subset.nameToGID("a")));
            }
        }
    }

    @Test
    @DisplayName("PDFBOX-3757: glyph names that are not in WGL4Names are not shuffled")
    void glyphNamesAreNotShuffled() throws IOException
    {
        try (var font = liberationSans())
        {
            var subsetter = new TTFSubsetter(font);
            subsetter.add('\u00D6');
            subsetter.add('\u200A');
            try (var subset = subsetOf(subsetter))
            {
                assertEquals(5, subset.getNumberOfGlyphs());
                assertEquals(0, subset.nameToGID(".notdef"));
                assertEquals(1, subset.nameToGID("O"));
                assertEquals(2, subset.nameToGID("Odieresis"));
                assertEquals(3, subset.nameToGID("uni200A"));
                assertEquals(4, subset.nameToGID("dieresis.uc"));

                var post = subset.getPostScript();
                assertEquals(".notdef", post.getName(0));
                assertEquals("O", post.getName(1));
                assertEquals("Odieresis", post.getName(2));
                assertEquals("uni200A", post.getName(3));
                assertEquals("dieresis.uc", post.getName(4));

                assertTrue(subset.getPath("uni200A").getBounds2D().isEmpty());
                assertFalse(subset.getPath("dieresis.uc").getBounds2D().isEmpty());
            }
        }
    }

    @Test
    @DisplayName("PDFBOX-5230: glyphs forced to be invisible")
    void glyphsForcedToBeInvisible() throws IOException
    {
        try (var font = liberationSans())
        {
            var subsetter = new TTFSubsetter(font);
            subsetter.add('A');
            subsetter.add('B');
            subsetter.add('\u200C');
            try (var subset = subsetOf(subsetter))
            {
                assertEquals(4, subset.getNumberOfGlyphs());
                assertFalse(subset.getPath("A").getBounds2D().isEmpty());
                assertFalse(subset.getPath("B").getBounds2D().isEmpty());
                assertFalse(subset.getPath("uni200C").getBounds2D().isEmpty());
                assertNotEquals(0, subset.getWidth("A"));
                assertNotEquals(0, subset.getWidth("B"));
                assertEquals(0, subset.getWidth("uni200C"));
            }

            subsetter.forceInvisible('B');
            subsetter.forceInvisible('\u200C');
            try (var subset = subsetOf(subsetter))
            {
                assertEquals(4, subset.getNumberOfGlyphs());
                assertEquals(1, subset.nameToGID("A"));
                assertEquals(2, subset.nameToGID("B"));
                assertEquals(3, subset.nameToGID("uni200C"));
                assertFalse(subset.getPath("A").getBounds2D().isEmpty());
                assertTrue(subset.getPath("B").getBounds2D().isEmpty());
                assertTrue(subset.getPath("uni200C").getBounds2D().isEmpty());
                assertNotEquals(0, subset.getWidth("A"));
                assertEquals(0, subset.getWidth("B"));
                assertEquals(0, subset.getWidth("uni200C"));
            }
        }
    }

    @Test
    @DisplayName("PDFBOX-6085: glyph that follows an invisible one")
    void glyphThatFollowsAnInvisibleOne() throws IOException
    {
        try (var font = liberationSans())
        {
            var subsetter = new TTFSubsetter(font);
            subsetter.add('A');
            subsetter.add('C');
            subsetter.add('E');
            subsetter.forceInvisible('C');
            try (var subset = subsetOf(subsetter))
            {
                assertTrue(subset.getPath("C").getBounds2D().isEmpty());
                assertEquals(font.getPath("E").getBounds2D(), subset.getPath("E").getBounds2D());
            }
        }
    }

    private TrueTypeFont liberationSans() throws IOException
    {
        return new TTFParser().parse(getClass().getResourceAsStream(LIBERATION_SANS));
    }

    private TrueTypeFont subsetOf(TTFSubsetter subsetter) throws IOException
    {
        var out = new ByteArrayOutputStream();
        subsetter.writeToStream(out);
        return new TTFParser(true).parse(new ByteArrayInputStream(out.toByteArray()));
    }
}
