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

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;

/**
 * @author Andrea Vacondio
 */
public class PDFieldTreeTest
{

    private PDAcroForm form = null;

    @Before
    public void setUp() throws IOException
    {
        try (PDDocument doc = new PDDocument())
        {
            form = new PDAcroForm(doc);
            PDNonTerminalField f = new PDNonTerminalField(form);
            f.setPartialName("F");
            PDNonTerminalField b = new PDNonTerminalField(form);
            b.setPartialName("B");
            PDNonTerminalField d = new PDNonTerminalField(form);
            d.setPartialName("D");
            PDNonTerminalField g = new PDNonTerminalField(form);
            g.setPartialName("G");
            PDNonTerminalField i = new PDNonTerminalField(form);
            i.setPartialName("I");
            PDTextField a = new PDTextField(form);
            a.setPartialName("A");
            PDTextField c = new PDTextField(form);
            c.setPartialName("C");
            PDTextField h = new PDTextField(form);
            h.setPartialName("H");
            PDTextField e = new PDTextField(form);
            e.setPartialName("E");
            b.addChild(a);
            b.addChild(d);
            d.addChild(c);
            d.addChild(e);
            f.addChild(b);
            g.addChild(i);
            i.addChild(h);
            f.addChild(g);
            form.addFields(List.of(f));
        }
    }

    @Test
    public void iteratorIsPostOrder()
    {
        StringBuilder builder = new StringBuilder();
        for (PDField current : form.getFieldTree())
        {
            builder.append(current.getPartialName());
        }
        assertEquals("ACEDBHIGF", builder.toString());
    }

    @Test
    public void streamIsPreOrder()
    {
        StringBuilder builder = new StringBuilder();
        form.getFieldTree().stream().map(PDField::getPartialName).forEach(builder::append);
        assertEquals("FBADCEGIH", builder.toString());
    }

    @Test
    public void loopInKidsVisitedOnce()
    {
        var first = new COSDictionary();
        first.setString(COSName.T, "First");
        var second = new COSDictionary();
        second.setString(COSName.T, "Second");
        first.setItem(COSName.KIDS, new COSArray(second));
        second.setItem(COSName.PARENT, first);
        second.setItem(COSName.KIDS, new COSArray(first));
        first.setItem(COSName.PARENT, second);
        PDAcroForm form = formWithFields(first);
        assertEquals(List.of("Second", "First"), partialNames(form.getFieldTree()));
        assertEquals(List.of("First", "Second"),
                form.getFieldTree().stream().map(PDField::getPartialName).toList());
    }

    @Test
    public void rootFieldAlsoKidVisitedOnce()
    {
        var kid = kidWithParent();
        PDAcroForm form = formWithFields(
                kid.getDictionaryObject(COSName.PARENT, COSDictionary.class), kid);
        assertEquals(List.of("Kid", "Parent"), partialNames(form.getFieldTree()));
        assertEquals(List.of("Parent", "Kid"),
                form.getFieldTree().stream().map(PDField::getPartialName).toList());
    }

    /**
     * A kid listed among the root fields before its parent is still visited as a kid, where it gets
     * its fully qualified name.
     */
    @Test
    public void rootFieldListedBeforeItsParent()
    {
        var kid = kidWithParent();
        PDAcroForm form = formWithFields(kid,
                kid.getDictionaryObject(COSName.PARENT, COSDictionary.class));
        assertEquals(List.of("Parent.Kid", "Parent"), fullyQualifiedNames(form.getFieldTree()));
        assertEquals(List.of("Parent", "Parent.Kid"),
                form.getFieldTree().stream().map(PDField::getFullyQualifiedName).toList());
    }

    /**
     * @return a text field named Kid, whose Parent is a field named Parent
     */
    private static COSDictionary kidWithParent()
    {
        var kid = COSDictionary.of(COSName.FT, COSName.TX);
        kid.setString(COSName.T, "Kid");
        var parent = COSDictionary.of(COSName.KIDS, new COSArray(kid));
        parent.setString(COSName.T, "Parent");
        kid.setItem(COSName.PARENT, parent);
        return kid;
    }

    private static PDAcroForm formWithFields(COSDictionary... fields)
    {
        PDAcroForm form = new PDAcroForm(new PDDocument());
        form.getCOSObject().setItem(COSName.FIELDS, new COSArray(fields));
        return form;
    }

    private static List<String> partialNames(PDFieldTree tree)
    {
        List<String> names = new ArrayList<>();
        tree.forEach(field -> names.add(field.getPartialName()));
        return names;
    }

    private static List<String> fullyQualifiedNames(PDFieldTree tree)
    {
        List<String> names = new ArrayList<>();
        tree.forEach(field -> names.add(field.getFullyQualifiedName()));
        return names;
    }

    /**
     * PDFBOX-5044 stack overflow
     *
     * @throws IOException
     */
    @Test
    public void test5044() throws IOException
    {
        try (PDDocument doc = PDFParser.parse(
                SeekableSources.seekableSourceFrom(new File("target/pdfs/PDFBOX-4131-0.pdf"))))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            int count = 0;
            for (PDField field : acroForm.getFieldTree())
            {
                ++count;
            }
            //SAMBox specific. This test is different from PDFBox but looking at this broken PDF with Acrobat it seems we are more aligned then PDFBox
            assertEquals(2, count);
        }
    }
}
