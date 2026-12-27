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

import java.util.Collections;
import java.util.List;

/**
 * Text turned into positioned glyphs by a {@link TextShaper}.
 */
public final class ShapedText
{
    private final String text;
    private final List<ShapedGlyph> glyphs;
    private final float width;

    /**
     * @param text   the text that was shaped
     * @param glyphs its glyphs in the order they are drawn, clusters in the order of the text
     * @param width  the advance of the whole text, in glyph space (thousandths of the font size)
     */
    public ShapedText(String text, List<ShapedGlyph> glyphs, float width)
    {
        int previousStart = -1;
        for (ShapedGlyph glyph : glyphs)
        {
            if (glyph.getClusterEnd() > text.length() || glyph.getClusterStart() < previousStart)
            {
                throw new IllegalArgumentException("Clusters are not in the order of the text");
            }
            previousStart = glyph.getClusterStart();
        }
        this.text = text;
        this.glyphs = Collections.unmodifiableList(glyphs);
        this.width = width;
    }

    public String getText()
    {
        return text;
    }

    public List<ShapedGlyph> getGlyphs()
    {
        return glyphs;
    }

    /**
     * @return the advance of the whole text, in glyph space (thousandths of the font size)
     */
    public float getWidth()
    {
        return width;
    }
}
