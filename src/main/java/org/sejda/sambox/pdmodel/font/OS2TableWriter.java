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

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.fontbox.ttf.OS2WindowsMetricsTable;

/**
 * Writes the OS/2 table of a subset of a TrueType font from the OS/2 table of the font, with the
 * fields of the version of that table.
 */
final class OS2TableWriter
{
    /**
     * Lengths of the OS/2 table versions 0 to 4
     */
    private static final int[] TABLE_LENGTHS = { 78, 86, 96, 96, 96 };
    /**
     * Bits of fsSelection defined in the OS/2 table versions 0 to 3
     */
    private static final int FS_SELECTION_BEFORE_VERSION_4 = 0x7F;

    private final OS2WindowsMetricsTable os2;

    OS2TableWriter(OS2WindowsMetricsTable os2)
    {
        this.os2 = os2;
    }

    /**
     * @param firstCharIndex the lowest character code of the subset
     * @param lastCharIndex  the highest character code of the subset
     * @return the OS/2 table of the subset
     */
    byte[] write(int firstCharIndex, int lastCharIndex) throws IOException
    {
        int version = versionToWrite();
        var bos = new ByteArrayOutputStream(TABLE_LENGTHS[version]);
        try (var out = new DataOutputStream(bos))
        {
            out.writeShort(version);
            out.writeShort(os2.getAverageCharWidth());
            out.writeShort(os2.getWeightClass());
            out.writeShort(os2.getWidthClass());

            out.writeShort(os2.getFsType());

            out.writeShort(os2.getSubscriptXSize());
            out.writeShort(os2.getSubscriptYSize());
            out.writeShort(os2.getSubscriptXOffset());
            out.writeShort(os2.getSubscriptYOffset());

            out.writeShort(os2.getSuperscriptXSize());
            out.writeShort(os2.getSuperscriptYSize());
            out.writeShort(os2.getSuperscriptXOffset());
            out.writeShort(os2.getSuperscriptYOffset());

            out.writeShort(os2.getStrikeoutSize());
            out.writeShort(os2.getStrikeoutPosition());
            out.writeShort(os2.getFamilyClass());
            out.write(os2.getPanose());

            // ulUnicodeRange1 to ulUnicodeRange4
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);

            out.write(os2.getAchVendId().getBytes(StandardCharsets.US_ASCII));

            out.writeShort(fsSelection(version));
            out.writeShort(firstCharIndex);
            out.writeShort(lastCharIndex);
            out.writeShort(os2.getTypoAscender());
            out.writeShort(os2.getTypoDescender());
            out.writeShort(os2.getTypoLineGap());
            out.writeShort(os2.getWinAscent());
            out.writeShort(os2.getWinDescent());
            if (version >= 1)
            {
                out.writeInt((int) os2.getCodePageRange1());
                out.writeInt((int) os2.getCodePageRange2());
            }
            if (version >= 2)
            {
                out.writeShort(os2.getHeight());
                out.writeShort(os2.getCapHeight());
                out.writeShort(os2.getDefaultChar());
                out.writeShort(os2.getBreakChar());
                out.writeShort(os2.getMaxContext());
            }
        }
        return bos.toByteArray();
    }

    /**
     * The OS/2 table is written with the fields of the version of the font table, up to version 4
     * since the fields of version 5 are not read. A table that is too short for its version, like
     * the ones written by subsetters that kept the version but wrote only the version 0 fields, is
     * written with the fields of the highest version it contains.
     *
     * @return the version of the OS/2 table to write
     */
    private int versionToWrite()
    {
        int version = Math.min(os2.getVersion(), 4);
        while (version > 0 && os2.getLength() < TABLE_LENGTHS[version])
        {
            version--;
        }
        return version;
    }

    /**
     * Bits 7 to 9 of fsSelection were defined in version 4 of the OS/2 table and are reserved in
     * the previous versions.
     *
     * @return the fsSelection of the font for an OS/2 table of the given version
     */
    private int fsSelection(int version)
    {
        int fsSelection = os2.getFsSelection();
        return version < 4 ? fsSelection & FS_SELECTION_BEFORE_VERSION_4 : fsSelection;
    }
}
