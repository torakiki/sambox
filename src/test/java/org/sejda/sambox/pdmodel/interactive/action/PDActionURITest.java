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
package org.sejda.sambox.pdmodel.interactive.action;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSString;

/**
 * @author Tilman Hausherr
 */
public class PDActionURITest
{
    /**
     * PDFBOX-3913: Check that URIs encoded in UTF-8 are also supported. PDFBOX-3946: Check that there is no NPE if URI
     * missing.
     */
    @Test
    public void testUTF8URI()
    {
        PDActionURI actionURI = new PDActionURI();
        assertNull(actionURI.getURI());
        actionURI.getCOSObject().setItem(COSName.URI,
                COSString.newInstance("http://経営承継.com/".getBytes(StandardCharsets.UTF_8)));
        assertEquals("http://経営承継.com/", actionURI.getURI());
    }

    /**
     * PDFBOX-3913: Check that URIs encoded in UTF16 (BE) are also supported.
     *
     * @throws IOException
     */
    @Test
    public void testUTF16BEURI() throws IOException
    {
        PDActionURI actionURI = new PDActionURI();

        // found in govdocs file 534948.pdf
        COSString utf16URI = COSString.parseHex("FEFF0068007400740070003A002F002F00770077"
                + "0077002E006E00610070002E006500640075002F0063006100740061006C006F006700"
                + "2F00310031003100340030002E00680074006D006C");
        actionURI.getCOSObject().setItem(COSName.URI, utf16URI);
        assertEquals("http://www.nap.edu/catalog/11140.html", actionURI.getURI());
    }

    /**
     * PDFBOX-3913: Check that URIs encoded in UTF16 (LE) are also supported.
     *
     * @throws IOException
     */
    @Test
    public void testUTF16LEURI() throws IOException
    {
        PDActionURI actionURI = new PDActionURI();

        COSString utf16URI = COSString.parseHex("FFFE68007400740070003A00");
        actionURI.getCOSObject().setItem(COSName.URI, utf16URI);
        assertEquals("http:", actionURI.getURI());
    }

    @Test
    public void testUTF7URI()
    {
        PDActionURI actionURI = new PDActionURI();
        actionURI.setURI("http://pdfbox.apache.org/");
        assertEquals("http://pdfbox.apache.org/", actionURI.getURI());
    }

    @Test
    public void setURIWritesUTF8()
    {
        PDActionURI actionURI = new PDActionURI();
        actionURI.setURI("http://経営承継.com/café");
        assertArrayEquals("http://経営承継.com/café".getBytes(StandardCharsets.UTF_8),
                actionURI.getCOSObject().getDictionaryObject(COSName.URI, COSString.class)
                        .getBytes());
        assertEquals("http://経営承継.com/café", actionURI.getURI());
    }

    @Test
    public void setURIRoundTripsLatinCharacters()
    {
        PDActionURI actionURI = new PDActionURI();
        actionURI.setURI("http://example.com/café");
        assertEquals("http://example.com/café", actionURI.getURI());
    }

    @Test
    public void setNullURIRemovesTheEntry()
    {
        PDActionURI actionURI = new PDActionURI();
        actionURI.setURI("http://example.com/");
        actionURI.setURI(null);
        assertFalse(actionURI.getCOSObject().containsKey(COSName.URI));
        assertNull(actionURI.getURI());
    }

    @Test
    public void utf8ByteOrderMarkIsRemoved() throws IOException
    {
        PDActionURI actionURI = new PDActionURI();
        actionURI.getCOSObject().setItem(COSName.URI, COSString.parseHex("EFBBBF687474703A"));
        assertEquals("http:", actionURI.getURI());
    }

    @Test
    public void notUTF8IsReadAsPDFDocEncoding() throws IOException
    {
        PDActionURI actionURI = new PDActionURI();
        // "http:caf" followed by 0xE9 and 0xA0: not valid UTF-8, "é€" in PDFDocEncoding (0xA0 is a no-break space in Latin-1)
        actionURI.getCOSObject().setItem(COSName.URI, COSString.parseHex("687474703A636166E9A0"));
        assertEquals("http:café€", actionURI.getURI());
    }
}
