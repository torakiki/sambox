/*
 * Created on 07/12/26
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.PDDocument;

class PDFieldFlagsTest
{
    private final PDAcroForm form = new PDAcroForm(new PDDocument());

    @Test
    void commonFlagsOnParent()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        flags.setRequired(true);
        flags.setNoExport(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDTextField(form, kidOf(parent), parent);
        assertTrue(field.isReadonly());
        assertTrue(field.isRequired());
        assertTrue(field.isNoExport());
    }

    @Test
    void textFlagsOnParent()
    {
        var flags = new PDTextField(form);
        flags.setMultiline(true);
        flags.setPassword(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDTextField(form, kidOf(parent), parent);
        assertTrue(field.isMultiline());
        assertTrue(field.isPassword());
        assertFalse(field.isComb());
    }

    @Test
    void choiceFlagsOnParent()
    {
        var flags = new PDComboBox(form);
        flags.setEdit(true);
        flags.setMultiSelect(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDComboBox(form, kidOf(parent), parent);
        assertTrue(field.isCombo());
        assertTrue(field.isEdit());
        assertTrue(field.isMultiSelect());
        assertFalse(field.isSort());
    }

    @Test
    void buttonFlagsOnParent()
    {
        var flags = new PDRadioButton(form);
        flags.setRadiosInUnison(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDRadioButton(form, kidOf(parent), parent);
        assertTrue(field.isRadioButton());
        assertTrue(field.isRadiosInUnison());
        assertFalse(field.isPushButton());
    }

    @Test
    void ownFlagsWinOverParent()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDTextField(form, kidOf(parent), parent);
        field.setFieldFlags(0);
        assertFalse(field.isReadonly());
    }

    @Test
    void flagsOnGrandparent()
    {
        var flags = new PDTextField(form);
        flags.setPassword(true);
        var grandparent = parentWithFlagsOf(flags);
        var parent = new PDNonTerminalField(form, kidOf(grandparent), grandparent);
        var field = new PDTextField(form, kidOf(parent), parent);
        assertTrue(field.isPassword());
    }

    @Test
    void nonTerminalFieldFlagsOnParent()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDNonTerminalField(form, kidOf(parent), parent);
        assertTrue(field.isReadonly());
        assertEquals(flags.getFieldFlags(), field.getFieldFlags());
    }

    @Test
    void settingAFlagKeepsTheInheritedOnes()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDTextField(form, kidOf(parent), parent);
        field.setMultiline(true);
        assertTrue(field.isMultiline());
        assertTrue(field.isReadonly());
        assertEquals(flags.getFieldFlags(), parent.getFieldFlags());
    }

    @Test
    void clearingAnInheritedFlag()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        flags.setRequired(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDTextField(form, kidOf(parent), parent);
        field.setReadonly(false);
        assertFalse(field.isReadonly());
        assertTrue(field.isRequired());
    }

    @Test
    void flagsThatAreNotANumber()
    {
        var parent = new PDNonTerminalField(form);
        parent.getCOSObject().setString(COSName.FF, "1");
        var field = new PDTextField(form, kidOf(parent), parent);
        field.getCOSObject().setName(COSName.FF, "Wrong");
        assertEquals(0, field.getFieldFlags());
        assertFalse(field.isReadonly());
    }

    @Test
    void calculationOrderFieldFlagsAgreeWithItsType()
    {
        var parent = new PDNonTerminalField(form);
        parent.setPartialName("parent");
        parent.getCOSObject().setName(COSName.FT, "Ch");
        parent.setFieldFlags(PDChoice.FLAG_COMBO);
        var kid = kidOf(parent);
        kid.setString(COSName.T, "kid");
        parent.getCOSObject().setItem(COSName.KIDS, new COSArray(kid));
        form.setFields(List.of(parent));
        form.setCalculationOrder(new COSArray(kid));

        var field = assertInstanceOf(PDComboBox.class, form.getCalculationOrder().getFirst());
        assertTrue(field.isCombo());
        field.setReadonly(true);
        assertInstanceOf(PDComboBox.class, form.getField("parent.kid"));
    }

    @Test
    void kidAddedToAParentSeesItsFlags()
    {
        var parent = new PDNonTerminalField(form);
        parent.setReadonly(true);
        var field = new PDTextField(form);
        parent.addChild(field);
        assertTrue(field.isReadonly());
    }

    private PDNonTerminalField parentWithFlagsOf(PDField flags)
    {
        var parent = new PDNonTerminalField(form);
        parent.setFieldFlags(flags.getFieldFlags());
        return parent;
    }

    private static COSDictionary kidOf(PDNonTerminalField parent)
    {
        var kid = new COSDictionary();
        kid.setItem(COSName.PARENT, parent);
        return kid;
    }
}
