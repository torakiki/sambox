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

/**
 * A glyph of a {@link ShapedText}: which glyph, where it is drawn and the characters it stands
 * for.
 * <p>
 * Positions are in glyph space (thousandths of the font size), relative to the start of the text.
 * A cluster is a group of characters and the group of glyphs that draws them, which cannot be
 * split further: one character and its glyph for Latin text, a ligature and the characters it
 * replaces, a syllable whose glyphs were reordered. The glyphs of a cluster follow each other and
 * carry the same cluster range.
 */
public final class ShapedGlyph
{
    private final int glyphId;
    private final float x;
    private final float y;
    private final int clusterStart;
    private final int clusterEnd;

    /**
     * @param glyphId      glyph id in the font
     * @param x            horizontal position of the glyph origin
     * @param y            vertical position of the glyph origin, positive is up
     * @param clusterStart index in the text of the first char of the cluster
     * @param clusterEnd   index in the text after the last char of the cluster
     */
    public ShapedGlyph(int glyphId, float x, float y, int clusterStart, int clusterEnd)
    {
        if (glyphId < 0 || glyphId > 0xFFFF)
        {
            throw new IllegalArgumentException("Invalid glyph id: " + glyphId);
        }
        if (clusterStart < 0 || clusterEnd <= clusterStart)
        {
            throw new IllegalArgumentException(
                    "Invalid cluster: " + clusterStart + " to " + clusterEnd);
        }
        this.glyphId = glyphId;
        this.x = x;
        this.y = y;
        this.clusterStart = clusterStart;
        this.clusterEnd = clusterEnd;
    }

    public int getGlyphId()
    {
        return glyphId;
    }

    public float getX()
    {
        return x;
    }

    public float getY()
    {
        return y;
    }

    public int getClusterStart()
    {
        return clusterStart;
    }

    public int getClusterEnd()
    {
        return clusterEnd;
    }

    @Override
    public String toString()
    {
        return glyphId + "@" + x + "," + y + "[" + clusterStart + "-" + clusterEnd + ")";
    }
}
