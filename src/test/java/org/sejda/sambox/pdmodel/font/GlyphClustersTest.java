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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.fontbox.ttf.CmapLookup;
import org.junit.jupiter.api.Test;

public class GlyphClustersTest
{
    // glyphs of characters
    private static final int I = 1; // ि
    private static final int II = 2; // ी
    private static final int E = 3; // े
    private static final int NA = 4; // ನ
    private static final int A = 5; // a
    // glyphs that no character maps to
    private static final int I_WIDE = 100; // ि, a wider one
    private static final int HALF_SA = 101; // स्
    private static final int TRA = 102; // त्र
    private static final int KSHA = 103; // क्ष
    private static final int TTA = 104; // त्त
    private static final int REPH = 105; // र्
    private static final int SHE = 106; // ಶೆ
    private static final int NA_BELOW = 107; // ್ನ

    private static final CmapLookup CMAP = new CmapLookup()
    {
        private final Map<Integer, Integer> codes = new HashMap<>();

        {
            codes.put(I, 0x093F);
            codes.put(II, 0x0940);
            codes.put(E, 0x0947);
            codes.put(NA, 0x0CA8);
            codes.put(A, (int) 'a');
        }

        @Override
        public int getGlyphId(int codePointAt)
        {
            return codes.entrySet().stream().filter(e -> e.getValue() == codePointAt)
                    .map(Map.Entry::getKey).findFirst().orElse(0);
        }

        @Override
        public List<Integer> getCharCodes(int gid)
        {
            return codes.containsKey(gid) ? Collections.singletonList(codes.get(gid)) : null;
        }
    };

    private static Map<Integer, String> resolve(Object... glyphsAndTexts)
    {
        GlyphClusters clusters = new GlyphClusters();
        for (int i = 0; i < glyphsAndTexts.length; i += 2)
        {
            clusters.add(Arrays.asList((Integer[]) glyphsAndTexts[i]),
                    (String) glyphsAndTexts[i + 1]);
        }
        return clusters.resolve(CMAP);
    }

    private static Integer[] glyphs(Integer... glyphIds)
    {
        return glyphIds;
    }

    @Test
    public void theOnlyGlyphWithoutACharacterStandsForWhatIsLeft()
    {
        Map<Integer, String> text = resolve(glyphs(KSHA, E), "क्षे");
        assertEquals("क्ष", text.get(KSHA));
        assertEquals(1, text.size());
    }

    @Test
    public void glyphsOfCharactersNeedNothing()
    {
        assertTrue(resolve(glyphs(A, A), "aa").isEmpty());
        assertTrue(new GlyphClusters().resolve(CMAP).isEmpty());
    }

    @Test
    public void doesNotDependOnTheOrderOfTheText()
    {
        // स्त्रियाँ स्त्री: in the first word the 3 glyphs are one cluster, in the second each
        // glyph is the only one of its cluster without a character
        Object[] striyan = { glyphs(I_WIDE, HALF_SA, TRA), "स्त्रि" };
        Object[] stri = { glyphs(HALF_SA), "स्", glyphs(TRA, II), "त्री" };
        for (Map<Integer, String> text : Arrays.asList(
                resolve(striyan[0], striyan[1], stri[0], stri[1], stri[2], stri[3]),
                resolve(stri[0], stri[1], stri[2], stri[3], striyan[0], striyan[1])))
        {
            assertEquals("स्", text.get(HALF_SA));
            assertEquals("त्र", text.get(TRA));
            assertEquals("ि", text.get(I_WIDE));
            assertEquals(3, text.size());
        }
    }

    @Test
    public void whatIsKnownOfAGlyphLeavesLessForTheOthers()
    {
        // ಪ್ರಶ್ನೆ and ಕನ್ನಡ: the vowel sign is part of the first glyph, which only shows once
        // the text of the second is known from the other word
        Object[] shne = { glyphs(SHE, NA_BELOW), "ಶ್ನೆ" };
        Object[] nna = { glyphs(NA, NA_BELOW), "ನ್ನ" };
        for (Map<Integer, String> text : Arrays.asList(resolve(shne[0], shne[1], nna[0], nna[1]),
                resolve(nna[0], nna[1], shne[0], shne[1])))
        {
            assertEquals("್ನ", text.get(NA_BELOW));
            assertEquals("ಶೆ", text.get(SHE));
        }
    }

    @Test
    public void textSharedByGlyphsIsSplit()
    {
        // a vowel sign drawn before the consonant, a half form and a conjunct
        Map<Integer, String> text = resolve(glyphs(I_WIDE, HALF_SA, TRA), "स्त्रि");
        assertEquals("ि", text.get(I_WIDE));
        assertEquals("स्", text.get(HALF_SA));
        assertEquals("त्र", text.get(TRA));

        // a conjunct and the ra drawn above it
        text = resolve(glyphs(TTA, REPH), "र्त्त");
        assertEquals("त्त", text.get(TTA));
        assertEquals("र्", text.get(REPH));
    }

    @Test
    public void whatIsCertainReplacesAGuess()
    {
        // the first cluster has a glyph that is not the glyph of one of its characters: nothing
        // certain comes from it
        Object[] guess = { glyphs(A, KSHA), "bc" };
        Object[] certain = { glyphs(KSHA), "c" };
        assertEquals("bc", resolve(guess[0], guess[1]).get(KSHA));
        assertEquals("c", resolve(guess[0], guess[1], certain[0], certain[1]).get(KSHA));
        assertEquals("c", resolve(certain[0], certain[1], guess[0], guess[1]).get(KSHA));
    }

    @Test
    public void split()
    {
        assertEquals(Arrays.asList("कि"), GlyphClusters.split("कि", 1));
        assertEquals(Arrays.asList("ि", "क्ष"), GlyphClusters.split("क्षि", 2));
        assertEquals(Arrays.asList("स्", "त्", "र"), GlyphClusters.split("स्त्र", 3));
        // more glyphs than text
        assertEquals(Arrays.asList("स्", "त्", "र"), GlyphClusters.split("स्त्र", 5));
        // less glyphs than conjuncts: the last one takes what is left
        assertEquals(Arrays.asList("क", "खग"), GlyphClusters.split("कखग", 2));
        assertEquals(Arrays.asList("क्ष", "र्"), GlyphClusters.split("र्क्ष", 2));
        assertTrue(GlyphClusters.split("", 2).isEmpty());
        assertTrue(GlyphClusters.split("क", 0).isEmpty());
    }
}
