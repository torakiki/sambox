/*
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
package org.sejda.sambox.pdmodel.interactive.form;

import java.io.IOException;
import java.util.List;

import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;

/**
 * Lays out a line of the text of a form field when its appearance is generated, for the text that
 * cannot be written one character after the other from left to right: text written right to left
 * (arabic, hebrew) and scripts that are shaped (arabic, devanagari etc), see
 * {@link org.sejda.sambox.pdmodel.font.shaping.ComplexScripts}.
 * <p>
 * Without one, set with {@link PDAcroForm#setTextLayout(FieldTextLayout)}, the text of a field is
 * written as it always was: its characters in the order of the text, with the font of the field.
 */
public interface FieldTextLayout
{
    /**
     * @param line        a line of the text of a field, in the order it is typed
     * @param font        the font of the field
     * @param rightToLeft true if the paragraph the line is part of is written right to left: the
     *                    line starts on the right, as an arabic sentence does even where it has a
     *                    number or a latin name in it
     * @return the parts of the line in the order they are drawn, from left to right. Null if the
     * line needs nothing of this, and is written as it is.
     * @throws IOException if the line cannot be written, eg: there is no font for a part of it
     */
    List<Part> layout(String line, PDFont font, boolean rightToLeft) throws IOException;

    /**
     * A part of a line, drawn after the part before it.
     */
    final class Part
    {
        private final String text;
        private final PDFont font;
        private final ShapedText shaped;
        private final float width;

        /**
         * @param text   what is written with {@code showText()} when there are no shaped glyphs
         * @param font   the font the part is written with, which can be another one than the font
         *               of the field
         * @param shaped the glyphs to write with {@code showShapedText()}, null if the text is
         *               written with {@code showText()}
         * @param width  how wide the part is, in thousandths of the font size
         */
        public Part(String text, PDFont font, ShapedText shaped, float width)
        {
            this.text = text;
            this.font = font;
            this.shaped = shaped;
            this.width = width;
        }

        public String getText()
        {
            return text;
        }

        public PDFont getFont()
        {
            return font;
        }

        public ShapedText getShaped()
        {
            return shaped;
        }

        public float getWidth()
        {
            return width;
        }
    }
}
