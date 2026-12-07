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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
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
        var field = new PDTextField(form, new COSDictionary(), parentWithFlagsOf(flags));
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
        var field = new PDTextField(form, new COSDictionary(), parentWithFlagsOf(flags));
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
        var field = new PDComboBox(form, new COSDictionary(), parentWithFlagsOf(flags));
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
        var field = new PDRadioButton(form, new COSDictionary(), parentWithFlagsOf(flags));
        assertTrue(field.isRadioButton());
        assertTrue(field.isRadiosInUnison());
        assertFalse(field.isPushButton());
    }

    @Test
    void ownFlagsWinOverParent()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        var field = new PDTextField(form, new COSDictionary(), parentWithFlagsOf(flags));
        field.setFieldFlags(0);
        assertFalse(field.isReadonly());
    }

    @Test
    void flagsOnGrandparent()
    {
        var flags = new PDTextField(form);
        flags.setPassword(true);
        var parent = new PDNonTerminalField(form, new COSDictionary(), parentWithFlagsOf(flags));
        var field = new PDTextField(form, new COSDictionary(), parent);
        assertTrue(field.isPassword());
    }

    @Test
    void nonTerminalFieldFlagsOnParent()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        var field = new PDNonTerminalField(form, new COSDictionary(), parentWithFlagsOf(flags));
        assertTrue(field.isReadonly());
        assertEquals(flags.getFieldFlags(), field.getFieldFlags());
    }

    @Test
    void settingAFlagKeepsTheInheritedOnes()
    {
        var flags = new PDTextField(form);
        flags.setReadonly(true);
        var parent = parentWithFlagsOf(flags);
        var field = new PDTextField(form, new COSDictionary(), parent);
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
        var field = new PDTextField(form, new COSDictionary(), parentWithFlagsOf(flags));
        field.setReadonly(false);
        assertFalse(field.isReadonly());
        assertTrue(field.isRequired());
    }

    @Test
    void flagsThatAreNotANumber()
    {
        var parent = new PDNonTerminalField(form);
        parent.getCOSObject().setString(COSName.FF, "1");
        var field = new PDTextField(form, new COSDictionary(), parent);
        field.getCOSObject().setName(COSName.FF, "Wrong");
        assertEquals(0, field.getFieldFlags());
        assertFalse(field.isReadonly());
    }

    private PDNonTerminalField parentWithFlagsOf(PDField flags)
    {
        var parent = new PDNonTerminalField(form);
        parent.setFieldFlags(flags.getFieldFlags());
        return parent;
    }
}
