/*
 * Created on 15/12/26
 * Copyright 2026 by Sober Lemur S.r.l. (info@soberlemur.com).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.sejda.sambox.pdmodel.font;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSStream;

class BaseTTFSubsetterTest
{
    @Test
    void os2TableWithTheFieldsOfVersion3() throws IOException
    {
        var subsetter = subsetter("/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf");
        var os2 = subsetter.getFont().getOS2Windows();
        var table = ByteBuffer.wrap(subsetter.buildOS2Table());
        assertEquals(96, table.capacity());
        assertEquals(3, table.getShort(0));
        assertEquals(os2.getCodePageRange1(), table.getInt(78) & 0xFFFFFFFFL);
        assertEquals(os2.getCodePageRange2(), table.getInt(82) & 0xFFFFFFFFL);
        assertEquals(os2.getHeight(), table.getShort(86));
        assertEquals(os2.getCapHeight(), table.getShort(88));
        assertEquals(os2.getDefaultChar(), table.getShort(90) & 0xFFFF);
        assertEquals(os2.getBreakChar(), table.getShort(92) & 0xFFFF);
        assertEquals(os2.getMaxContext(), table.getShort(94) & 0xFFFF);
    }

    @Test
    void os2TableWithTheFieldsOfVersion1() throws IOException
    {
        var subsetter = subsetter("/org/sejda/sambox/pdmodel/font/os2-v1-subset.ttf");
        var table = ByteBuffer.wrap(subsetter.buildOS2Table());
        assertEquals(86, table.capacity());
        assertEquals(1, table.getShort(0));
        assertEquals(subsetter.getFont().getOS2Windows().getCodePageRange1(),
                table.getInt(78) & 0xFFFFFFFFL);
    }

    @Test
    void os2TableOfVersion5WrittenAsVersion4() throws IOException
    {
        var table = ByteBuffer.wrap(
                subsetter("/org/sejda/sambox/pdmodel/font/os2-v5-subset.ttf").buildOS2Table());
        assertEquals(96, table.capacity());
        assertEquals(4, table.getShort(0));
    }

    @Test
    void os2TableTooShortForItsVersionWrittenAsVersion0() throws IOException
    {
        var table = ByteBuffer.wrap(subsetter(
                "/org/sejda/sambox/pdmodel/font/arimo-nbspace-subset.ttf").buildOS2Table());
        assertEquals(78, table.capacity());
        assertEquals(0, table.getShort(0));
        // fsSelection 0x00C0 of the version 4 table without bit 7, reserved before version 4
        assertEquals(0x0040, table.getShort(62));
    }

    private static BaseTTFSubsetter subsetter(String resource) throws IOException
    {
        try (var in = BaseTTFSubsetterTest.class.getResourceAsStream(resource))
        {
            var subsetter = new BaseTTFSubsetter("Test",
                    SeekableSources.inMemorySeekableSourceFrom(in.readAllBytes()))
            {
                @Override
                public COSStream doSubset(String subsetFontName)
                {
                    return null;
                }
            };
            subsetter.putAll(Map.of(65, 1));
            return subsetter;
        }
    }
}
