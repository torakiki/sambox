/*
 * Created on 08/12/26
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
package org.sejda.sambox.pdmodel.graphics.optionalcontent;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSNull;

/**
 * Damaged files can have null items in the OCGs and ON arrays (PDFBOX-5839), PDFMaker 7 files have
 * no D
 */
class PDOptionalContentPropertiesTest
{
    private final PDOptionalContentGroup watermark = new PDOptionalContentGroup("Watermark");
    private final PDOptionalContentProperties properties = new PDOptionalContentProperties(
            COSDictionary.of(COSName.OCGS, withNull(), COSName.D,
                    COSDictionary.of(COSName.ON, withNull())));

    @Test
    void optionalContentGroupsSkipNullItems()
    {
        var groups = properties.getOptionalContentGroups();
        assertEquals(1, groups.size());
        assertSame(watermark.getCOSObject(), groups.iterator().next().getCOSObject());
    }

    @Test
    void groupNamesOfNullItemsAreEmpty()
    {
        assertArrayEquals(new String[] { "", "Watermark" }, properties.getGroupNames());
    }

    @Test
    void getGroupSkipsNullItems()
    {
        assertSame(watermark.getCOSObject(), properties.getGroup("Watermark").getCOSObject());
    }

    @Test
    void isGroupEnabledSkipsNullItems()
    {
        assertTrue(properties.isGroupEnabled("Watermark"));
        assertTrue(properties.isGroupEnabled(watermark));
    }

    @Test
    void setGroupEnabledSkipsNullItems()
    {
        assertTrue(properties.setGroupEnabled("Watermark", false));
        assertFalse(properties.isGroupEnabled(watermark));
    }

    @Test
    void isGroupEnabledWithoutD()
    {
        var withoutD = new PDOptionalContentProperties(
                COSDictionary.of(COSName.OCGS, new COSArray(watermark.getCOSObject())));
        assertTrue(withoutD.isGroupEnabled(watermark));
    }

    @Test
    void addGroupWithoutD()
    {
        var withoutD = new PDOptionalContentProperties(
                COSDictionary.of(COSName.OCGS, new COSArray()));
        withoutD.addGroup(watermark);
        assertTrue(withoutD.hasGroup("Watermark"));
    }

    private COSArray withNull()
    {
        return new COSArray(COSNull.NULL, watermark.getCOSObject());
    }
}
