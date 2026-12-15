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

public class MacRomanEncodingTest
{
    @Test
    public void duplicateCodeOfSpaceMeansNonbreakingSpace()
    {
        assertEquals("space", MacRomanEncoding.INSTANCE.getName(0312));
        assertEquals("nbspace", MacRomanEncoding.INSTANCE.getNameForUnicodeMapping(0312));
        assertEquals(040, MacRomanEncoding.INSTANCE.getNameToCodeMap().get("space"));
        assertEquals(0312, MacRomanEncoding.INSTANCE.getNameToCodeMap().get("nbspace"));
    }
}
