/*
 * Created on 25/12/26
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
package org.sejda.sambox.pdmodel.graphics.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSStream;
import org.sejda.sambox.cos.COSString;

class PDSoftMaskTest
{
    @Test
    void transparencyGroupWithoutSubtype() throws IOException
    {
        var stream = withTransparencyGroup(new COSStream());

        var group = softMaskOf(stream).getGroup();

        assertNotNull(group);
        assertSame(stream, group.getCOSObject());
    }

    @Test
    void transparencyGroupWithSubtype() throws IOException
    {
        var stream = withTransparencyGroup(form());

        var group = softMaskOf(stream).getGroup();

        assertNotNull(group);
        assertSame(stream, group.getCOSObject());
    }

    @Test
    void groupThatIsNotMarkedAsTransparency() throws IOException
    {
        var stream = form();
        stream.setItem(COSName.GROUP, new COSDictionary());

        var group = softMaskOf(stream).getGroup();

        assertNotNull(group);
        assertSame(stream, group.getCOSObject());
    }

    @Test
    void transparencyGroupWithAnotherSubtype() throws IOException
    {
        var stream = withTransparencyGroup(new COSStream());
        stream.setItem(COSName.SUBTYPE, COSName.IMAGE);

        assertNull(softMaskOf(stream).getGroup());
        assertEquals(COSName.IMAGE, stream.getCOSName(COSName.SUBTYPE));
    }

    @Test
    void transparencyGroupWithSubtypeThatIsNotAName() throws IOException
    {
        var stream = withTransparencyGroup(new COSStream());
        var subtype = COSString.parseLiteral("Image");
        stream.setItem(COSName.SUBTYPE, subtype);

        assertNull(softMaskOf(stream).getGroup());
        assertSame(subtype, stream.getDictionaryObject(COSName.SUBTYPE));
    }

    @Test
    void formWithoutGroup() throws IOException
    {
        assertNull(softMaskOf(form()).getGroup());
    }

    private PDSoftMask softMaskOf(COSStream group)
    {
        return new PDSoftMask(COSDictionary.of(COSName.S, COSName.LUMINOSITY, COSName.G, group));
    }

    private COSStream form()
    {
        var stream = new COSStream();
        stream.setItem(COSName.TYPE, COSName.XOBJECT);
        stream.setItem(COSName.SUBTYPE, COSName.FORM);
        return stream;
    }

    private COSStream withTransparencyGroup(COSStream stream)
    {
        stream.setItem(COSName.GROUP, COSDictionary.of(COSName.S, COSName.TRANSPARENCY));
        return stream;
    }
}
