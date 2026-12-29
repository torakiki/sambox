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

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.UTF_16BE;
import static java.util.Collections.unmodifiableSortedMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Timeout.ThreadMode.SEPARATE_THREAD;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;

import org.apache.fontbox.ttf.NameRecord;
import org.apache.fontbox.ttf.NamingTable;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.sejda.io.SeekableSource;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSStream;

class BaseTTFSubsetterTest
{
    private static final String LIBERATION_SANS = "/org/sejda/sambox/resources/ttf/LiberationSans-Regular.ttf";
    private static final String SUBSET_NAME = "ABCDEF+Test";
    private static final int E_GRAVE = 0xE8;
    private static final int E_ACUTE = 0xE9;

    @Test
    void os2TableWithTheFieldsOfVersion3() throws IOException
    {
        var subsetter = subsetter(LIBERATION_SANS);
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

    @Test
    @Timeout(value = 10, threadMode = SEPARATE_THREAD)
    void compositeGlyphThatRefersToItself() throws IOException
    {
        var font = new LiberationSans();
        int eAcute = font.glyphId(E_ACUTE);
        font.firstComponent(eAcute, eAcute);
        var subsetter = font.subsetter(Map.of(E_ACUTE, eAcute));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertTrue(subsetter.getGlyphIds().contains(eAcute));
    }

    @Test
    @Timeout(value = 10, threadMode = SEPARATE_THREAD)
    void compositeGlyphsThatReferToEachOther() throws IOException
    {
        var font = new LiberationSans();
        int eAcute = font.glyphId(E_ACUTE);
        int eGrave = font.glyphId(E_GRAVE);
        font.firstComponent(eAcute, eGrave);
        font.firstComponent(eGrave, eAcute);
        var subsetter = font.subsetter(Map.of(E_ACUTE, eAcute));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertTrue(subsetter.getGlyphIds().containsAll(Set.of(eAcute, eGrave)));
    }

    @Test
    void componentThatIsNotInTheFont() throws IOException
    {
        var font = new LiberationSans();
        int eAcute = font.glyphId(E_ACUTE);
        font.firstComponent(eAcute, font.numberOfGlyphs());
        var subsetter = font.subsetter(Map.of(E_ACUTE, eAcute));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertFalse(subsetter.getGlyphIds().contains(font.numberOfGlyphs()));
    }

    @Test
    void compositeGlyphWithNumberOfContoursBelowMinusOne() throws IOException
    {
        var font = new LiberationSans();
        int eAcute = font.glyphId(E_ACUTE);
        font.numberOfContours(eAcute, -2);
        var subsetter = font.subsetter(Map.of(E_ACUTE, eAcute));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertTrue(subsetter.getGlyphIds().contains(font.glyphId('e')));
    }

    @Test
    void truncatedCompositeGlyph() throws IOException
    {
        var font = new LiberationSans();
        int eAcute = font.glyphId(E_ACUTE);
        // the glyph ends after the flags of its first component
        font.locaEntry(eAcute + 1, font.locaEntry(eAcute) + 12);
        var subsetter = font.subsetter(Map.of(E_ACUTE, eAcute));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertEquals(Set.of(0, eAcute), subsetter.getGlyphIds());
    }

    @Test
    void glyphIdEqualToTheNumberOfGlyphs() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        var subsetter = font.subsetter(Map.of((int) 'A', a, (int) 'B', font.numberOfGlyphs()));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertEquals(Set.of(0, a), subsetter.getGlyphIds());
    }

    @Test
    void glyphIdEqualToTheNumberOfGlyphsInASimpleFont() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        assertNotNull(font.simpleFontSubsetter(Map.of((int) 'A', a)).apply(SUBSET_NAME));
        // some readers find the glyph of B by its name in the font, a subset does not keep it
        var subsetter = font.simpleFontSubsetter(
                Map.of((int) 'A', a, (int) 'B', font.numberOfGlyphs()));
        assertNull(subsetter.apply(SUBSET_NAME));
    }

    @Test
    void negativeGlyphId() throws IOException
    {
        var subsetter = new LiberationSans().subsetter(Map.of((int) 'A', -28672));
        assertNull(subsetter.apply(SUBSET_NAME));
    }

    @Test
    void glyphThatGoesBeyondTheGlyfTable() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        long start = font.locaEntry(a);
        font.locaEntry(a + 1, font.glyfLength() + 0x100000);
        var subsetter = font.subsetter(Map.of((int) 'A', a));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertEquals(font.glyfLength() - start, subsetter.loca[a + 1] - subsetter.loca[a]);
        assertEquals(subsetter.loca[a + 1], subsetter.glyf.length);
    }

    @Test
    void glyphThatStartsBeyondTheGlyfTable() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        font.locaEntry(a, font.glyfLength() + 0x100000);
        font.locaEntry(a + 1, font.glyfLength() + 0x100100);
        var subsetter = font.subsetter(Map.of((int) 'A', a));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertEquals(subsetter.loca[a], subsetter.loca[a + 1]);
        assertEquals(subsetter.loca[a + 1], subsetter.glyf.length);
    }

    @Test
    void glyphsThatOverlap() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        int c = font.glyphId('C');
        // both glyphs take the whole glyf table
        font.locaEntry(a, 0);
        font.locaEntry(a + 1, font.glyfLength());
        font.locaEntry(c, 0);
        font.locaEntry(c + 1, font.glyfLength());
        var subsetter = font.subsetter(Map.of((int) 'A', a, (int) 'C', c));
        assertNull(subsetter.apply(SUBSET_NAME));
    }

    @Test
    void sourceThatReadsOneByteAtATime() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        var source = spy(font.source());
        doAnswer(invocation -> {
            ByteBuffer destination = invocation.getArgument(0);
            int limit = destination.limit();
            destination.limit(Math.min(limit, destination.position() + 1));
            var read = invocation.callRealMethod();
            destination.limit(limit);
            return read;
        }).when(source).read(any(ByteBuffer.class));
        var subsetter = new GlyfSubsetter(source);
        subsetter.putAll(Map.of((int) 'A', a));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertEquals(font.locaEntry(a + 1) - font.locaEntry(a),
                subsetter.loca[a + 1] - subsetter.loca[a]);
        assertEquals(font.advanceWidth(a), subsetter.advanceWidth(a));
    }

    @Test
    void glyphThatCannotBeRead() throws IOException
    {
        var font = new LiberationSans();
        var source = spy(font.source());
        var subsetter = new GlyfSubsetter(source);
        subsetter.putAll(Map.of((int) 'A', font.glyphId('A')));
        // the font is parsed, then the source ends before the glyphs are read
        subsetter.getFont();
        doReturn(-1).when(source).read(any(ByteBuffer.class));
        assertNull(subsetter.apply(SUBSET_NAME));
    }

    @Test
    void horizontalMetricsThatCannotBeRead() throws IOException
    {
        var font = new LiberationSans();
        var source = spy(font.source());
        var subsetter = new GlyfSubsetter(source);
        subsetter.putAll(Map.of((int) 'A', font.glyphId('A')));
        // the font is parsed, then the source ends where its horizontal metrics are
        subsetter.getFont();
        doAnswer(invocation -> font.isInHorizontalMetrics(
                source.position()) ? -1 : invocation.callRealMethod()).when(source)
                .read(any(ByteBuffer.class));
        assertNull(subsetter.apply(SUBSET_NAME));
    }

    @Test
    void horizontalMetricsTableThatIsTooShort() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        // the table ends before the metrics of A, the bytes that follow are not part of it
        font.horizontalMetricsLength(4L * a);
        var subsetter = font.subsetter(Map.of((int) 'A', a));
        assertNotNull(subsetter.apply(SUBSET_NAME));
        assertEquals(font.advanceWidth(a - 1), subsetter.advanceWidth(a - 1));
        assertEquals(0, subsetter.advanceWidth(a));
    }

    @Test
    void namesThatAreDuplicated() throws IOException
    {
        var subsetter = subsetterWithNames(windowsEnglishName(1, "Liberation Sans"),
                windowsEnglishName(1, "Liberation Sans"), windowsEnglishName(2, "Regular"),
                windowsEnglishName(2, "Bold"));
        var names = names(subsetter.buildNameTable(SUBSET_NAME));
        assertEquals(List.of(0, 1, 2, 4, 5, 6), new ArrayList<>(names.keySet()));
        assertEquals(SUBSET_NAME, names.get(1));
        assertEquals("Regular", names.get(2));
    }

    @Test
    void namesThatCannotBeRead() throws IOException
    {
        // FontBox gives no string for a name that is not within the table
        var subsetter = subsetterWithNames(windowsEnglishName(1, null),
                windowsEnglishName(2, null));
        var names = names(subsetter.buildNameTable(SUBSET_NAME));
        assertEquals(List.of(0, 1, 4, 5, 6), new ArrayList<>(names.keySet()));
    }

    @Test
    void codeBeyondTheBasicMultilingualPlaneInASimpleFont() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        // the cmap of the subset cannot map it, so its glyph would not be found
        assertNull(font.simpleFontSubsetter(Map.of(0x1F600, a)).apply(SUBSET_NAME));
        // no cmap is written here
        assertNotNull(font.subsetter(Map.of(0x1F600, a)).apply(SUBSET_NAME));
    }

    @Test
    void negativeCodeInASimpleFont() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        // the cmap of the subset would map the low 16 bits of the code, U+0041, to the glyph
        assertNull(font.simpleFontSubsetter(Map.of(0xFFFF0041, a)).apply(SUBSET_NAME));
        // no cmap is written here, and a code of four bytes can be negative
        assertNotNull(font.subsetter(Map.of(0xFFFF0041, a)).apply(SUBSET_NAME));
    }

    @Test
    void codeThatEndsTheCmapInASimpleFont() throws IOException
    {
        var font = new LiberationSans();
        int a = font.glyphId('A');
        assertNull(font.simpleFontSubsetter(Map.of((int) 'A', a, 0xFFFF, a)).apply(SUBSET_NAME));
        assertNotNull(font.simpleFontSubsetter(Map.of((int) 'A', a, 0xFFFE, a)).apply(SUBSET_NAME));
    }

    @Test
    void tablesThatTheFontDoesNotHaveAreLeftOut() throws IOException
    {
        // a font without the name, post and OS/2 tables
        var subsetter = new GlyfSubsetter(new LiberationSans().source(), mock(TrueTypeFont.class));
        var tables = new TreeMap<String, byte[]>();
        tables.put("head", new byte[54]);
        tables.put("glyf", new byte[0]);
        tables.put("name", subsetter.buildNameTable(SUBSET_NAME));
        tables.put("post", subsetter.buildPostTable());
        tables.put("OS/2", subsetter.buildOS2Table());
        var directory = new ByteArrayOutputStream();
        // the tables given are not changed, the body of an empty one takes no bytes when written
        subsetter.updateChecksum(new DataOutputStream(directory), unmodifiableSortedMap(tables));
        // only the glyf table can be empty, when no glyph of the subset has an outline
        assertEquals(List.of("glyf", "head"), tableTags(directory.toByteArray()));
    }

    private static List<String> tableTags(byte[] directory)
    {
        return IntStream.range(0, ByteBuffer.wrap(directory).getShort(4))
                .mapToObj(i -> new String(directory, 12 + 16 * i, 4, ISO_8859_1)).toList();
    }

    private static BaseTTFSubsetter subsetterWithNames(NameRecord... names) throws IOException
    {
        var naming = mock(NamingTable.class);
        when(naming.getNameRecords()).thenReturn(List.of(names));
        var font = mock(TrueTypeFont.class);
        when(font.getNaming()).thenReturn(naming);
        return new GlyfSubsetter(new LiberationSans().source(), font);
    }

    private static NameRecord windowsEnglishName(int nameId, String string)
    {
        var name = new NameRecord();
        name.setPlatformId(NameRecord.PLATFORM_WINDOWS);
        name.setPlatformEncodingId(NameRecord.ENCODING_WINDOWS_UNICODE_BMP);
        name.setLanguageId(NameRecord.LANGUAGE_WINDOWS_EN_US);
        name.setNameId(nameId);
        name.setString(string);
        return name;
    }

    /**
     * @return the names of a name table by their id, in the order of its records
     */
    private static Map<Integer, String> names(byte[] nameTable)
    {
        var table = ByteBuffer.wrap(nameTable);
        int strings = table.getShort(4);
        var names = new LinkedHashMap<Integer, String>();
        for (int record = 6; record < 6 + 12 * table.getShort(2); record += 12)
        {
            names.put((int) table.getShort(record + 6),
                    new String(nameTable, strings + table.getShort(record + 10),
                            table.getShort(record + 8), UTF_16BE));
        }
        return names;
    }

    private static BaseTTFSubsetter subsetter(String resource) throws IOException
    {
        try (var in = BaseTTFSubsetterTest.class.getResourceAsStream(resource))
        {
            var subsetter = new GlyfSubsetter(
                    SeekableSources.inMemorySeekableSourceFrom(in.readAllBytes()));
            subsetter.putAll(Map.of(65, 1));
            return subsetter;
        }
    }

    /**
     * A subsetter that builds the glyf and hmtx tables and no cmap, as the one of a CID font
     */
    private static class GlyfSubsetter extends BaseTTFSubsetter
    {
        private long[] loca;
        private byte[] glyf;
        private byte[] hmtx;

        GlyfSubsetter(SeekableSource font)
        {
            super("Test", font);
        }

        GlyfSubsetter(SeekableSource font, TrueTypeFont parsedFont)
        {
            super("Test", font, parsedFont);
        }

        @Override
        public COSStream doSubset(String subsetFontName) throws IOException
        {
            int lastGlyphId = getGlyphIds().last();
            setNumberOfGlyphs(lastGlyphId);
            loca = new long[lastGlyphId + 2];
            glyf = buildGlyfTable(loca);
            hmtx = buildHmtxTable();
            return new COSStream();
        }

        int advanceWidth(int glyphId)
        {
            return ByteBuffer.wrap(hmtx).getShort(4 * glyphId) & 0xFFFF;
        }
    }

    /**
     * A subsetter that builds the cmap table too, as the one of a simple font
     */
    private static class SimpleFontSubsetter extends GlyfSubsetter
    {
        SimpleFontSubsetter(SeekableSource font)
        {
            super(font);
        }

        @Override
        public COSStream doSubset(String subsetFontName) throws IOException
        {
            buildCMapTable(false);
            return super.doSubset(subsetFontName);
        }
    }

    /**
     * The bytes of LiberationSans, to be changed into those of a malformed font
     */
    private static class LiberationSans
    {
        private final ByteBuffer bytes;
        private final TrueTypeFont original;

        LiberationSans() throws IOException
        {
            try (var in = BaseTTFSubsetterTest.class.getResourceAsStream(LIBERATION_SANS))
            {
                bytes = ByteBuffer.wrap(in.readAllBytes());
                original = new TTFParser().parse(new ByteArrayInputStream(bytes.array()));
            }
        }

        int glyphId(int unicode) throws IOException
        {
            return original.getUnicodeCmapLookup().getGlyphId(unicode);
        }

        int numberOfGlyphs() throws IOException
        {
            return original.getNumberOfGlyphs();
        }

        long glyfLength() throws IOException
        {
            return original.getGlyph().getLength();
        }

        long locaEntry(int index) throws IOException
        {
            return original.getIndexToLocation().getOffsets()[index];
        }

        void locaEntry(int index, long value) throws IOException
        {
            bytes.putInt((int) original.getIndexToLocation().getOffset() + 4 * index, (int) value);
        }

        int advanceWidth(int glyphId) throws IOException
        {
            return original.getAdvanceWidth(glyphId);
        }

        void horizontalMetricsLength(long length)
        {
            // the entry of a table in the directory: tag, checksum, offset and length
            int entry = 12;
            while (bytes.getInt(entry) != 0x686D7478)
            {
                entry += 16;
            }
            bytes.putInt(entry + 12, (int) length);
        }

        boolean isInHorizontalMetrics(long position) throws IOException
        {
            var hmtx = original.getHorizontalMetrics();
            return position >= hmtx.getOffset() && position < hmtx.getOffset() + hmtx.getLength();
        }

        void numberOfContours(int glyphId, int value) throws IOException
        {
            int position = (int) (original.getGlyph().getOffset() + locaEntry(glyphId));
            bytes.putShort(position, (short) value);
        }

        void firstComponent(int glyphId, int component) throws IOException
        {
            // after the 10 bytes of the glyph header and the 2 of the flags of the component
            int position = (int) (original.getGlyph().getOffset() + locaEntry(glyphId)) + 12;
            bytes.putShort(position, (short) component);
        }

        SeekableSource source()
        {
            return SeekableSources.inMemorySeekableSourceFrom(bytes.array());
        }

        GlyfSubsetter subsetter(Map<Integer, Integer> codesToGlyphId)
        {
            var subsetter = new GlyfSubsetter(source());
            subsetter.putAll(codesToGlyphId);
            return subsetter;
        }

        GlyfSubsetter simpleFontSubsetter(Map<Integer, Integer> codesToGlyphId)
        {
            var subsetter = new SimpleFontSubsetter(source());
            subsetter.putAll(codesToGlyphId);
            return subsetter;
        }
    }
}
