/*
 * Created on 14/12/26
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.io.InputStream;

import org.apache.fontbox.ttf.CmapSubtable;
import org.apache.fontbox.ttf.CmapTable;
import org.apache.fontbox.ttf.TTFParser;
import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.font.encoding.DictionaryEncoding;
import org.sejda.sambox.pdmodel.font.encoding.WinAnsiEncoding;

public class PDTrueTypeFontTest
{
    @Test
    public void duplicateCodesSelectTheGlyphsOfSpaceAndHyphen() throws IOException
    {
        var font = PDTrueTypeFont.load(liberationSans(), WinAnsiEncoding.INSTANCE);
        assertNotEquals(0, font.codeToGID(040));
        assertEquals(font.codeToGID(040), font.codeToGID(0240));
        assertEquals(font.codeToGID(055), font.codeToGID(0255));
    }

    @Test
    public void duplicateCodeFallsBackToTheGlyphOfItsMeaning() throws IOException
    {
        // Arimo subset with only the nonbreaking space, a glyph of its own in Arimo
        var font = loadArimoNbspaceSubset();
        assertNotEquals(0, font.codeToGID(0240));
        assertEquals(font.getTrueTypeFont().getUnicodeCmapLookup(false).getGlyphId(0x00A0),
                font.codeToGID(0240));
    }

    @Test
    public void embeddedWidthMatchesTheFallbackGlyph() throws IOException
    {
        var font = loadArimoNbspaceSubset();
        assertEquals(278, font.getWidth(0240));
        assertEquals(Math.round(font.getWidthFromFont(0240)), font.getWidth(0240));
    }

    @Test
    public void symbolicFlagPreservesTheWinAnsiFallbackGlyph() throws IOException
    {
        var font = loadArimoNbspaceSubset();
        font.getFontDescriptor().setNonSymbolic(false);
        font.getFontDescriptor().setSymbolic(true);
        var symbolic = new PDTrueTypeFont(font.getCOSObject(), font.getTrueTypeFont());
        int expected = font.getTrueTypeFont().getUnicodeCmapLookup(false).getGlyphId(0x00A0);
        assertNotEquals(0, expected);
        assertEquals(expected, symbolic.codeToGID(0240));
    }

    @Test
    public void explicitNbspaceSelectsTheMacRomanCmapGlyph() throws IOException
    {
        var differences = new COSArray(COSInteger.get(0240), COSName.getPDFName("nbspace"));
        var encoding = new DictionaryEncoding(COSName.WIN_ANSI_ENCODING, differences);
        try (var ttf = new TTFParser().parse(liberationSans()))
        {
            var font = PDTrueTypeFont.load(ttf, encoding);
            var cmap = ttf.getCmap();
            var macRoman = cmap.getSubtable(CmapTable.PLATFORM_MACINTOSH,
                    CmapTable.ENCODING_MAC_ROMAN);
            cmap.setCmaps(new CmapSubtable[] { macRoman });
            var macOnly = new PDTrueTypeFont(font.getCOSObject(), ttf);
            int expected = macRoman.getGlyphId(0312);
            assertNotEquals(0, expected);
            assertEquals(expected, macOnly.codeToGID(0240));
        }
    }

    @Test
    public void duplicateCodesMeanNonbreakingSpaceAndSoftHyphen() throws IOException
    {
        var font = PDTrueTypeFont.load(liberationSans(), WinAnsiEncoding.INSTANCE);
        assertEquals("\u00A0", font.toUnicode(0240));
        assertEquals("\u00AD", font.toUnicode(0255));
    }

    private static PDTrueTypeFont loadArimoNbspaceSubset() throws IOException
    {
        return PDTrueTypeFont.load(
                PDTrueTypeFontTest.class.getResourceAsStream("arimo-nbspace-subset.ttf"),
                WinAnsiEncoding.INSTANCE);
    }

    private static InputStream liberationSans()
    {
        return PDTrueTypeFontTest.class.getResourceAsStream(
                "/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf");
    }
}
