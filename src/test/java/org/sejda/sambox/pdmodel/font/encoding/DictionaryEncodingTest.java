/*
 * Created on 14/12/26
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
package org.sejda.sambox.pdmodel.font.encoding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.sejda.sambox.cos.COSDictionary.of;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;

public class DictionaryEncodingTest
{
    @Test
    public void duplicateCodesOfTheBaseEncoding()
    {
        var encoding = winAnsiWithDifferences(new COSArray());
        assertEquals("space", encoding.getName(0240));
        assertEquals("nbspace", encoding.getNameForUnicodeMapping(0240));
        assertEquals(0240, encoding.getNameToCodeMap().get("nbspace"));
    }

    @Test
    public void duplicateCodesOfTheBaseEncodingForEmbedding()
    {
        var encoding = new DictionaryEncoding(COSName.WIN_ANSI_ENCODING, new COSArray());
        assertEquals("space", encoding.getName(0240));
        assertEquals("nbspace", encoding.getNameForUnicodeMapping(0240));
    }

    @Test
    public void differencesReplaceTheMeaningOfDuplicateCodes()
    {
        var encoding = winAnsiWithDifferences(
                new COSArray(COSInteger.get(0240), COSName.getPDFName("Euro")));
        assertEquals("Euro", encoding.getName(0240));
        assertEquals("Euro", encoding.getNameForUnicodeMapping(0240));
        assertNull(encoding.getNameToCodeMap().get("nbspace"));
        assertEquals("sfthyphen", encoding.getNameForUnicodeMapping(0255));
    }

    private static DictionaryEncoding winAnsiWithDifferences(COSArray differences)
    {
        return new DictionaryEncoding(
                of(COSName.TYPE, COSName.ENCODING, COSName.BASE_ENCODING, COSName.WIN_ANSI_ENCODING,
                        COSName.DIFFERENCES, differences), true, null);
    }
}
