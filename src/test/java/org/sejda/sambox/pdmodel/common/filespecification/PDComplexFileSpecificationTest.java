/*
 * Created on 09/12/26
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
package org.sejda.sambox.pdmodel.common.filespecification;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;

class PDComplexFileSpecificationTest
{
    @Test
    void filenamePrefersFOverPlatformNames() throws IOException
    {
        try (var doc = multiFormatAttachment())
        {
            assertEquals("Test.txt", attachment(doc).getFilename());
        }
    }

    @Test
    void bestEmbeddedFilePrefersFOverPlatformStreams() throws IOException
    {
        try (var doc = multiFormatAttachment())
        {
            assertEquals("This is the contents of a non os specific embedded file",
                    text(attachment(doc).getBestEmbeddedFile()));
        }
    }

    @Test
    void filenamePrefersUnicodeName()
    {
        var dict = new COSDictionary();
        dict.setString(COSName.UF, "unicode.txt");
        dict.setString(COSName.F, "file.txt");

        assertEquals("unicode.txt", new PDComplexFileSpecification(dict).getFilename());
    }

    @Test
    void filenameFromPlatformNameWhenFIsMissing()
    {
        var dict = new COSDictionary();
        dict.setString(COSName.UNIX, "unix.txt");

        assertEquals("unix.txt", new PDComplexFileSpecification(dict).getFilename());
    }

    @Test
    void bestEmbeddedFilePrefersUnicodeStream() throws IOException
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setEmbeddedFile(embedded("file"));
        spec.setEmbeddedFileUnicode(embedded("unicode"));

        assertEquals("unicode", text(spec.getBestEmbeddedFile()));
    }

    @Test
    void embeddedFileReadFromTheCurrentEFDictionary() throws IOException
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setEmbeddedFile(embedded("first"));
        assertEquals("first", text(spec.getEmbeddedFile()));
        var replacement = new COSDictionary();
        replacement.setItem(COSName.F, embedded("second"));
        spec.getCOSObject().setItem(COSName.EF, replacement);

        assertEquals("second", text(spec.getEmbeddedFile()));
    }

    @Test
    void embeddedFileSetAfterTheEFDictionaryWasRemoved() throws IOException
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setEmbeddedFile(embedded("first"));
        assertEquals("first", text(spec.getEmbeddedFile()));
        spec.getCOSObject().removeItem(COSName.EF);
        spec.setEmbeddedFile(embedded("second"));

        var reread = new PDComplexFileSpecification(spec.getCOSObject());
        assertEquals("second", text(reread.getEmbeddedFile()));
    }

    @Test
    void removingTheOnlyEmbeddedFileRemovesTheEFDictionary() throws IOException
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setEmbeddedFile(embedded("only"));
        spec.setEmbeddedFile(null);

        assertNull(spec.getCOSObject().getItem(COSName.EF));
    }

    @Test
    void removingOneEmbeddedFileKeepsTheOther() throws IOException
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setEmbeddedFile(embedded("file"));
        spec.setEmbeddedFileUnicode(embedded("unicode"));
        spec.setEmbeddedFile(null);

        assertNull(spec.getEmbeddedFile());
        assertEquals("unicode", text(spec.getEmbeddedFileUnicode()));
    }

    @Test
    void removingAnEmbeddedFileThatIsNotThere()
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setEmbeddedFile(null);

        assertNull(spec.getCOSObject().getItem(COSName.EF));
    }

    @Test
    void equalWhenWrappingTheSameDictionary()
    {
        var dict = new COSDictionary();

        assertEquals(new PDComplexFileSpecification(dict), new PDComplexFileSpecification(dict));
        assertNotEquals(new PDComplexFileSpecification(dict), new PDComplexFileSpecification(null));
    }

    @Test
    void afRelationshipDefaultsToUnspecified()
    {
        assertEquals(COSName.UNSPECIFIED, new PDComplexFileSpecification(null).getAFRelationship());
    }

    @Test
    void afRelationshipIsWrittenAsAName()
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setAFRelationship(COSName.getPDFName("Data"));

        assertEquals(COSName.getPDFName("Data"), spec.getAFRelationship());
        assertEquals(COSName.getPDFName("Data"),
                spec.getCOSObject().getItem(COSName.AF_RELATIONSHIP));
    }

    @Test
    void afRelationshipThatIsNotANameIsUnspecified()
    {
        var spec = new PDComplexFileSpecification(null);
        spec.getCOSObject().setString(COSName.AF_RELATIONSHIP, "Data");

        assertEquals(COSName.UNSPECIFIED, spec.getAFRelationship());
    }

    @Test
    void nullAFRelationshipRemovesTheEntry()
    {
        var spec = new PDComplexFileSpecification(null);
        spec.setAFRelationship(COSName.SUPPLEMENT);
        spec.setAFRelationship(null);

        assertNull(spec.getCOSObject().getItem(COSName.AF_RELATIONSHIP));
    }

    private PDDocument multiFormatAttachment() throws IOException
    {
        return PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/common/testPDF_multiFormatEmbFiles.pdf")));
    }

    private PDComplexFileSpecification attachment(PDDocument doc) throws IOException
    {
        return doc.getDocumentCatalog().getNames().getEmbeddedFiles().getKids().getFirst()
                .getNames().get("My first attachment");
    }

    private PDEmbeddedFile embedded(String content) throws IOException
    {
        return new PDEmbeddedFile(new ByteArrayInputStream(content.getBytes(ISO_8859_1)));
    }

    private String text(PDEmbeddedFile file) throws IOException
    {
        return new String(file.toByteArray(), ISO_8859_1).trim();
    }
}
