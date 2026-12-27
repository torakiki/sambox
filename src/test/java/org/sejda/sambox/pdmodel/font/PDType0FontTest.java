/*
 * Created on 03/12/26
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.util.List;

import org.apache.fontbox.cmap.CMapParser;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSStream;
import org.sejda.sambox.pdmodel.PDDocument;

class PDType0FontTest
{
    private static final String LIBERATION_SANS = "/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf";
    private static final int SURROGATE = 0xD800;

    // what a document gets with /#2FMETA-INF#2FNOTICE
    private static final COSName FORGED_NAME = COSName.getPDFName("/META-INF/NOTICE");

    @Test
    @DisplayName("A Type0 font whose Encoding names a classpath resource fails to load with an IOException")
    void forgedEncodingName() throws IOException
    {
        var font = type0Font(FORGED_NAME);
        var e = assertThrows(IOException.class, () -> new PDType0Font(font));
        assertEquals("Invalid predefined CMap name: " + FORGED_NAME.getName(), e.getMessage());
    }

    @Test
    @DisplayName("A Type0 font whose ToUnicode names a classpath resource loads without its ToUnicode CMap")
    void forgedToUnicodeName() throws IOException
    {
        var font = type0Font(COSName.IDENTITY_H);
        font.setItem(COSName.TO_UNICODE, FORGED_NAME);
        assertEquals("LiberationSans", new PDType0Font(font).getName());
    }

    @Test
    @DisplayName("A TrueType font whose cmap gives a surrogate for a glyph is loaded and the surrogate is not written to the ToUnicode CMap")
    void surrogateInTheCmap() throws IOException
    {
        try (var document = new PDDocument(); var ttf = spy(
                new TTFParser().parse(PDType0FontTest.class.getResourceAsStream(LIBERATION_SANS))))
        {
            var cmap = ttf.getUnicodeCmapLookup();
            var surrogateThenOmega = cmap.getGlyphId(0x03A9);
            var onlySurrogate = cmap.getGlyphId(0x0391);
            var untouched = cmap.getGlyphId('A');
            doReturn(new CmapLookup()
            {
                @Override
                public int getGlyphId(int codePoint)
                {
                    return cmap.getGlyphId(codePoint);
                }

                @Override
                public List<Integer> getCharCodes(int gid)
                {
                    if (gid == surrogateThenOmega)
                    {
                        return List.of(SURROGATE, 0x03A9);
                    }
                    return gid == onlySurrogate ? List.of(SURROGATE) : cmap.getCharCodes(gid);
                }
            }).when(ttf).getUnicodeCmapLookup();

            var font = PDType0Font.load(document, ttf, false);

            try (var toUnicodeStream = font.getCOSObject()
                    .getDictionaryObject(COSName.TO_UNICODE, COSStream.class).getUnfilteredStream())
            {
                var toUnicode = new CMapParser().parse(toUnicodeStream);
                assertEquals("\u03A9", toUnicode.toUnicode(surrogateThenOmega));
                assertNull(toUnicode.toUnicode(onlySurrogate));
                assertEquals("A", toUnicode.toUnicode(untouched));
            }
        }
    }

    @Test
    @DisplayName("A Type0 font with a substitute whose cmap cannot be read fails to load with an IOException")
    void substituteWithUnreadableCmap() throws IOException
    {
        try (var substitute = spy(
                new TTFParser().parse(PDType0FontTest.class.getResourceAsStream(LIBERATION_SANS))))
        {
            doThrow(new IOException("Unknown cmap format")).when(substitute)
                    .getUnicodeCmapLookup(false);
            assertThrows(IOException.class,
                    () -> new PDType0Font(type0Font(COSName.IDENTITY_H), substitute));
        }
    }

    @Test
    @DisplayName("A Type0 font with a substitute that has no cmap fails to load with an IOException")
    void substituteWithoutCmap() throws IOException
    {
        try (var substitute = spy(
                new TTFParser().parse(PDType0FontTest.class.getResourceAsStream(LIBERATION_SANS))))
        {
            doReturn(null).when(substitute).getUnicodeCmapLookup(false);
            var e = assertThrows(IOException.class,
                    () -> new PDType0Font(type0Font(COSName.IDENTITY_H), substitute));
            assertEquals("The substitute of the font LiberationSans has no cmap", e.getMessage());
        }
    }

    @Test
    @DisplayName("The Unicode value of a code without ToUnicode comes from the cmap the CIDFontType2 has already read")
    void toUnicodeFromTheCmapAlreadyRead() throws IOException
    {
        var ttf = new TTFParser().parse(PDType0FontTest.class.getResourceAsStream(LIBERATION_SANS));
        var gid = ttf.getUnicodeCmapLookup().getGlyphId('C');
        try (var substitute = spy(ttf))
        {
            var font = new PDType0Font(type0Font(COSName.IDENTITY_H), substitute);
            assertEquals("C", font.toUnicode(gid));
            assertEquals("C", font.toUnicode(gid));
            verify(substitute).getUnicodeCmapLookup(false);
        }
    }

    /**
     * @return a Type0 font dictionary with the given Encoding and LiberationSans embedded in its
     * CIDFontType2 descendant
     */
    private static COSDictionary type0Font(COSName encoding) throws IOException
    {
        var fontFile = new COSStream();
        try (var out = fontFile.createFilteredStream(); var ttf = PDType0FontTest.class.getResourceAsStream(
                "/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf"))
        {
            ttf.transferTo(out);
        }
        var fontName = COSName.getPDFName("LiberationSans");
        var descriptor = COSDictionary.of(COSName.TYPE, COSName.FONT_DESC, COSName.FONT_NAME,
                fontName, COSName.FONT_FILE2, fontFile);
        var descendant = COSDictionary.of(COSName.TYPE, COSName.FONT, COSName.SUBTYPE,
                COSName.CID_FONT_TYPE2, COSName.BASE_FONT, fontName);
        descendant.setItem(COSName.FONT_DESC, descriptor);
        var font = COSDictionary.of(COSName.TYPE, COSName.FONT, COSName.SUBTYPE, COSName.TYPE0,
                COSName.BASE_FONT, fontName);
        font.setItem(COSName.ENCODING, encoding);
        font.setItem(COSName.DESCENDANT_FONTS, new COSArray(descendant));
        return font;
    }
}
