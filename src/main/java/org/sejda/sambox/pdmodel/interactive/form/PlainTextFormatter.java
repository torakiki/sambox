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

import org.sejda.sambox.pdmodel.PDPageContentStream;
import org.sejda.sambox.pdmodel.interactive.form.PlainText.Line;
import org.sejda.sambox.pdmodel.interactive.form.PlainText.Paragraph;
import org.sejda.sambox.pdmodel.interactive.form.PlainText.TextAttribute;
import org.sejda.sambox.pdmodel.interactive.form.PlainText.Word;

/**
 * TextFormatter to handle plain text formatting.
 * <p>
 * The text formatter will take a single value or an array of values which are treated as
 * paragraphs.
 */

class PlainTextFormatter
{

    enum TextAlign
    {
        LEFT(0),
        CENTER(1),
        RIGHT(2),
        JUSTIFY(4);

        private final int alignment;

        TextAlign(int alignment)
        {
            this.alignment = alignment;
        }

        int getTextAlign()
        {
            return alignment;
        }

        public static TextAlign valueOf(int alignment)
        {
            for (TextAlign textAlignment : TextAlign.values())
            {
                if (textAlignment.getTextAlign() == alignment)
                {
                    return textAlignment;
                }
            }
            return TextAlign.LEFT;
        }
    }

    /**
     * The scaling factor for font units to PDF units
     */
    private static final int FONTSCALE = 1000;

    private final AppearanceStyle appearanceStyle;
    private final boolean wrapLines;
    private final float width;

    private final PDPageContentStream contents;
    private final PlainText textContent;
    private final TextAlign textAlignment;
    private final FieldTextLayout textLayout;

    private float horizontalOffset;
    private float verticalOffset;

    static class Builder
    {

        // required parameters
        private PDPageContentStream contents;

        // optional parameters
        private AppearanceStyle appearanceStyle;
        private boolean wrapLines = false;
        private float width = 0f;
        private PlainText textContent;
        private TextAlign textAlignment = TextAlign.LEFT;
        private FieldTextLayout textLayout;

        // initial offset from where to start the position of the first line
        private float horizontalOffset = 0f;
        private float verticalOffset = 0f;

        Builder(PDPageContentStream contents)
        {
            this.contents = contents;
        }

        Builder style(AppearanceStyle appearanceStyle)
        {
            this.appearanceStyle = appearanceStyle;
            return this;
        }

        Builder wrapLines(boolean wrapLines)
        {
            this.wrapLines = wrapLines;
            return this;
        }

        Builder width(float width)
        {
            this.width = width;
            return this;
        }

        Builder textAlign(int alignment)
        {
            this.textAlignment = TextAlign.valueOf(alignment);
            return this;
        }

        Builder textAlign(TextAlign alignment)
        {
            this.textAlignment = alignment;
            return this;
        }

        /**
         * @param textLayout what lays out the lines with text written right to left or shaped, null
         *                   to write every line one character after the other
         */
        Builder textLayout(FieldTextLayout textLayout)
        {
            this.textLayout = textLayout;
            return this;
        }

        Builder text(PlainText textContent)
        {
            this.textContent = textContent;
            return this;
        }

        Builder initialOffset(float horizontalOffset, float verticalOffset)
        {
            this.horizontalOffset = horizontalOffset;
            this.verticalOffset = verticalOffset;
            return this;
        }

        PlainTextFormatter build()
        {
            return new PlainTextFormatter(this);
        }
    }

    private PlainTextFormatter(Builder builder)
    {
        appearanceStyle = builder.appearanceStyle;
        wrapLines = builder.wrapLines;
        width = builder.width;
        contents = builder.contents;
        textContent = builder.textContent;
        textAlignment = builder.textAlignment;
        textLayout = builder.textLayout;
        horizontalOffset = builder.horizontalOffset;
        verticalOffset = builder.verticalOffset;
    }

    /**
     * Format the text block.
     *
     * @throws IOException if there is an error writing to the stream.
     */
    public void format() throws IOException
    {
        if (textContent != null && !textContent.getParagraphs().isEmpty())
        {
            contents.saveGraphicsState();
            contents.setFont(appearanceStyle.getFont(), appearanceStyle.getFontSize());

            FieldTextWriter writer = new FieldTextWriter(textLayout, appearanceStyle.getFont());

            boolean isFirstParagraph = true;
            for (Paragraph paragraph : textContent.getParagraphs())
            {
                // the lines of a paragraph written right to left all start on the right
                boolean rightToLeft = writer.isRightToLeft(paragraph.getText());
                if (wrapLines)
                {
                    List<Line> lines = paragraph.getLines(appearanceStyle.getFont(),
                            appearanceStyle.getFontSize(), width, writer::getWidth);
                    processLines(lines, isFirstParagraph, writer, rightToLeft);
                    isFirstParagraph = false;
                }
                else
                {
                    float startOffset = 0f;

                    List<FieldTextLayout.Part> parts = writer.layout(paragraph.getText(),
                            rightToLeft);
                    float lineWidth = writer.getWidth(paragraph.getText(), parts)
                            * appearanceStyle.getFontSize() / FONTSCALE;

                    if (lineWidth < width)
                    {
                        switch (textAlignment)
                        {
                        case CENTER:
                            startOffset = (width - lineWidth) / 2;
                            break;
                        case RIGHT:
                            startOffset = width - lineWidth;
                            break;
                        case JUSTIFY:
                        default:
                            startOffset = 0f;
                        }
                    }

                    contents.newLineAtOffset(horizontalOffset + startOffset, verticalOffset);
                    writer.show(contents, paragraph.getText(), parts,
                            appearanceStyle.getFontSize());
                }
            }

            contents.restoreGraphicsState();
        }
    }

    /**
     * Process lines for output.
     * <p>
     * Process lines for an individual paragraph and generate the commands for the content stream to
     * show the text.
     *
     * @param lines the lines to process.
     * @throws IOException if there is an error writing to the stream.
     */
    private void processLines(List<Line> lines, boolean isFirstParagraph, FieldTextWriter writer,
            boolean rightToLeft) throws IOException
    {
        float wordWidth = 0f;

        float lastPos = 0f;
        float startOffset = 0f;
        float interWordSpacing = 0f;

        for (Line line : lines)
        {
            // a line with text written right to left or shaped is written as a whole: its words
            // are not drawn in the order they are typed
            String laidOutText = textOf(line);
            List<FieldTextLayout.Part> parts = writer.layout(laidOutText, rightToLeft);
            if (parts != null)
            {
                float lineWidth =
                        writer.getWidth(laidOutText, parts) * appearanceStyle.getFontSize()
                                / FONTSCALE;
                switch (textAlignment)
                {
                case CENTER:
                    startOffset = (width - lineWidth) / 2;
                    break;
                case RIGHT:
                    startOffset = width - lineWidth;
                    break;
                default:
                    // justified lines too: the space between words is not stretched
                    startOffset = 0f;
                }
                float offset = -lastPos + startOffset + horizontalOffset;
                if (lines.indexOf(line) == 0 && isFirstParagraph)
                {
                    contents.newLineAtOffset(offset, verticalOffset);
                }
                else
                {
                    verticalOffset = verticalOffset - appearanceStyle.getLeading();
                    contents.newLineAtOffset(offset, -appearanceStyle.getLeading());
                }
                lastPos += offset;
                writer.show(contents, laidOutText, parts, appearanceStyle.getFontSize());
                continue;
            }

            switch (textAlignment)
            {
            case CENTER:
                startOffset = (width - line.getWidth()) / 2;
                break;
            case RIGHT:
                startOffset = width - line.getWidth();
                break;
            case JUSTIFY:
                if (lines.indexOf(line) != lines.size() - 1)
                {
                    interWordSpacing = line.getInterWordSpacing(width);
                }
                break;
            default:
                startOffset = 0f;
            }

            float offset = -lastPos + startOffset + horizontalOffset;

            if (lines.indexOf(line) == 0 && isFirstParagraph)
            {
                contents.newLineAtOffset(offset, verticalOffset);
            }
            else
            {
                // keep the last position
                verticalOffset = verticalOffset - appearanceStyle.getLeading();
                contents.newLineAtOffset(offset, -appearanceStyle.getLeading());
            }
            lastPos += offset;

            List<Word> words = line.getWords();
            int wordIndex = 0;
            for (Word word : words)
            {
                contents.showText(word.getText());
                wordWidth = (Float) word.getAttributes().getIterator()
                        .getAttribute(TextAttribute.WIDTH);
                if (wordIndex != words.size() - 1)
                {
                    contents.newLineAtOffset(wordWidth + interWordSpacing, 0f);
                    lastPos = lastPos + wordWidth + interWordSpacing;
                }
                ++wordIndex;
            }
        }
        horizontalOffset = horizontalOffset - lastPos;
    }

    /**
     * @return the text of the line, without the whitespace it ends with: in a line written right to
     * left that would be drawn at its start
     */
    private static String textOf(Line line)
    {
        StringBuilder text = new StringBuilder();
        for (Word word : line.getWords())
        {
            text.append(word.getText());
        }
        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1)))
        {
            end--;
        }
        return text.substring(0, end);
    }
}
