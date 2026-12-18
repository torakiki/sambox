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
import java.text.Bidi;
import java.util.List;

import org.sejda.sambox.pdmodel.PDPageContentStream;
import org.sejda.sambox.pdmodel.font.PDFont;

/**
 * Measures and writes the lines of text of a field appearance: the way its
 * {@link FieldTextLayout} lays them out if the form has one, otherwise one character after the
 * other with the font of the field.
 */
final class FieldTextWriter
{
    private final FieldTextLayout layout;
    private final PDFont font;

    FieldTextWriter(FieldTextLayout layout, PDFont font)
    {
        this.layout = layout;
        this.font = font;
    }

    /**
     * @return true if text is laid out, see {@link FieldTextLayout}
     */
    boolean hasLayout()
    {
        return layout != null;
    }

    /**
     * @return true if the text is laid out and is a paragraph written right to left: its first
     * letter is one (what browsers do with dir="auto")
     */
    boolean isRightToLeft(String text)
    {
        if (layout == null || text == null || text.isEmpty())
        {
            return false;
        }
        char[] chars = text.toCharArray();
        if (!Bidi.requiresBidi(chars, 0, chars.length))
        {
            return false;
        }
        return !new Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight();
    }

    /**
     * @return the parts the line is written as, null if it is written as it is
     */
    List<FieldTextLayout.Part> layout(String line, boolean rightToLeft) throws IOException
    {
        if (layout == null || line == null || line.isEmpty())
        {
            return null;
        }
        return layout.layout(line, font, rightToLeft);
    }

    /**
     * @return how wide the text is when written, in thousandths of the font size. What it is
     * next to and the direction of its paragraph do not change that.
     */
    float getWidth(String text) throws IOException
    {
        return getWidth(text, layout(text, false));
    }

    float getWidth(String text, List<FieldTextLayout.Part> parts) throws IOException
    {
        if (parts == null)
        {
            return font.getStringWidth(text);
        }
        float width = 0;
        for (FieldTextLayout.Part part : parts)
        {
            width += part.getWidth();
        }
        return width;
    }

    /**
     * Shows a line of text at the current position. The font of the field is the current font
     * before and after.
     */
    void show(PDPageContentStream contents, String line, List<FieldTextLayout.Part> parts,
            float fontSize) throws IOException
    {
        if (parts == null)
        {
            contents.showText(line);
            return;
        }
        PDFont current = font;
        for (FieldTextLayout.Part part : parts)
        {
            if (part.getFont() != current)
            {
                current = part.getFont();
                contents.setFont(current, fontSize);
            }
            if (part.getShaped() != null)
            {
                contents.showShapedText(part.getShaped());
            }
            else
            {
                contents.showText(part.getText());
            }
        }
        if (current != font)
        {
            contents.setFont(font, fontSize);
        }
    }

    /**
     * @return the characters in the order they are drawn from left to right, for text that is
     * written one character per cell (comb fields): the same text unless some of it is written
     * right to left and text is laid out
     */
    String inVisualOrder(String text)
    {
        if (layout == null || text == null || text.isEmpty())
        {
            return text;
        }
        char[] chars = text.toCharArray();
        if (!Bidi.requiresBidi(chars, 0, chars.length))
        {
            return text;
        }
        Bidi bidi = new Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
        int count = bidi.getRunCount();
        byte[] levels = new byte[count];
        Integer[] runs = new Integer[count];
        for (int i = 0; i < count; i++)
        {
            levels[i] = (byte) bidi.getRunLevel(i);
            runs[i] = i;
        }
        Bidi.reorderVisually(levels, 0, runs, 0, count);
        StringBuilder result = new StringBuilder(text.length());
        for (int run : runs)
        {
            StringBuilder part = new StringBuilder(
                    text.substring(bidi.getRunStart(run), bidi.getRunLimit(run)));
            result.append((bidi.getRunLevel(run) & 1) == 0 ? part : part.reverse());
        }
        return result.toString();
    }
}
