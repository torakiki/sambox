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

import java.io.IOException;

import org.sejda.sambox.pdmodel.font.PDType0Font;

/**
 * Turns text into the glyphs of a font and their positions. This is where the rules of a script
 * are applied: conjuncts, vowel signs that are drawn before their consonant, marks that move, the
 * forms arabic letters take when they join. Scripts such as Devanagari and Arabic cannot be
 * written by mapping each character to its glyph, see
 * {@link ComplexScripts}.
 * <p>
 * The result is written with
 * {@link org.sejda.sambox.pdmodel.PDPageContentStream#showShapedText(ShapedText)}.
 * <p>
 * SAMBox does not come with an implementation: shaping needs the OpenType layout tables of the
 * font (GSUB, GPOS) and the rules of each script, which is the job of a text layout engine such
 * as HarfBuzz. Applications bring one, for instance on top of the text layout of the JDK
 * ({@link java.awt.Font#layoutGlyphVector}), which is HarfBuzz.
 */
public interface TextShaper
{
    /**
     * Shapes a run of text written left to right with one font.
     *
     * @param text the text, in logical order
     * @param font a font created to be embedded (PDType0Font.load), whose character codes are
     *             glyph ids
     * @return the glyphs, or null when this shaper cannot shape this text with this font. The
     * caller then decides what to do, for instance showing the text unshaped.
     * @throws IOException if the font cannot be read
     */
    ShapedText shape(String text, PDType0Font font) throws IOException;

    /**
     * Shapes a run of text of one direction with one font. A line that mixes directions (arabic
     * with numbers or latin words) is split into such runs by the caller, which also puts them in
     * the order they are drawn.
     *
     * @param text        the text, in logical order: the order it is typed and read in
     * @param font        a font created to be embedded (PDType0Font.load), whose character codes
     *                    are glyph ids
     * @param rightToLeft true for a run written right to left, eg: an arabic word
     * @return the glyphs, in the order they are drawn from left to right, or null when this shaper
     * cannot shape this text with this font. A shaper that does not implement this method shapes
     * nothing written right to left.
     * @throws IOException if the font cannot be read
     */
    default ShapedText shape(String text, PDType0Font font, boolean rightToLeft) throws IOException
    {
        return rightToLeft ? null : shape(text, font);
    }
}
