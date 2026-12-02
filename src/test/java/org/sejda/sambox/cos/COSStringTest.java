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
package org.sejda.sambox.cos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.TestUtils;

/**
 * @author Andrea Vacondio
 *
 */
public class COSStringTest
{
    @Test
    public void equals()
    {
        TestUtils.testEqualsAndHashCodes(COSString.parseLiteral("Chuck"),
                COSString.parseLiteral("Chuck"), COSString.parseLiteral("Chuck"),
                COSString.parseLiteral("Norris"));
    }

    @Test
    public void sameTextWithDifferentEncodingsHasSameHashCode()
    {
        var pdfDocEncoded = COSString.parseLiteral("A");
        var utf16BE = COSString.newInstance(new byte[] { (byte) 0xFE, (byte) 0xFF, 0x00, 0x41 });
        var utf16LE = COSString.newInstance(new byte[] { (byte) 0xFF, (byte) 0xFE, 0x41, 0x00 });
        var utf8 = COSString.newInstance(
                new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 0x41 });
        assertEquals(pdfDocEncoded, utf16BE);
        assertEquals(pdfDocEncoded.hashCode(), utf16BE.hashCode());
        assertEquals(pdfDocEncoded, utf16LE);
        assertEquals(pdfDocEncoded.hashCode(), utf16LE.hashCode());
        assertEquals(pdfDocEncoded, utf8);
        assertEquals(pdfDocEncoded.hashCode(), utf8.hashCode());
    }

    @Test
    public void forceHexFormIsPartOfEqualsAndHashCode()
    {
        var plain = COSString.parseLiteral("A");
        var hex = COSString.parseLiteral("A");
        hex.setForceHexForm(true);
        assertNotEquals(plain, hex);
        assertNotEquals(plain.hashCode(), hex.hashCode());
    }

    @Test
    public void fromHex() throws IOException
    {
        String expected = "Quick and simple test";
        String hexForm = createHex(expected);
        COSString victim = COSString.parseHex(hexForm);
        assertTrue(victim.isForceHexForm());
        assertEquals("Quick and simple test", new String(victim.getBytes()));
    }

    @Test
    public void failingParseHex()
    {
        String hexForm = createHex("Quick and simple test");
        assertThrows(IOException.class, () -> COSString.parseHex(hexForm + "xx"));
    }

    @Test
    public void compareFromHexString() throws IOException
    {
        COSString test1 = COSString.parseHex("000000FF000000");
        COSString test2 = COSString.parseHex("000000FF00FFFF");
        assertNotEquals(test1.toHexString(), test2.toHexString());
    }

    @Test
    public void hexOddDigits() throws IOException
    {
        COSString test1 = COSString.parseHex("000000FF000000");
        COSString test2 = COSString.parseHex("000000FF00000");
        assertEquals(test1.toHexString(), test2.toHexString());
    }

    @Test
    public void unicodeParseLiteral()
    {
        String theString = "\u4e16";
        assertTrue(COSString.parseLiteral(theString).getString().equals(theString));
    }

    @Test
    public void asciiParseLiteral() throws UnsupportedEncodingException
    {
        String textAscii = "This is some regular text. It should all be expressable in ASCII";
        String stringAscii = COSString.parseLiteral(textAscii).getString();
        assertTrue(stringAscii.equals(textAscii));
        // should be stored as ISO-8859-1 because they only contain chars in the range 0..255
        assertEquals(textAscii, new String(stringAscii.getBytes(), StandardCharsets.ISO_8859_1));
    }

    @Test
    public void unitocde8BitsParseLiteral()
    {
        /** En français où les choses sont accentués. En español, así */
        String text8Bit = "En fran\u00e7ais o\u00f9 les choses sont accentu\u00e9s. En espa\u00f1ol, as\u00ed";
        COSString string8Bit = COSString.parseLiteral(text8Bit);
        assertTrue(string8Bit.getString().equals(text8Bit));
        assertEquals(text8Bit, new String(string8Bit.getBytes(), StandardCharsets.ISO_8859_1));
    }

    @Test
    public void unitocdeHighBitsParseLiteral() throws UnsupportedEncodingException
    {
        // をクリックしてく
        String textHighBits = "\u3092\u30af\u30ea\u30c3\u30af\u3057\u3066\u304f";
        COSString stringHighBits = COSString.parseLiteral(textHighBits);
        assertTrue(stringHighBits.getString().equals(textHighBits));
        // The japanese text contains high bits so must be stored as big endian UTF-16
        assertEquals(textHighBits, new String(stringHighBits.getBytes(), "UnicodeBig"));
    }

    @Test
    public void bytes()
    {
        byte[] bytes = "TheString".getBytes();
        COSString other = COSString.parseLiteral("A string");
        other.setValue(bytes);
        assertEquals(COSString.newInstance(bytes), other);
    }

    @Test
    public void nullSafe()
    {
        assertNull(COSString.parseLiteral(null));
    }

    @Test
    public void negativeForceHex()
    {
        String value = "A string without Line feed";
        assertFalse(new COSString(value.getBytes()).isForceHexForm());
    }

    @Test
    public void forceHexIfNonASCII()
    {
        String value = "A string with \n Line feed";
        assertTrue(new COSString(value.getBytes()).isForceHexForm());
    }

    @Test
    public void forceHexIfNonASCIIAgain()
    {
        assertTrue(new COSString(new byte[] { -1, 3, 4, 5 }).isForceHexForm());
    }

    private static String createHex(String str)
    {
        StringBuilder sb = new StringBuilder();
        for (char c : str.toCharArray())
        {
            sb.append(Integer.toString(c, 16));
        }
        return sb.toString().toUpperCase();
    }

    @Test
    public void utf8EncodedStrings()
    {
        String text = "Det är kallt vid -30°";
        byte[] utf8Bytes = text.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(3 + utf8Bytes.length);
        // Put the BOM bytes (0xEF, 0xBB, 0xBF)
        buffer.put((byte) 0xEF);
        buffer.put((byte) 0xBB);
        buffer.put((byte) 0xBF);

        //Put the original data
        buffer.put(utf8Bytes);

        assertEquals(text, new COSString(buffer.array()).getString());
    }

    @Test
    public void parseLiteralEmptyString()
    {
        var value = COSString.parseLiteral("");
        var empty = COSString.newInstance(new byte[0]);
        assertEquals(0, value.getBytes().length);
        assertTrue(value.getString().isEmpty());
        assertFalse(value.isForceHexForm());
        assertEquals(empty, value);
        assertEquals(empty.hashCode(), value.hashCode());
    }

    /**
     * "þÿ" is FE FF in PDFDocEncoding, the UTF-16BE byte order mark, so a string starting with it
     * must not be stored as PDFDocEncoding.
     */
    @Test
    public void parseLiteralStartingWithUTF16BEByteOrderMark()
    {
        var text = "\u00FE\u00FFAB";
        assertEquals(text, COSString.parseLiteral(text).getString());
    }

    /**
     * "ÿþ" is FF FE in PDFDocEncoding, the UTF-16LE byte order mark, so a string starting with it
     * must not be stored as PDFDocEncoding.
     */
    @Test
    public void parseLiteralStartingWithUTF16LEByteOrderMark()
    {
        var text = "\u00FF\u00FEAB";
        assertEquals(text, COSString.parseLiteral(text).getString());
    }

    /**
     * "ï»¿" is EF BB BF in PDFDocEncoding, the UTF-8 byte order mark, so a string starting with it
     * must not be stored as PDFDocEncoding.
     */
    @Test
    public void parseLiteralStartingWithUTF8ByteOrderMark()
    {
        var text = "\u00EF\u00BB\u00BFAB";
        assertEquals(text, COSString.parseLiteral(text).getString());
    }

    @Test
    public void parseLiteralOnlyByteOrderMark()
    {
        // þÿ
        var text = "\u00FE\u00FF";
        var value = COSString.parseLiteral(text);
        assertEquals(text, value.getString());
        assertNotEquals(COSString.parseLiteral(""), value);
    }

    @Test
    public void parseLiteralWithoutByteOrderMarkIsPDFDocEncoded()
    {
        // þAB
        assertEquals(3, COSString.parseLiteral("\u00FEAB").getBytes().length);
        // ABþÿ
        assertEquals(4, COSString.parseLiteral("AB\u00FE\u00FF").getBytes().length);
    }

    /**
     * PDFBOX-3881: Test that if String has only the BOM, that it be an empty string.
     *
     * @throws IOException
     */
    @Test
    public void testEmptyStringWithBOM() throws IOException
    {
        assertTrue(COSString.parseHex("FEFF").getString().isEmpty());
        assertTrue(COSString.parseHex("FFFE").getString().isEmpty());
        assertTrue(COSString.parseHex("EFBBBF").getString().isEmpty());
    }
}
