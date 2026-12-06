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

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.PDDocument;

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

    private static COSDictionary fieldWithKid(COSDictionary kid)
    {
        var field = COSDictionary.of(COSName.FT, COSName.SIG, COSName.KIDS, new COSArray(kid));
        field.setString(COSName.T, "Signatures");
        kid.setItem(COSName.PARENT, field);
        return field;
    }
}
