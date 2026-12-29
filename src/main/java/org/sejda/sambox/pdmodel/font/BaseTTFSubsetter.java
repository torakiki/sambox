package org.sejda.sambox.pdmodel.font;
/*
 * Copyright 2022 Sober Lemur S.r.l.
 * Copyright 2022 Sejda BV
 *
 * Created 10/08/22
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

import static java.util.Objects.nonNull;
import static org.sejda.commons.util.RequireUtils.requireIOCondition;
import static org.sejda.commons.util.RequireUtils.requireNotBlank;
import static org.sejda.commons.util.RequireUtils.requireState;
import static org.sejda.sambox.pdmodel.font.FontUtils.isSubsettingPermitted;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

import org.apache.fontbox.ttf.CmapTable;
import org.apache.fontbox.ttf.GlyphTable;
import org.apache.fontbox.ttf.HeaderTable;
import org.apache.fontbox.ttf.HorizontalHeaderTable;
import org.apache.fontbox.ttf.HorizontalMetricsTable;
import org.apache.fontbox.ttf.MaximumProfileTable;
import org.apache.fontbox.ttf.NameRecord;
import org.apache.fontbox.ttf.NamingTable;
import org.apache.fontbox.ttf.OS2WindowsMetricsTable;
import org.apache.fontbox.ttf.PostScriptTable;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.sejda.commons.FastByteArrayOutputStream;
import org.sejda.io.SeekableSource;
import org.sejda.sambox.cos.COSStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Skeletal implementation for a TTF subsetter. To be used to subset embedded TrueType font and Type
 * 0 fonts with CIDFontType2 descendant This is based on the
 * {@link org.apache.fontbox.ttf.TTFSubsetter} in FontBox.
 *
 * @author Andrea Vacondio
 */
public abstract class BaseTTFSubsetter implements Function<String, COSStream>
{

    private static final Logger LOG = LoggerFactory.getLogger(BaseTTFSubsetter.class);

    private static final byte[] PAD_BUF = new byte[] { 0, 0, 0 };

    private static final int COMPOSITE_GLYPH_HEADER_LENGTH = 10;
    // flags of a component of a composite glyph
    private static final int ARG_1_AND_2_ARE_WORDS = 1;
    private static final int WE_HAVE_A_SCALE = 1 << 3;
    private static final int MORE_COMPONENTS = 1 << 5;
    private static final int WE_HAVE_AN_X_AND_Y_SCALE = 1 << 6;
    private static final int WE_HAVE_A_TWO_BY_TWO = 1 << 7;

    private final SeekableSource fontSource;
    private final SortedSet<Integer> glyphIds = new TreeSet<>();
    private final SortedMap<Integer, Integer> codeToGIDLookup = new TreeMap<>();
    private final String existingFontName;
    private TrueTypeFont font;
    private int numberOfGlyphs;

    /**
     * @param existingFontName name of the existing font
     * @param fontSource       the not subsetted font source
     * @param font             the existing and already parsed font. If null the fontSource will
     *                         be parsed to get the ttf font when needed
     */
    public BaseTTFSubsetter(String existingFontName, SeekableSource fontSource, TrueTypeFont font)
    {
        requireNotBlank(existingFontName, "Font name cannot be blank");
        this.existingFontName = existingFontName;
        this.fontSource = Objects.requireNonNull(fontSource);
        this.font = font;
        this.glyphIds.add(0);
    }

    public BaseTTFSubsetter(String existingFontName, SeekableSource fontSource)
    {
        this(existingFontName, fontSource, null);
    }

    /**
     * Adds all the given mappings code -> GID to this subsetter
     */
    public void putAll(Map<Integer, Integer> codesToGID)
    {
        this.codeToGIDLookup.putAll(codesToGID);
    }

    /**
     * Creates a subset of the font file containing only the glyphs added to this subsetter. If
     * anything happens null is returned
     *
     * @param subsetFontName the new subset font name
     * @return the subsetted font stream or null if anything went wrong
     */
    public COSStream apply(String subsetFontName)
    {
        LOG.debug("Subsetting {}", existingFontName);
        //TTFParser#parse already closes the InputStream so no need to close it
        try (TrueTypeFont font = getFont())
        {
            if (isSubsettingPermitted(font))
            {
                requireState(!codeToGIDLookup.isEmpty(),
                        "Unable to subset, no glyph was specified");
                this.glyphIds.addAll(codeToGIDLookup.values());
                validateGlyphIds();
                addCompositeGlyphs();
                return doSubset(subsetFontName);
            }
        }
        catch (Exception e)
        {
            LOG.error("Unable to subset font " + existingFontName, e);
        }
        return null;
    }

    public TrueTypeFont getFont() throws IOException
    {
        if (Objects.isNull(font))
        {
            font = new TTFParser(true, true).parse(
                    fontSource.view(0, fontSource.size()).asInputStream());
        }
        return font;
    }

    public SortedSet<Integer> getGlyphIds()
    {
        return Collections.unmodifiableSortedSet(glyphIds);
    }

    public abstract COSStream doSubset(String subsetFontName) throws IOException;

    /**
     * Initialize the subsetter before performing a subset
     */
    public void setNumberOfGlyphs(int numberOfGlyphs)
    {
        this.numberOfGlyphs = numberOfGlyphs;
    }

    /**
     * Writes the header and the table directory of the font and sets the checksum adjustment in its
     * head table. A table with no data is one that the font does not have: it gets no entry in the
     * directory and its body, when written, takes no bytes. Only the glyf table can be empty, when
     * no glyph of the subset has an outline.
     */
    protected void updateChecksum(DataOutputStream out, Map<String, byte[]> tables)
            throws IOException
    {
        var directory = tables.entrySet().stream().filter(this::isInDirectory).toList();
        long checksum = writeFileHeader(out, directory.size());
        long offset = 12L + 16L * directory.size();
        for (Map.Entry<String, byte[]> entry : directory)
        {
            checksum += writeTableHeader(out, entry.getKey(), offset, entry.getValue());
            offset += (entry.getValue().length + 3L) / 4 * 4;
        }
        checksum = 0xB1B0AFBAL - (checksum & 0xffffffffL);
        byte[] head = tables.get("head");
        // update checksumAdjustment in 'head' table
        head[8] = (byte) (checksum >>> 24);
        head[9] = (byte) (checksum >>> 16);
        head[10] = (byte) (checksum >>> 8);
        head[11] = (byte) checksum;
    }

    private boolean isInDirectory(Map.Entry<String, byte[]> table)
    {
        return table.getValue().length > 0 || GlyphTable.TAG.equals(table.getKey());
    }

    /**
     * Ignores the glyph ids that the font has no glyph for, there is nothing to keep for them. A
     * subset whose cmap would map a code to one of them is not made, see
     * {@link #buildCMapTable(boolean)}. A negative glyph id is a mistake of the caller: the glyph
     * it stands for is not known and a subset without it could miss a glyph that is used, so no
     * subset is made.
     */
    private void validateGlyphIds() throws IOException
    {
        requireState(glyphIds.first() >= 0,
                "Unable to subset, negative glyph id " + glyphIds.first());
        var notInTheFont = glyphIds.tailSet(getFont().getNumberOfGlyphs());
        if (!notInTheFont.isEmpty())
        {
            LOG.warn("Ignoring {} glyph ids that are not in the font {}", notInTheFont.size(),
                    existingFontName);
            notInTheFont.clear();
        }
    }

    private void addCompositeGlyphs() throws IOException
    {
        var toProcess = new ArrayDeque<>(glyphIds);
        long glyphsLength = 0;
        while (!toProcess.isEmpty())
        {
            ByteBuffer glyphData = readGlyph(toProcess.poll());
            glyphsLength += glyphData.limit();
            // the glyphs of a font do not overlap, so those of a subset cannot take more than it
            requireIOCondition(glyphsLength <= fontSource.size(),
                    "Unable to subset, the glyphs overlap and take more than the font");
            for (int component : componentsOf(glyphData))
            {
                if (isInFont(component) && glyphIds.add(component))
                {
                    toProcess.add(component);
                }
            }
        }
    }

    /**
     * @return the glyph ids of the components of the glyph, none if it is not a composite glyph
     */
    private Set<Integer> componentsOf(ByteBuffer glyphData)
    {
        var components = new HashSet<Integer>();
        if (isComposite(glyphData))
        {
            int offset = COMPOSITE_GLYPH_HEADER_LENGTH;
            int flags = MORE_COMPONENTS;
            // a component starts with its flags and its glyph id, a truncated glyph ends the list
            while ((flags & MORE_COMPONENTS) != 0 && offset + 4 <= glyphData.limit())
            {
                flags = glyphData.getShort(offset) & 0xffff;
                components.add(glyphData.getShort(offset + 2) & 0xffff);
                offset += componentLength(flags);
            }
        }
        return components;
    }

    /**
     * @return the length of a component with the given flags: the flags, the glyph id, the two
     * arguments and the transformation
     */
    private int componentLength(int flags)
    {
        int length = (flags & ARG_1_AND_2_ARE_WORDS) != 0 ? 8 : 6;
        if ((flags & WE_HAVE_A_TWO_BY_TWO) != 0)
        {
            return length + 8;
        }
        if ((flags & WE_HAVE_AN_X_AND_Y_SCALE) != 0)
        {
            return length + 4;
        }
        if ((flags & WE_HAVE_A_SCALE) != 0)
        {
            return length + 2;
        }
        return length;
    }

    private boolean isComposite(ByteBuffer glyphData)
    {
        // negative numberOfContours means a composite glyph
        return glyphData.limit() >= 2 && glyphData.getShort(0) < 0;
    }

    private boolean isInFont(int glyphId) throws IOException
    {
        return glyphId >= 0 && glyphId < getFont().getNumberOfGlyphs();
    }

    /**
     * @return the data of the glyph, limited to what the glyf table and the font source hold. No
     * data for a glyph that is not in the font.
     */
    private ByteBuffer readGlyph(int glyphId) throws IOException
    {
        if (isInFont(glyphId))
        {
            GlyphTable glyphTable = getFont().getGlyph();
            long[] offsets = getFont().getIndexToLocation().getOffsets();
            long tableEnd = Math.min(glyphTable.getOffset() + glyphTable.getLength(),
                    fontSource.size());
            long start = Math.min(glyphTable.getOffset() + offsets[glyphId], tableEnd);
            long end = Math.min(glyphTable.getOffset() + offsets[glyphId + 1], tableEnd);
            ByteBuffer glyphData = ByteBuffer.allocate((int) Math.max(0, end - start));
            fontSource.position(start);
            readFully(glyphData);
            requireIOCondition(!glyphData.hasRemaining(),
                    "Unable to subset, the glyph " + glyphId + " cannot be read");
            return glyphData.flip();
        }
        return ByteBuffer.allocate(0);
    }

    /**
     * Reads from the font source until the buffer is full or the source ends, a single read is not
     * required to fill the buffer.
     */
    private void readFully(ByteBuffer data) throws IOException
    {
        int read;
        do
        {
            read = fontSource.read(data);
        } while (read > 0 && data.hasRemaining());
    }

    protected byte[] buildHeadTable() throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream(54))
        {
            try (DataOutputStream out = new DataOutputStream(bos))
            {
                HeaderTable h = getFont().getHeader();
                writeFixed(out, h.getVersion());
                writeFixed(out, h.getFontRevision());
                writeUint32(out, 0); // h.getCheckSumAdjustment()
                writeUint32(out, h.getMagicNumber());
                writeUint16(out, h.getFlags());
                writeUint16(out, h.getUnitsPerEm());
                writeLongDateTime(out, h.getCreated());
                writeLongDateTime(out, h.getModified());
                writeSInt16(out, h.getXMin());
                writeSInt16(out, h.getYMin());
                writeSInt16(out, h.getXMax());
                writeSInt16(out, h.getYMax());
                writeUint16(out, h.getMacStyle());
                writeUint16(out, h.getLowestRecPPEM());
                writeSInt16(out, h.getFontDirectionHint());
                // force long format of 'loca' table
                writeSInt16(out, (short) 1); // h.getIndexToLocFormat()
                writeSInt16(out, h.getGlyphDataFormat());
            }
            return bos.toByteArray();
        }
    }

    protected byte[] buildHheaTable() throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            try (DataOutputStream out = new DataOutputStream(bos))
            {

                HorizontalHeaderTable h = getFont().getHorizontalHeader();
                writeFixed(out, h.getVersion());
                writeSInt16(out, h.getAscender());
                writeSInt16(out, h.getDescender());
                writeSInt16(out, h.getLineGap());
                writeUint16(out, h.getAdvanceWidthMax());
                //TODO verify if these need recalculation, what other PDF tools do?
                writeSInt16(out, h.getMinLeftSideBearing());
                writeSInt16(out, h.getMinRightSideBearing());
                writeSInt16(out, h.getXMaxExtent());
                writeSInt16(out, h.getCaretSlopeRise());
                writeSInt16(out, h.getCaretSlopeRun());
                writeSInt16(out, h.getReserved1()); // caretOffset
                writeSInt16(out, h.getReserved2());
                writeSInt16(out, h.getReserved3());
                writeSInt16(out, h.getReserved4());
                writeSInt16(out, h.getReserved5());
                writeSInt16(out, h.getMetricDataFormat());
                writeUint16(out, Math.min(h.getNumberOfHMetrics(), numberOfGlyphs + 1));
            }
            return bos.toByteArray();
        }
    }

    protected byte[] buildMaxpTable() throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            try (DataOutputStream out = new DataOutputStream(bos))
            {

                MaximumProfileTable p = getFont().getMaximumProfile();
                writeFixed(out, p.getVersion());
                writeUint16(out, numberOfGlyphs + 1);
                if (p.getVersion() >= 1.0f)
                {
                    writeUint16(out, p.getMaxPoints());
                    writeUint16(out, p.getMaxContours());
                    writeUint16(out, p.getMaxCompositePoints());
                    writeUint16(out, p.getMaxCompositeContours());
                    writeUint16(out, p.getMaxZones());
                    writeUint16(out, p.getMaxTwilightPoints());
                    writeUint16(out, p.getMaxStorage());
                    writeUint16(out, p.getMaxFunctionDefs());
                    writeUint16(out, p.getMaxInstructionDefs());
                    writeUint16(out, p.getMaxStackElements());
                    writeUint16(out, p.getMaxSizeOfInstructions());
                    writeUint16(out, p.getMaxComponentElements());
                    writeUint16(out, p.getMaxComponentDepth());
                }
            }
            return bos.toByteArray();
        }
    }

    protected byte[] buildNameTable(String subsetFontName) throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            try (DataOutputStream out = new DataOutputStream(bos))
            {
                NamingTable name = getFont().getNaming();
                if (nonNull(name))
                {
                    // sorted by name id, as the records of a name table are
                    Map<Integer, byte[]> records = new TreeMap<>();
                    records.put(0, "This is a subeset for internal PDF use".getBytes(
                            StandardCharsets.UTF_16BE));
                    records.put(1, subsetFontName.getBytes(StandardCharsets.UTF_16BE));
                    // the only name taken from the font, the first one found that can be read
                    name.getNameRecords().stream().filter(this::isSubfamilyName)
                            .map(NameRecord::getString).filter(Objects::nonNull).findFirst()
                            .ifPresent(subfamily -> records.put(2,
                                    subfamily.getBytes(StandardCharsets.UTF_16BE)));
                    records.put(4, subsetFontName.getBytes(StandardCharsets.UTF_16BE));
                    records.put(5, "Version 1.0".getBytes(StandardCharsets.UTF_16BE));
                    records.put(6, subsetFontName.getBytes(StandardCharsets.UTF_16BE));

                    writeUint16(out, 0);
                    writeUint16(out, records.size());
                    writeUint16(out, 2 * 3 + 2 * 6 * records.size());
                    int offset = 0;
                    for (Map.Entry<Integer, byte[]> nameRecord : records.entrySet())
                    {
                        writeUint16(out, NameRecord.PLATFORM_WINDOWS);
                        writeUint16(out, NameRecord.ENCODING_WINDOWS_UNICODE_BMP);
                        writeUint16(out, NameRecord.LANGUAGE_WINDOWS_EN_US);
                        writeUint16(out, nameRecord.getKey());
                        writeUint16(out, nameRecord.getValue().length);
                        writeUint16(out, offset);
                        offset += nameRecord.getValue().length;
                    }

                    for (byte[] bytes : records.values())
                    {
                        out.write(bytes);
                    }
                }
            }
            return bos.toByteArray();
        }
    }

    private boolean isSubfamilyName(NameRecord nr)
    {
        return nr.getPlatformId() == NameRecord.PLATFORM_WINDOWS
                && nr.getPlatformEncodingId() == NameRecord.ENCODING_WINDOWS_UNICODE_BMP
                && nr.getLanguageId() == NameRecord.LANGUAGE_WINDOWS_EN_US
                && nr.getNameId() == NameRecord.NAME_FONT_SUB_FAMILY_NAME;
    }

    protected byte[] buildGlyfTable(long[] newOffsets) throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            long newOffset = 0;  // new offset for the glyph in the subset font
            // for each glyph in the subset + 1 last additional entry:
            // "In the particular case of the last glyph(s), loca[n] will be equal the length of the glyph data ('glyf') table"
            for (int glyphId = 0; glyphId <= numberOfGlyphs + 1; glyphId++)
            {
                newOffsets[glyphId] = newOffset;
                if (glyphIds.contains(glyphId))
                {
                    ByteBuffer glyphData = readGlyph(glyphId);
                    bos.write(glyphData.array(), 0, glyphData.limit());
                    // offset to start next glyph
                    newOffset += glyphData.limit();
                }
            }
            return bos.toByteArray();
        }
    }

    protected byte[] buildLocaTable(long[] newOffsets) throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            try (DataOutputStream out = new DataOutputStream(bos))
            {
                for (long offset : newOffsets)
                {
                    writeUint32(out, offset);
                }
            }
            return bos.toByteArray();
        }
    }

    /**
     * @return the horizontal metrics of the glyphs of the subset. The glyphs keep their ids, so
     * these are the first bytes of the table of the font: advance width and left side bearing for
     * the glyphs up to numberOfHMetrics, the left side bearing only for those that follow. What a
     * table that is too short does not have is written as zeros, the table keeps its length. No
     * subset is made of a font whose file ends before the table does, or before the metrics that
     * numberOfHMetrics counts: FontBox cannot read it.
     * @throws IOException if the font source ends inside the table: it is not what FontBox parsed,
     *                     and zeros would be written for metrics that the font has.
     */
    protected byte[] buildHmtxTable() throws IOException
    {
        HorizontalMetricsTable hmtx = getFont().getHorizontalMetrics();
        int numberOfHMetrics = getFont().getHorizontalHeader().getNumberOfHMetrics();
        int glyphs = numberOfGlyphs + 1;
        int length =
                4 * Math.min(glyphs, numberOfHMetrics) + 2 * Math.max(0, glyphs - numberOfHMetrics);
        ByteBuffer data = ByteBuffer.allocate(length);
        data.limit((int) Math.min(length, hmtx.getLength()));
        fontSource.position(hmtx.getOffset());
        readFully(data);
        requireIOCondition(!data.hasRemaining(),
                "Unable to subset, the horizontal metrics cannot be read");
        return data.array();
    }

    protected byte[] buildPostTable() throws IOException
    {
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            PostScriptTable post = getFont().getPostScript();
            if (nonNull(post))
            {
                try (DataOutputStream out = new DataOutputStream(bos))
                {
                    writeFixed(out, 3.0);
                    writeFixed(out, post.getItalicAngle());
                    writeSInt16(out, post.getUnderlinePosition());
                    writeSInt16(out, post.getUnderlineThickness());
                    writeUint32(out, post.getIsFixedPitch());
                    writeUint32(out, post.getMinMemType42());
                    writeUint32(out, post.getMaxMemType42());
                    writeUint32(out, post.getMinMemType1());
                    writeUint32(out, post.getMaxMemType1());
                }
            }
            return bos.toByteArray();
        }
    }

    protected byte[] buildOS2Table() throws IOException
    {
        OS2WindowsMetricsTable os2 = getFont().getOS2Windows();
        if (nonNull(os2))
        {
            return new OS2TableWriter(os2).write(codeToGIDLookup.firstKey(),
                    codeToGIDLookup.lastKey());
        }
        return new byte[0];
    }

    /**
     * @return the cmap table of the subset, the only way it has to find the glyph of a code
     * @throws IOException if the subset would not be drawn like the font. A code is mapped to a
     *                     glyph id that is not in the font: some readers then find the glyph of
     *                     the code by its name, which the subset does not keep. Or a code is
     *                     negative or above 0xFFFE: the format 4 cmap written here cannot map it,
     *                     0xFFFF ends it.
     */
    protected byte[] buildCMapTable(boolean symbolic) throws IOException
    {
        int highestGlyphId = Collections.max(codeToGIDLookup.values());
        requireIOCondition(isInFont(highestGlyphId),
                "Unable to subset, a code is mapped to the glyph id " + highestGlyphId
                        + " that is not in the font");
        // todo: need format Format 12 for non-BMP
        int lowestCode = codeToGIDLookup.firstKey();
        int highestCode = codeToGIDLookup.lastKey();
        requireIOCondition(lowestCode >= 0 && highestCode < 0xFFFF,
                "Unable to subset, the codes go from " + lowestCode + " to " + highestCode
                        + " and a format 4 cmap maps only those from 0 to 65534");
        try (FastByteArrayOutputStream bos = new FastByteArrayOutputStream())
        {
            try (DataOutputStream out = new DataOutputStream(bos))
            {

                // cmap header
                writeUint16(out, 0); // version
                writeUint16(out, 1); // numberSubtables

                // encoding record
                writeUint16(out, CmapTable.PLATFORM_WINDOWS); // platformID
                if (symbolic)
                {
                    writeUint16(out, CmapTable.ENCODING_WIN_SYMBOL); // platformSpecificID
                }
                else
                {
                    writeUint16(out, CmapTable.ENCODING_WIN_UNICODE_BMP); // platformSpecificID
                }
                writeUint32(out, 12); // offset 4 * 2 + 4

                // build Format 4 subtable (Unicode BMP)
                Iterator<Map.Entry<Integer, Integer>> it = codeToGIDLookup.entrySet().iterator();
                Map.Entry<Integer, Integer> lastChar = it.next();
                Map.Entry<Integer, Integer> prevChar = lastChar;
                int lastGid = lastChar.getValue();

                // +1 because .notdef is missing in uniToGID
                int[] startCode = new int[codeToGIDLookup.size() + 1];
                int[] endCode = new int[startCode.length];
                int[] idDelta = new int[startCode.length];
                int segCount = 0;
                while (it.hasNext())
                {
                    Map.Entry<Integer, Integer> curChar2Gid = it.next();
                    int curGid = curChar2Gid.getValue();

                    if (curChar2Gid.getKey() != prevChar.getKey() + 1
                            || curGid - lastGid != curChar2Gid.getKey() - lastChar.getKey())
                    {
                        if (lastGid != 0)
                        {
                            // don't emit ranges, which map to GID 0, the
                            // undef glyph is emitted a the very last segment
                            startCode[segCount] = lastChar.getKey();
                            endCode[segCount] = prevChar.getKey();
                            idDelta[segCount] = lastGid - lastChar.getKey();
                            segCount++;
                        }
                        else if (!lastChar.getKey().equals(prevChar.getKey()))
                        {
                            // shorten ranges which start with GID 0 by one
                            startCode[segCount] = lastChar.getKey() + 1;
                            endCode[segCount] = prevChar.getKey();
                            idDelta[segCount] = lastGid - lastChar.getKey();
                            segCount++;
                        }
                        lastGid = curGid;
                        lastChar = curChar2Gid;
                    }
                    prevChar = curChar2Gid;
                }

                // trailing segment
                startCode[segCount] = lastChar.getKey();
                endCode[segCount] = prevChar.getKey();
                idDelta[segCount] = lastGid - lastChar.getKey();
                segCount++;

                // GID 0
                startCode[segCount] = 0xffff;
                endCode[segCount] = 0xffff;
                idDelta[segCount] = 1;
                segCount++;

                // write format 4 subtable
                int searchRange = 2 * (int) Math.pow(2, log2(segCount));
                writeUint16(out, 4); // format
                writeUint16(out, 8 * 2 + segCount * 4 * 2); // length
                writeUint16(out, 0); // language
                writeUint16(out, segCount * 2); // segCountX2
                writeUint16(out, searchRange); // searchRange
                writeUint16(out, log2(searchRange / 2)); // entrySelector
                writeUint16(out, 2 * segCount - searchRange); // rangeShift

                // endCode[segCount]
                for (int i = 0; i < segCount; i++)
                {
                    writeUint16(out, endCode[i]);
                }

                // reservedPad
                writeUint16(out, 0);

                // startCode[segCount]
                for (int i = 0; i < segCount; i++)
                {
                    writeUint16(out, startCode[i]);
                }

                // idDelta[segCount]
                for (int i = 0; i < segCount; i++)
                {
                    writeUint16(out, idDelta[i]);
                }

                for (int i = 0; i < segCount; i++)
                {
                    writeUint16(out, 0);
                }

            }
            return bos.toByteArray();
        }
    }

    private void writeFixed(DataOutputStream out, double f) throws IOException
    {
        double ip = Math.floor(f);
        double fp = (f - ip) * 65536.0;
        out.writeShort((int) ip);
        out.writeShort((int) fp);
    }

    private void writeUint32(DataOutputStream out, long l) throws IOException
    {
        out.writeInt((int) l);
    }

    private void writeUint16(DataOutputStream out, int i) throws IOException
    {
        out.writeShort(i);
    }

    private void writeSInt16(DataOutputStream out, short i) throws IOException
    {
        out.writeShort(i);
    }

    private void writeLongDateTime(DataOutputStream out, Calendar calendar) throws IOException
    {
        // inverse operation of TTFDataStream.readInternationalDate()
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.set(1904, 0, 1, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long millisFor1904 = cal.getTimeInMillis();
        long secondsSince1904 = (calendar.getTimeInMillis() - millisFor1904) / 1000L;
        out.writeLong(secondsSince1904);
    }

    /**
     * @param out     The data output stream.
     * @param nTables The number of table.
     * @return The file offset of the first TTF table to write.
     * @throws IOException Upon errors.
     */
    private long writeFileHeader(DataOutputStream out, int nTables) throws IOException
    {
        out.writeInt(0x00010000);
        out.writeShort(nTables);

        int mask = Integer.highestOneBit(nTables);
        int searchRange = mask * 16;
        out.writeShort(searchRange);

        int entrySelector = log2(mask);

        out.writeShort(entrySelector);

        // numTables * 16 - searchRange
        int last = 16 * nTables - searchRange;
        out.writeShort(last);

        return 0x00010000L + toUInt32(nTables, searchRange) + toUInt32(entrySelector, last);
    }

    private long writeTableHeader(DataOutputStream out, String tag, long offset, byte[] bytes)
            throws IOException
    {
        long checksum = 0;
        for (int nup = 0, n = bytes.length; nup < n; nup++)
        {
            checksum += (bytes[nup] & 0xffL) << 24 - nup % 4 * 8;
        }
        checksum &= 0xffffffffL;

        byte[] tagbytes = tag.getBytes(StandardCharsets.US_ASCII);

        out.write(tagbytes, 0, 4);
        out.writeInt((int) checksum);
        out.writeInt((int) offset);
        out.writeInt(bytes.length);

        // account for the checksum twice, once for the header field, once for the content itself
        return toUInt32(tagbytes) + checksum + checksum + offset + bytes.length;
    }

    public void writeTableBody(OutputStream os, byte[] bytes) throws IOException
    {
        int n = bytes.length;
        os.write(bytes);
        if (n % 4 != 0)
        {
            os.write(PAD_BUF, 0, 4 - n % 4);
        }
    }

    private long toUInt32(int high, int low)
    {
        return (high & 0xffffL) << 16 | low & 0xffffL;
    }

    private long toUInt32(byte[] bytes)
    {
        return (bytes[0] & 0xffL) << 24 | (bytes[1] & 0xffL) << 16 | (bytes[2] & 0xffL) << 8
                | bytes[3] & 0xffL;
    }

    private int log2(int num)
    {
        return (int) Math.floor(Math.log(num) / Math.log(2));
    }
}
