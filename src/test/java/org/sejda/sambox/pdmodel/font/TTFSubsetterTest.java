/*
 * Created on 27/12/26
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
package org.sejda.sambox.pdmodel.font;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.junit.jupiter.api.Test;

class TTFSubsetterTest
{
    private static final String LIBERATION_SANS = "/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf";

    @Test
    void os2TableWithTheFieldsOfItsVersion() throws IOException
    {
        try (var font = liberationSans())
        {
            var subsetter = new TTFSubsetter(font);
            subsetter.add('A');
            subsetter.add('B');
            try (var subset = subsetOf(subsetter))
            {
                var fontTable = font.getOS2Windows();
                var table = subset.getOS2Windows();
                assertEquals(3, table.getVersion());
                assertEquals(96, table.getLength());
                assertEquals('A', table.getFirstCharIndex());
                assertEquals('B', table.getLastCharIndex());
                assertEquals(fontTable.getCodePageRange1(), table.getCodePageRange1());
                assertEquals(fontTable.getCodePageRange2(), table.getCodePageRange2());
                assertEquals(fontTable.getHeight(), table.getHeight());
                assertEquals(fontTable.getCapHeight(), table.getCapHeight());
                assertEquals(fontTable.getDefaultChar(), table.getDefaultChar());
                assertEquals(fontTable.getBreakChar(), table.getBreakChar());
                assertEquals(fontTable.getMaxContext(), table.getMaxContext());
            }
        }
    }

    private TrueTypeFont liberationSans() throws IOException
    {
        return new TTFParser().parse(getClass().getResourceAsStream(LIBERATION_SANS));
    }

    private TrueTypeFont subsetOf(TTFSubsetter subsetter) throws IOException
    {
        var out = new ByteArrayOutputStream();
        subsetter.writeToStream(out);
        return new TTFParser(true).parse(new ByteArrayInputStream(out.toByteArray()));
    }
}
