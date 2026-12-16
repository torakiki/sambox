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
 * These are the scripts written left to right where glyphs are substituted and reordered
 * depending on their neighbours: mapping each character to its glyph gives text that speakers
 * cannot read. Right to left scripts are not listed, they have their own handling (bidi and
 * presentation forms). Thai and Lao are not listed either, their characters map to glyphs one to
 * one and in order.
 */
public final class ComplexScripts
{
    private static final Set<UnicodeScript> SCRIPTS = EnumSet.of(UnicodeScript.DEVANAGARI,
            UnicodeScript.BENGALI, UnicodeScript.GURMUKHI, UnicodeScript.GUJARATI,
            UnicodeScript.ORIYA, UnicodeScript.TAMIL, UnicodeScript.TELUGU, UnicodeScript.KANNADA,
            UnicodeScript.MALAYALAM, UnicodeScript.SINHALA, UnicodeScript.KHMER,
            UnicodeScript.MYANMAR);

    private ComplexScripts()
    {
        // utility
    }

    /**
     * @return true if the code point belongs to a script that needs shaping
     */
    public static boolean requiresShaping(int codePoint)
    {
        // quick exit for Latin, Greek, Cyrillic etc.
        if (codePoint < 0x0900)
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
}
