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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSNull;
import org.sejda.sambox.cos.COSString;
import org.sejda.sambox.pdmodel.PDDocument;

/**
 * Test for the PDChoice class.
 *
 */
public class PDChoiceTest
{
    private PDDocument document;
    private PDAcroForm acroForm;
    private List<String> options = new ArrayList<>();

    @Before
    public void setUp()
    {
        document = new PDDocument();
        acroForm = new PDAcroForm(document);
        options.clear();
        options.add(" ");
        options.add("A");
        options.add("B");
    }

    @Test
    public void createListBox()
    {
        PDChoice choiceField = new PDListBox(acroForm);

        assertEquals(choiceField.getFieldType(),
                choiceField.getCOSObject().getNameAsString(COSName.FT));
        assertEquals(choiceField.getFieldType(), "Ch");
        assertFalse(choiceField.isCombo());
    }

    @Test
    public void createComboBox()
    {
        PDChoice choiceField = new PDComboBox(acroForm);

        assertEquals(choiceField.getFieldType(),
                choiceField.getCOSObject().getNameAsString(COSName.FT));
        assertEquals(choiceField.getFieldType(), "Ch");
        assertTrue(choiceField.isCombo());
    }

    @Test
    public void getOptionsFromStrings()
    {
        PDChoice choiceField = new PDComboBox(acroForm);
        COSArray choiceFieldOptions = new COSArray();
        choiceFieldOptions.add(COSString.parseLiteral(" "));
        choiceFieldOptions.add(COSString.parseLiteral("A"));
        choiceFieldOptions.add(COSString.parseLiteral("B"));

        // add the options using the low level COS model as the PD model will
        // abstract the COSArray
        choiceField.getCOSObject().setItem(COSName.OPT, choiceFieldOptions);

        assertEquals(options, choiceField.getOptions());
    }

    @Test
    public void getOptionsFromCOSArray()
    {
        PDChoice choiceField = new PDComboBox(acroForm);
        COSArray choiceFieldOptions = new COSArray();

        // add entry to options
        COSArray entry = new COSArray();
        entry.add(COSString.parseLiteral(" "));
        choiceFieldOptions.add(entry);

        // add entry to options
        entry = new COSArray();
        entry.add(COSString.parseLiteral("A"));
        choiceFieldOptions.add(entry);

        // add entry to options
        entry = new COSArray();
        entry.add(COSString.parseLiteral("B"));
        choiceFieldOptions.add(entry);

        // add the options using the low level COS model as the PD model will
        // abstract the COSArray
        choiceField.getCOSObject().setItem(COSName.OPT, choiceFieldOptions);

        assertEquals(options, choiceField.getOptions());
    }

    /*
     * Get the entries form a moxed values array. See PDFBOX-4185
     */
    @Test
    public void getOptionsFromMixed()
    {
        PDChoice choiceField = new PDComboBox(acroForm);
        COSArray choiceFieldOptions = new COSArray();

        // add string entry to options
        choiceFieldOptions.add(COSString.parseLiteral(" "));

        // add array entry to options
        COSArray entry = new COSArray();
        entry.add(COSString.parseLiteral("A"));
        choiceFieldOptions.add(entry);

        // add array entry to options
        entry = new COSArray();
        entry.add(COSString.parseLiteral("B"));
        choiceFieldOptions.add(entry);

        // add the options using the low level COS model as the PD model will
        // abstract the COSArray
        choiceField.getCOSObject().setItem(COSName.OPT, choiceFieldOptions);

        assertEquals(options, choiceField.getOptions());
    }

    @Test
    public void valueInheritedFromParent()
    {
        PDNonTerminalField parent = new PDNonTerminalField(acroForm);
        parent.getCOSObject().setString(COSName.V, "A");
        parent.getCOSObject().setString(COSName.DV, "B");
        PDChoice choiceField = new PDListBox(acroForm);
        parent.addChild(choiceField);

        assertEquals(List.of("A"), choiceField.getValue());
        assertEquals(List.of("B"), choiceField.getDefaultValue());
    }

    @Test
    public void emptyStringIsNoValue()
    {
        PDChoice choiceField = new PDComboBox(acroForm);
        choiceField.getCOSObject().setString(COSName.V, "");

        assertEquals(List.of(), choiceField.getValue());
    }

    @Test
    public void valueEntryThatIsNotAStringIsAnEmptyString()
    {
        PDChoice choiceField = new PDListBox(acroForm);
        choiceField.getCOSObject()
                .setItem(COSName.V, new COSArray(COSString.parseLiteral("A"), COSNull.NULL));

        assertEquals(List.of("A", ""), choiceField.getValue());
    }

    @Test
    public void clearingDoesNotRestoreTheParentValue() throws IOException
    {
        PDNonTerminalField parent = new PDNonTerminalField(acroForm);
        parent.getCOSObject().setString(COSName.V, "A");
        PDChoice choiceField = new PDListBox(acroForm);
        parent.addChild(choiceField);
        choiceField.getCOSObject().setString(COSName.V, "B");

        choiceField.setValue(List.of());

        assertEquals(List.of(), choiceField.getValue());
    }

    @Test
    public void clearingAKidAddedToAParentWithAValue() throws IOException
    {
        PDNonTerminalField parent = new PDNonTerminalField(acroForm);
        parent.setPartialName("parent");
        parent.getCOSObject().setString(COSName.V, "A");
        PDChoice choiceField = new PDListBox(acroForm);
        choiceField.setPartialName("kid");
        parent.addChild(choiceField);
        acroForm.setFields(List.of(parent));

        choiceField.setValue(List.of());

        assertEquals(List.of(), ((PDChoice) acroForm.getField("parent.kid")).getValue());
    }

    @Test
    public void inheritedEmptyStringIsNoValue()
    {
        PDNonTerminalField parent = new PDNonTerminalField(acroForm);
        parent.getCOSObject().setString(COSName.V, "");
        PDChoice choiceField = new PDComboBox(acroForm);
        parent.addChild(choiceField);

        assertEquals(List.of(), choiceField.getValue());
    }
}
