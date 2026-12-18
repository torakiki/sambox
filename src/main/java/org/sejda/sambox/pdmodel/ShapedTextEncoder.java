/*
 * Copyright 2026 Sejda BV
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
package org.sejda.sambox.pdmodel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.fontbox.ttf.CmapLookup;
import org.sejda.sambox.pdmodel.font.PDCIDFont;
import org.sejda.sambox.pdmodel.font.PDCIDFontType2;
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;

/**
 * Writes shaped text as content stream operators: glyph ids shown with TJ, moved where the shaper
 * placed them, and /ActualText around the words whose glyphs do not map back to their characters
 * one to one and in order.
 * <p>
 * It also tells the font which glyphs to keep in its subset, and the text of the clusters with
 * glyphs no character maps to (ligatures, alternate forms): the font finds what these glyphs
 * stand for, which goes to its /ToUnicode. Readers that follow /ActualText get the exact text. The others get what /ToUnicode can
 * express, a string per glyph in the order glyphs are drawn: readable, but not always in the
 * order the text was typed.
 * <p>
 * Text written right to left (arabic) is written the way PDF writers have always written it, which
 * is what readers expect: glyphs in the order they are drawn, from left to right, each with the
 * letter it stands for in /ToUnicode. Readers put the letters back in the order of the text.
 * /ActualText in the order of the text would be reversed by the readers that do so, so it is only
 * used around the few clusters whose glyphs cannot each be given a text.
 */
final class ShapedTextEncoder
{
    // adjustments below this, in thousandths of the font size, are not written: the widths of the
    // font are rounded to whole units, shapers work with exact ones. What is skipped is not lost,
    // it is part of the next adjustment
    private static final float MIN_ADJUSTMENT = 1f;

    private final PDType0Font font;
    private final float fontSize;
    private final CmapLookup cmap;
    private final DecimalFormat format = new DecimalFormat("0.####",
            DecimalFormatSymbols.getInstance(Locale.US));
    private final StringBuilder out = new StringBuilder();
    private final StringBuilder array = new StringBuilder();
    private final Set<Integer> glyphIds = new LinkedHashSet<>();
    // the clusters that are not the glyphs of their characters one to one, and their text
    private final List<List<Integer>> clusterGlyphs = new ArrayList<>();
    private final List<String> clusterTexts = new ArrayList<>();
    // where the PDF reader is after the glyphs shown so far, with the widths of the font
    private float pen = 0;
    private float rise = 0;

    private ShapedTextEncoder(PDType0Font font, float fontSize)
    {
        this.font = font;
        this.fontSize = fontSize;
        this.cmap = font.getCmapLookup();
    }

    /**
     * @return the operators showing the text, to be written inside a text object (BT) after the
     * font was set. The text rise is 0 afterwards.
     */
    static byte[] encode(ShapedText shaped, PDType0Font font, float fontSize) throws IOException
    {
        if (font.getCmapLookup() == null)
        {
            throw new IllegalArgumentException(
                    "Shaped text can be shown only with a font created for embedding, the codes of "
                            + font.getName() + " are not glyph ids");
        }
        requireGlyphsOf(font, shaped);
        ShapedTextEncoder encoder = new ShapedTextEncoder(font, fontSize);
        encoder.write(shaped);
        if (font.willBeSubset())
        {
            font.addGlyphsToSubset(encoder.glyphIds);
            for (int i = 0; i < encoder.clusterGlyphs.size(); i++)
            {
                font.addClusterToSubset(encoder.clusterGlyphs.get(i), encoder.clusterTexts.get(i));
            }
        }
        return encoder.out.toString().getBytes(StandardCharsets.US_ASCII);
    }

    /**
     * Shapers can return ids that are not glyphs of the font, eg: 65535 is what the text layout of
     * the JDK returns for a tab or a line break. Such an id cannot be shown, and a font cannot be
     * subset with it.
     */
    private static void requireGlyphsOf(PDType0Font font, ShapedText shaped) throws IOException
    {
        PDCIDFont descendant = font.getDescendantFont();
        if (!(descendant instanceof PDCIDFontType2))
        {
            return;
        }
        int glyphCount = ((PDCIDFontType2) descendant).getTrueTypeFont().getNumberOfGlyphs();
        for (ShapedGlyph glyph : shaped.getGlyphs())
        {
            if (glyph.getGlyphId() >= glyphCount)
            {
                throw new IllegalArgumentException(
                        "Glyph id " + glyph.getGlyphId() + " is not a glyph of " + font.getName()
                                + ", which has " + glyphCount + " glyphs");
            }
        }
    }

    private static final class Cluster
    {
        final int start;
        final int end;
        final List<ShapedGlyph> glyphs = new ArrayList<>();

        Cluster(int start, int end)
        {
            this.start = start;
            this.end = end;
        }
    }

    private void write(ShapedText shaped) throws IOException
    {
        String text = shaped.getText();

        List<Cluster> clusters = new ArrayList<>();
        Cluster current = null;
        for (ShapedGlyph glyph : shaped.getGlyphs())
        {
            if (current == null || current.start != glyph.getClusterStart())
            {
                current = new Cluster(glyph.getClusterStart(), glyph.getClusterEnd());
                clusters.add(current);
            }
            current.glyphs.add(glyph);
        }

        if (shaped.isRightToLeft())
        {
            writeRightToLeft(clusters, text);
        }
        else
        {
            writeLeftToRight(clusters, text);
        }

        // leave the reader where the text ends for the shaper
        adjust(shaped.getWidth());
        flush();
        if (rise != 0)
        {
            out.append("0 Ts\n");
        }
    }

    private void writeLeftToRight(List<Cluster> clusters, String text) throws IOException
    {
        // words: clusters up to the next space
        int index = 0;
        while (index < clusters.size())
        {
            Cluster first = clusters.get(index);
            if (isSpace(text, first))
            {
                String space = text.substring(first.start, first.end);
                if (!isOneToOne(first, space))
                {
                    // fonts can have more than one glyph for the space
                    mapToUnicode(first, space);
                }
                show(first);
                index++;
                continue;
            }
            int last = index;
            boolean actualText = false;
            while (last < clusters.size() && !isSpace(text, clusters.get(last)))
            {
                Cluster cluster = clusters.get(last);
                String clusterText = text.substring(cluster.start, cluster.end);
                if (!isOneToOne(cluster, clusterText))
                {
                    actualText = true;
                    mapToUnicode(cluster, clusterText);
                }
                last++;
            }
            if (actualText)
            {
                flush();
                String word = text.substring(first.start, clusters.get(last - 1).end);
                out.append("/Span <</ActualText <").append(hex(utf16(word))).append(">>> BDC\n");
            }
            for (int i = index; i < last; i++)
            {
                show(clusters.get(i));
            }
            if (actualText)
            {
                flush();
                out.append("EMC\n");
            }
            index = last;
        }
    }

    /**
     * @param clusters in the order they are drawn: the last one of the text comes first
     */
    private void writeRightToLeft(List<Cluster> clusters, String text) throws IOException
    {
        for (Cluster cluster : clusters)
        {
            String clusterText = text.substring(cluster.start, cluster.end);
            boolean actualText = !isSpace(text, cluster) && !mapToUnicodeRightToLeft(cluster,
                    clusterText);
            if (isSpace(text, cluster) && !isOneToOne(cluster, clusterText))
            {
                mapToUnicode(cluster, clusterText);
            }
            if (actualText)
            {
                flush();
                out.append("/Span <</ActualText <").append(hex(utf16(clusterText)))
                        .append(">>> BDC\n");
            }
            show(cluster);
            if (actualText)
            {
                flush();
                out.append("EMC\n");
            }
        }
    }

    /**
     * Gives each glyph of the cluster its text, for the /ToUnicode of the font: the one glyph of
     * a letter or of a ligature, or as many glyphs as characters (a letter and its marks), which
     * are drawn in the reverse order of the text.
     *
     * @return false if the glyphs cannot each be given a text, eg: a letter drawn as two glyphs.
     * The font then makes a guess, and the cluster needs /ActualText
     */
    private boolean mapToUnicodeRightToLeft(Cluster cluster, String clusterText)
    {
        int[] codePoints = clusterText.codePoints().toArray();
        int count = cluster.glyphs.size();
        if (count == 1)
        {
            return mapToUnicode(cluster.glyphs.get(0).getGlyphId(), clusterText);
        }
        if (count == codePoints.length)
        {
            boolean mapped = true;
            for (int i = 0; i < count; i++)
            {
                String character = new String(Character.toChars(codePoints[count - 1 - i]));
                mapped &= mapToUnicode(cluster.glyphs.get(i).getGlyphId(), character);
            }
            return mapped;
        }
        // in the order of the text, as the glyphs of the clusters written left to right
        List<Integer> clusterGlyphIds = new ArrayList<>();
        for (int i = count - 1; i >= 0; i--)
        {
            clusterGlyphIds.add(cluster.glyphs.get(i).getGlyphId());
        }
        clusterGlyphs.add(clusterGlyphIds);
        clusterTexts.add(clusterText);
        return false;
    }

    /**
     * @return true if the /ToUnicode of the font will have this text for the glyph: it is the
     * glyph of the character, of one of its presentation forms (the form an arabic letter takes
     * in a word, which readers turn back into the letter), or a glyph no character maps to, whose
     * text the font takes from here
     */
    private boolean mapToUnicode(int glyphId, String glyphText)
    {
        List<Integer> codes = cmap.getCharCodes(glyphId);
        if (codes == null || codes.isEmpty())
        {
            clusterGlyphs.add(List.of(glyphId));
            clusterTexts.add(glyphText);
            return true;
        }
        // the font writes the first one
        String code = new String(Character.toChars(codes.get(0)));
        return code.equals(glyphText) || Normalizer.normalize(code, Normalizer.Form.NFKC)
                .equals(Normalizer.normalize(glyphText, Normalizer.Form.NFKC));
    }

    private void show(Cluster cluster) throws IOException
    {
        for (ShapedGlyph glyph : cluster.glyphs)
        {
            if (Math.abs(glyph.getY() - rise) >= MIN_ADJUSTMENT)
            {
                // the text rise is in text space units, not scaled by the font size
                flush();
                // + 0: shapers can return a negative zero, which would be written as -0
                rise = glyph.getY() + 0f;
                out.append(format.format(rise * fontSize / 1000f)).append(" Ts\n");
            }
            adjust(glyph.getX());
            array.append('<').append(hex(font.encodeGlyphId(glyph.getGlyphId()))).append('>');
            pen += font.getWidth(glyph.getGlyphId());
            glyphIds.add(glyph.getGlyphId());
        }
    }

    /**
     * Moves to the given position. A number in a TJ array moves back by that many thousandths of
     * the font size.
     */
    private void adjust(float x)
    {
        float adjustment = pen - x;
        if (Math.abs(adjustment) >= MIN_ADJUSTMENT)
        {
            String number = format.format(adjustment);
            if (!"0".equals(number) && !"-0".equals(number))
            {
                array.append(' ').append(number).append(' ');
                pen = x;
            }
        }
    }

    private void flush()
    {
        if (array.length() > 0)
        {
            out.append('[').append(array).append("] TJ\n");
            array.setLength(0);
        }
    }

    private static boolean isSpace(String text, Cluster cluster)
    {
        return text.substring(cluster.start, cluster.end).codePoints()
                .allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
    }

    /**
     * @return true if the glyphs of the cluster are the glyphs of its characters, in order
     */
    private boolean isOneToOne(Cluster cluster, String clusterText)
    {
        int[] codePoints = clusterText.codePoints().toArray();
        if (codePoints.length != cluster.glyphs.size())
        {
            return false;
        }
        for (int i = 0; i < codePoints.length; i++)
        {
            if (cmap.getGlyphId(codePoints[i]) != cluster.glyphs.get(i).getGlyphId())
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Keeps the glyphs of the cluster and its text for the font, which finds what the glyphs that
     * no character maps to stand for.
     */
    private void mapToUnicode(Cluster cluster, String clusterText)
    {
        List<Integer> clusterGlyphIds = new ArrayList<>();
        for (ShapedGlyph glyph : cluster.glyphs)
        {
            clusterGlyphIds.add(glyph.getGlyphId());
        }
        clusterGlyphs.add(clusterGlyphIds);
        clusterTexts.add(clusterText);
    }

    private static byte[] utf16(String text)
    {
        byte[] chars = text.getBytes(StandardCharsets.UTF_16BE);
        byte[] bytes = new byte[chars.length + 2];
        bytes[0] = (byte) 0xFE;
        bytes[1] = (byte) 0xFF;
        System.arraycopy(chars, 0, bytes, 2, chars.length);
        return bytes;
    }

    private static String hex(byte[] bytes)
    {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes)
        {
            hex.append(String.format("%02X", b & 0xff));
        }
        return hex.toString();
    }
}
