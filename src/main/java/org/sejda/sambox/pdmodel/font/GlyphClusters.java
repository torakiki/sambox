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
package org.sejda.sambox.pdmodel.font;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.fontbox.ttf.CmapLookup;

/**
 * Finds the text of the glyphs that no character maps to (conjuncts, half forms, ligatures,
 * alternate forms), which goes to the /ToUnicode of the font so that the text they show can be read
 * back by readers that do not follow /ActualText.
 * <p>
 * It is found from the clusters the glyphs were shown in. A cluster is the glyphs that draw a piece
 * of text together, eg: a syllable. The characters of the cluster that its glyphs with a character
 * do not account for are what its other glyphs stand for.
 * <p>
 * This is worked out from all the clusters of the font at once, when the font is subset, so that
 * the result does not depend on the order the text was written in.
 */
final class GlyphClusters
{
    private static final class Cluster
    {
        final List<Integer> glyphIds;
        final String text;

        Cluster(List<Integer> glyphIds, String text)
        {
            this.glyphIds = new ArrayList<>(glyphIds);
            this.text = text;
        }

        @Override
        public boolean equals(Object other)
        {
            return other instanceof Cluster && glyphIds.equals(((Cluster) other).glyphIds)
                    && text.equals(((Cluster) other).text);
        }

        @Override
        public int hashCode()
        {
            return 31 * glyphIds.hashCode() + text.hashCode();
        }
    }

    /**
     * The glyphs of a cluster that no character maps to, and what they stand for together.
     */
    private static final class Unmapped
    {
        // in the order they are drawn
        final List<Integer> glyphIds = new ArrayList<>();
        // those drawn more than once in the cluster
        final Set<Integer> repeated = new HashSet<>();
        // in the order of the text
        String text;
        // false when one of the other glyphs is not the glyph of a character of the cluster
        boolean exact = true;
    }

    private final Set<Cluster> clusters = new LinkedHashSet<>();

    /**
     * @param glyphIds the glyphs that draw the text, in the order they are drawn
     * @param text     the text they draw
     */
    void add(List<Integer> glyphIds, String text)
    {
        clusters.add(new Cluster(glyphIds, text));
    }

    /**
     * What is certain comes first, wherever it is in the text: a glyph that is the only one of its
     * cluster without a text stands for all that is left of the cluster. That in turn leaves less
     * in the other clusters the glyph is part of. What is still shared by several glyphs after that
     * is split between them, which is a guess.
     *
     * @param cmap the characters of the font and their glyphs
     * @return the text of the glyphs that no character maps to
     */
    Map<Integer, String> resolve(CmapLookup cmap)
    {
        List<Unmapped> unresolved = new ArrayList<>();
        for (Cluster cluster : clusters)
        {
            Unmapped unmapped = unmapped(cluster, cmap);
            if (!unmapped.glyphIds.isEmpty())
            {
                unresolved.add(unmapped);
            }
        }

        Map<Integer, String> known = new HashMap<>();
        boolean found = true;
        while (found)
        {
            found = false;
            for (Unmapped unmapped : unresolved)
            {
                if (!unmapped.exact)
                {
                    continue;
                }
                List<Integer> unknown = new ArrayList<>();
                String left = withoutKnown(unmapped, known, unknown);
                if (left != null && !left.isEmpty() && unknown.size() == 1
                        && !unmapped.repeated.contains(unknown.get(0)))
                {
                    known.put(unknown.get(0), left);
                    found = true;
                }
            }
        }

        Map<Integer, String> guessed = new LinkedHashMap<>();
        for (Unmapped unmapped : unresolved)
        {
            List<Integer> unknown = new ArrayList<>();
            String left = withoutKnown(unmapped, known, unknown);
            if (left == null)
            {
                // what is known of its glyphs is not in this cluster
                left = unmapped.text;
            }
            List<String> parts = split(left, unknown.size());
            for (int i = 0; i < unknown.size() && i < parts.size(); i++)
            {
                guessed.putIfAbsent(unknown.get(i), parts.get(i));
            }
        }
        guessed.putAll(known);
        return guessed;
    }

    private static Unmapped unmapped(Cluster cluster, CmapLookup cmap)
    {
        int[] codePoints = cluster.text.codePoints().toArray();
        boolean[] accounted = new boolean[codePoints.length];
        Unmapped unmapped = new Unmapped();
        for (Integer glyphId : cluster.glyphIds)
        {
            List<Integer> codes = cmap.getCharCodes(glyphId);
            if (codes == null || codes.isEmpty())
            {
                if (unmapped.glyphIds.contains(glyphId))
                {
                    unmapped.repeated.add(glyphId);
                }
                else
                {
                    unmapped.glyphIds.add(glyphId);
                }
                continue;
            }
            boolean found = false;
            for (int i = 0; i < codePoints.length && !found; i++)
            {
                if (!accounted[i] && codes.contains(codePoints[i]))
                {
                    accounted[i] = true;
                    found = true;
                }
            }
            if (!found)
            {
                unmapped.exact = false;
            }
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < codePoints.length; i++)
        {
            if (!accounted[i])
            {
                text.appendCodePoint(codePoints[i]);
            }
        }
        unmapped.text = text.toString();
        return unmapped;
    }

    /**
     * @param unknown filled with the glyphs whose text is not known
     * @return what the glyphs stand for together without the text of those that are known, null if
     * the text of one of those is not part of it
     */
    private static String withoutKnown(Unmapped unmapped, Map<Integer, String> known,
            List<Integer> unknown)
    {
        String left = unmapped.text;
        boolean fits = true;
        for (Integer glyphId : unmapped.glyphIds)
        {
            String text = known.get(glyphId);
            if (text == null)
            {
                unknown.add(glyphId);
                continue;
            }
            int at = left.indexOf(text);
            if (at < 0)
            {
                fits = false;
            }
            else
            {
                left = left.substring(0, at) + left.substring(at + text.length());
            }
        }
        return fits ? left : null;
    }

    /**
     * Splits text between glyphs, in the order glyphs are drawn: a vowel sign drawn before its
     * consonant is a glyph of its own and comes first, a ra that starts a syllable is drawn last,
     * above it (reph). Consonants joined by a virama (a conjunct) stay together with their nukta,
     * unless there are more glyphs than that: then the consonants followed by a virama are glyphs
     * of their own (half forms) and the last glyph is the conjunct of the rest.
     *
     * @return the text of each glyph, less than count of them when there is not enough text
     */
    static List<String> split(String text, int count)
    {
        List<String> parts = new ArrayList<>();
        if (count <= 0 || text.isEmpty())
        {
            return parts;
        }
        if (count == 1)
        {
            parts.add(text);
            return parts;
        }
        int[] codePoints = text.codePoints().toArray();
        int from = 0;
        String reph = null;
        if (startsWithReph(codePoints))
        {
            reph = new String(codePoints, 0, 2);
            from = 2;
            count--;
        }

        String preBase = null;
        int previous = -1;
        for (int i = from; i < codePoints.length; i++)
        {
            String character = new String(Character.toChars(codePoints[i]));
            if (preBase == null && isPreBaseVowelSign(codePoints[i]))
            {
                preBase = character;
                continue;
            }
            boolean joins =
                    previous >= 0 && (isVirama(codePoints[previous]) || isVirama(codePoints[i])
                            || isNukta(codePoints[i]));
            if (joins && !parts.isEmpty())
            {
                parts.set(parts.size() - 1, parts.get(parts.size() - 1) + character);
            }
            else
            {
                parts.add(character);
            }
            previous = i;
        }
        if (parts.size() < count - (preBase != null ? 1 : 0))
        {
            // more glyphs than conjuncts: half forms
            List<String> halves = new ArrayList<>();
            for (String part : parts)
            {
                int[] partCodePoints = part.codePoints().toArray();
                StringBuilder half = new StringBuilder();
                for (int i = 0; i < partCodePoints.length; i++)
                {
                    half.appendCodePoint(partCodePoints[i]);
                    if (isVirama(partCodePoints[i]) && i < partCodePoints.length - 1)
                    {
                        halves.add(half.toString());
                        half.setLength(0);
                    }
                }
                if (half.length() > 0)
                {
                    halves.add(half.toString());
                }
            }
            parts = halves;
        }
        if (preBase != null)
        {
            parts.add(0, preBase);
        }
        // the last glyph takes all that is left
        while (parts.size() > count && parts.size() > 1)
        {
            String last = parts.remove(parts.size() - 1);
            parts.set(parts.size() - 1, parts.get(parts.size() - 1) + last);
        }
        if (reph != null)
        {
            parts.add(reph);
        }
        return parts;
    }

    // the Indic blocks from Devanagari to Malayalam share one layout, 128 characters each
    private static boolean isIndic(int codePoint)
    {
        return codePoint >= 0x0900 && codePoint <= 0x0D7F;
    }

    private static boolean isVirama(int codePoint)
    {
        return isIndic(codePoint) && (codePoint & 0x7F) == 0x4D;
    }

    private static boolean isNukta(int codePoint)
    {
        return isIndic(codePoint) && (codePoint & 0x7F) == 0x3C;
    }

    /**
     * @return true for a ra and a virama followed by a consonant, in the scripts where this ra is
     * drawn above the syllable
     */
    private static boolean startsWithReph(int[] codePoints)
    {
        if (codePoints.length < 3 || !isVirama(codePoints[1]) || (codePoints[0] & 0x7F) != 0x30
                || Character.getType(codePoints[2]) != Character.OTHER_LETTER)
        {
            return false;
        }
        switch (codePoints[0] & ~0x7F)
        {
        case 0x0900: // Devanagari
        case 0x0980: // Bengali
        case 0x0A80: // Gujarati
        case 0x0B00: // Oriya
        case 0x0C80: // Kannada
            return true;
        default:
            return false;
        }
    }

    private static boolean isPreBaseVowelSign(int codePoint)
    {
        if (!isIndic(codePoint))
        {
            return false;
        }
        int block = codePoint & ~0x7F;
        int offset = codePoint & 0x7F;
        switch (block)
        {
        case 0x0900: // Devanagari
        case 0x0A00: // Gurmukhi
        case 0x0A80: // Gujarati
            return offset == 0x3F;
        case 0x0980: // Bengali
            return offset == 0x3F || offset == 0x47 || offset == 0x48;
        case 0x0B00: // Oriya
            return offset == 0x47;
        case 0x0B80: // Tamil
        case 0x0D00: // Malayalam
            return offset >= 0x46 && offset <= 0x48;
        default:
            return false;
        }
    }
}
