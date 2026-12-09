/*
 * Created on 09/11/26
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
package org.sejda.sambox.pdmodel.interactive.form;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;

class PDFieldFactoryTest
{
    private final PDAcroForm form = new PDAcroForm(new PDDocument());

    @Test
    void nonTerminalFieldWithFieldType()
    {
        var kid = new COSDictionary();
        kid.setString(COSName.T, "Signature1");
        var field = fieldWithKid(kid);
        var nonTerminal = assertInstanceOf(PDNonTerminalField.class,
                PDFieldFactory.createField(form, field, null));
        assertInstanceOf(PDSignatureField.class, nonTerminal.getChildren().getFirst());
    }

    @Test
    void kidFieldNotPointingBack()
    {
        var kid = new COSDictionary();
        kid.setString(COSName.T, "Signature1");
        var field = fieldWithKid(kid);
        kid.removeItem(COSName.PARENT);
        assertInstanceOf(PDSignatureField.class, PDFieldFactory.createField(form, field, null));
    }

    @Test
    void terminalFieldWithWidgets()
    {
        var field = fieldWithKid(
                COSDictionary.of(COSName.TYPE, COSName.ANNOT, COSName.SUBTYPE, COSName.WIDGET));
        assertInstanceOf(PDSignatureField.class, PDFieldFactory.createField(form, field, null));
    }

    @Test
    void comboFlagOnParent()
    {
        var kid = kidOf(COSDictionary.of(COSName.FT, COSName.CH, COSName.FF,
                COSInteger.get(PDChoice.FLAG_COMBO)));
        assertInstanceOf(PDComboBox.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void radioFlagOnParent()
    {
        var kid = kidOf(COSDictionary.of(COSName.FT, COSName.BTN, COSName.FF,
                COSInteger.get(PDButton.FLAG_RADIO)));
        assertInstanceOf(PDRadioButton.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void pushButtonFlagOnParent()
    {
        var kid = kidOf(COSDictionary.of(COSName.FT, COSName.BTN, COSName.FF,
                COSInteger.get(PDButton.FLAG_PUSHBUTTON)));
        assertInstanceOf(PDPushButton.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void flagsOnGrandparent()
    {
        var kid = kidOf(kidOf(COSDictionary.of(COSName.FT, COSName.CH, COSName.FF,
                COSInteger.get(PDChoice.FLAG_COMBO))));
        assertInstanceOf(PDComboBox.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void ownFlagsWinOverParent()
    {
        var kid = kidOf(COSDictionary.of(COSName.FT, COSName.CH, COSName.FF,
                COSInteger.get(PDChoice.FLAG_COMBO)));
        kid.setInt(COSName.FF, 0);
        assertInstanceOf(PDListBox.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void parentLoopWithoutFlags()
    {
        var parent = COSDictionary.of(COSName.FT, COSName.CH);
        var kid = kidOf(parent);
        parent.setItem(COSName.PARENT, kid);
        assertInstanceOf(PDListBox.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void parentLoopWithoutFieldType()
    {
        var kid = kidInAParentLoop();
        assertInstanceOf(PDNonTerminalField.class, PDFieldFactory.createField(form, kid, null));
    }

    @Test
    void parentLoopWithoutFieldTypeInAParsedFile() throws IOException
    {
        var out = new ByteArrayOutputStream();
        try (var document = new PDDocument())
        {
            document.addPage(new PDPage());
            var acroForm = new PDAcroForm(document);
            acroForm.getCOSObject().setItem(COSName.FIELDS, new COSArray(kidInAParentLoop()));
            document.getDocumentCatalog().setAcroForm(acroForm);
            document.writeTo(out);
        }
        try (var document = PDFParser.parse(
                SeekableSources.inMemorySeekableSourceFrom(out.toByteArray())))
        {
            var fields = document.getDocumentCatalog().getAcroForm().getFields();
            assertInstanceOf(PDNonTerminalField.class, fields.getFirst());
        }
    }

    @Test
    void childAddedToAParentInheritsFromIt()
    {
        var parent = new PDNonTerminalField(form);
        parent.getCOSObject().setName(COSName.FT, "Ch");
        parent.setFieldFlags(PDChoice.FLAG_COMBO);
        var child = COSDictionary.of(COSName.FT, COSName.CH);
        assertInstanceOf(PDComboBox.class,
                PDFieldFactory.createFieldAddingChildToParent(form, child, parent));
    }

    @Test
    void copyAddedToAnotherParentInheritsFromIt()
    {
        var original = kidOf(COSDictionary.of(COSName.FT, COSName.CH));
        var parent = new PDNonTerminalField(form);
        parent.getCOSObject().setName(COSName.FT, "Ch");
        parent.setFieldFlags(PDChoice.FLAG_COMBO);
        var copy = PDFieldFactory.createFieldAddingChildToParent(form, original.duplicate(),
                parent);
        assertInstanceOf(PDComboBox.class, copy);
        assertSame(parent.getCOSObject(), copy.getCOSObject().getDictionaryObject(COSName.PARENT));
    }

    /**
     * @return a new field named Kid, the only kid of the given parent
     */
    private static COSDictionary kidOf(COSDictionary parent)
    {
        var kid = new COSDictionary();
        kid.setString(COSName.T, "Kid");
        kid.setItem(COSName.PARENT, parent);
        parent.setItem(COSName.KIDS, new COSArray(kid));
        return kid;
    }

    private static COSDictionary kidInAParentLoop()
    {
        var parent = new COSDictionary();
        var kid = kidOf(parent);
        parent.setItem(COSName.PARENT, kid);
        return kid;
    }

    private static COSDictionary fieldWithKid(COSDictionary kid)
    {
        var field = COSDictionary.of(COSName.FT, COSName.SIG, COSName.KIDS, new COSArray(kid));
        field.setString(COSName.T, "Signatures");
        kid.setItem(COSName.PARENT, field);
        return field;
    }
}
