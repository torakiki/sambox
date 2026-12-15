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

import org.junit.jupiter.api.Test;

public class WinAnsiEncodingTest
{
    @Test
    public void duplicateCodesHaveTheNamesOfSpaceAndHyphen()
    {
        assertEquals("space", WinAnsiEncoding.INSTANCE.getName(0240));
        assertEquals("hyphen", WinAnsiEncoding.INSTANCE.getName(0255));
    }

    @Test
    public void duplicateCodesMeanNonbreakingSpaceAndSoftHyphen()
    {
        assertEquals("nbspace", WinAnsiEncoding.INSTANCE.getNameForUnicodeMapping(0240));
        assertEquals("sfthyphen", WinAnsiEncoding.INSTANCE.getNameForUnicodeMapping(0255));
        assertEquals("A", WinAnsiEncoding.INSTANCE.getNameForUnicodeMapping(0101));
    }

    @Test
    public void meaningsAreEncodedWithTheDuplicateCodes()
    {
        var nameToCode = WinAnsiEncoding.INSTANCE.getNameToCodeMap();
        assertEquals(040, nameToCode.get("space"));
        assertEquals(055, nameToCode.get("hyphen"));
        assertEquals(0240, nameToCode.get("nbspace"));
        assertEquals(0255, nameToCode.get("sfthyphen"));
    }
}
