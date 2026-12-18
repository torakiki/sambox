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
package org.sejda.sambox.pdmodel.font.shaping;

import java.lang.Character.UnicodeScript;
import java.util.EnumSet;
import java.util.Set;

/**
 * Tells which text has to go through a {@link TextShaper} to be written correctly.
 * <p>
 * These are the scripts where glyphs are substituted and reordered depending on their neighbours:
 * mapping each character to its glyph gives text that speakers cannot read. The Indic scripts,
 * written left to right, and the scripts written right to left whose letters join (Arabic, also
 * used for Persian, Urdu etc, Syriac, N'Ko, Mandaic). Their text is shaped a run of one direction
 * at a time, see {@link #isRightToLeft(CharSequence)}: putting the runs of a line in the order
 * they are drawn (bidi) is the job of the caller.
 * <p>
 * Not listed: Hebrew, whose letters do not change, and Thai and Lao, whose characters map to
 * glyphs one to one and in order. The Arabic presentation forms (U+FB50 to U+FDFF, U+FE70 to
 * U+FEFF) are not text that needs shaping either: each one is a letter already in the form it is
 * drawn in.
 */
public final class ComplexScripts
{
    private static final Set<UnicodeScript> SCRIPTS = EnumSet.of(UnicodeScript.DEVANAGARI,
            UnicodeScript.BENGALI, UnicodeScript.GURMUKHI, UnicodeScript.GUJARATI,
            UnicodeScript.ORIYA, UnicodeScript.TAMIL, UnicodeScript.TELUGU, UnicodeScript.KANNADA,
            UnicodeScript.MALAYALAM, UnicodeScript.SINHALA, UnicodeScript.KHMER,
            UnicodeScript.MYANMAR, UnicodeScript.ARABIC, UnicodeScript.SYRIAC, UnicodeScript.NKO,
            UnicodeScript.MANDAIC);
    // the line that stretches arabic words (kashida): it joins the letters around it, and is
    // shared by several scripts
    private static final int TATWEEL = 0x0640;

    private ComplexScripts()
    {
        // utility
    }

    /**
     * @return true if the code point belongs to a script that needs shaping
     */
    public static boolean requiresShaping(int codePoint)
    {
        // quick exit for Latin, Greek, Cyrillic, Hebrew etc.
        if (codePoint < 0x0600)
        {
            return false;
        }
        if (codePoint == TATWEEL)
        {
            return true;
        }
        if (isArabicPresentationForm(codePoint))
        {
            return false;
        }
        try
        {
            return SCRIPTS.contains(UnicodeScript.of(codePoint));
        }
        catch (IllegalArgumentException e)
        {
            return false;
        }
    }

    /**
     * @return true if the text has at least one character of a script that needs shaping
     */
    public static boolean requiresShaping(CharSequence text)
    {
        if (text == null)
        {
            return false;
        }
        return text.codePoints().anyMatch(ComplexScripts::requiresShaping);
    }

    /**
     * @return true for a letter of the Arabic Presentation Forms A and B blocks: a letter in one
     * of the forms it takes in a word, or a ligature
     */
    public static boolean isArabicPresentationForm(int codePoint)
    {
        return (codePoint >= 0xFB50 && codePoint <= 0xFDFF) || (codePoint >= 0xFE70
                && codePoint <= 0xFEFF);
    }

    /**
     * @return true if the code point is a letter written right to left
     */
    public static boolean isRightToLeft(int codePoint)
    {
        byte directionality = Character.getDirectionality(codePoint);
        return directionality == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                || directionality == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC;
    }

    /**
     * Tells the direction a run of text is shaped in, see
     * {@link TextShaper#shape(String, org.sejda.sambox.pdmodel.font.PDType0Font, boolean)}.
     *
     * @param text a run of text of one direction, eg: a word
     * @return true if its first letter is written right to left. Marks, digits, punctuation and
     * spaces do not have a direction of their own.
     */
    public static boolean isRightToLeft(CharSequence text)
    {
        if (text == null)
        {
            return false;
        }
        for (int codePoint : text.codePoints().toArray())
        {
            if (isRightToLeft(codePoint))
            {
                return true;
            }
            if (Character.getDirectionality(codePoint) == Character.DIRECTIONALITY_LEFT_TO_RIGHT)
            {
                return false;
            }
        }
        return false;
    }
}
