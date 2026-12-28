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

import static java.util.Arrays.asList;
import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;
import static org.sejda.commons.util.RequireUtils.requireNotNullArg;
import static org.sejda.io.CountingWritableByteChannel.from;

import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.fontbox.util.BoundingBox;
import org.sejda.sambox.contentstream.operator.Operator;
import org.sejda.sambox.cos.COSBase;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSString;
import org.sejda.sambox.input.ContentStreamParser;
import org.sejda.sambox.output.ContentStreamWriter;
import org.sejda.sambox.pdmodel.PDPageContentStream;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDSimpleFont;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.font.PDType3CharProc;
import org.sejda.sambox.pdmodel.font.PDType3Font;
import org.sejda.sambox.pdmodel.font.PDVectorFont;
import org.sejda.sambox.pdmodel.font.shaping.ComplexScripts;
import org.sejda.sambox.pdmodel.graphics.color.PDColor;
import org.sejda.sambox.pdmodel.interactive.action.PDAction;
import org.sejda.sambox.pdmodel.interactive.action.PDActionJavaScript;
import org.sejda.sambox.pdmodel.interactive.action.PDFormFieldAdditionalActions;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceCharacteristicsDictionary;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceEntry;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.sejda.sambox.pdmodel.interactive.annotation.PDBorderStyleDictionary;
import org.sejda.sambox.util.Matrix;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Create the AcroForms field appearance helper.
 *
 * @author Stephan Gerhard
 * @author Ben Litchfield
 */
public class AppearanceGeneratorHelper
{
    private static final Logger LOG = LoggerFactory.getLogger(AppearanceGeneratorHelper.class);

    private static final Operator BMC = Operator.getOperator("BMC");
    private static final Operator BDC = Operator.getOperator("BDC");
    private static final Operator EMC = Operator.getOperator("EMC");

    private final PDVariableText field;

    private PDDefaultAppearanceString defaultAppearance;
    private String value;

    /**
     * The highlight color
     * <p>
     * The color setting is used by Adobe to display the highlight box for selected entries in a
     * list box.
     * <p>
     * Regardless of other settings in an existing appearance stream Adobe will always use this
     * value.
     */
    private static final float[] HIGHLIGHT_COLOR = { 153 / 255f, 193 / 255f, 215 / 255f };

    /**
     * The scaling factor for font units to PDF units
     */
    private static final int FONTSCALE = 1000;

    /**
     * The default font size used for multiline text
     */
    private static final float DEFAULT_FONT_SIZE = 12;

    /**
     * The default padding applied by Acrobat to the fields bbox.
     */
    private static final float DEFAULT_PADDING = 0.5f;

    /**
     * The font size Acrobat gives the text of a comb field on Auto, as a part of the width of a
     * cell. Read from the appearances it writes: 11.91 in cells of 17.0145, 12.709 in cells of
     * 18.1556.
     */
    private static final float COMB_AUTO_FONT_SIZE_RATIO = 0.7f;

    /**
     * The most cells of a comb field that get the lines between them. The lines are one per cell
     * and MaxLen has no limit of its own, so a field with more cells gets none.
     */
    private static final int MAX_COMB_CELLS_WITH_DIVIDERS = 1000;

    /**
     * Constructs a COSAppearance from the given field.
     *
     * @param field the field which you wish to control the appearance of
     * @throws IOException
     */
    public AppearanceGeneratorHelper(PDVariableText field) throws IOException
    {
        this.field = field;
        validateAndEnsureAcroFormResources();
        try
        {
            this.defaultAppearance = field.getDefaultAppearanceString();
        }
        catch (IOException ex)
        {
            throw new IOException(
                    "Could not process default appearance string '" + field.getDefaultAppearance()
                            + "' for field '" + field.getFullyQualifiedName() + "'", ex);
        }
    }

    /*
     * Adobe Reader/Acrobat are adding resources which are at the field/widget level to the AcroForm level.
     */
    private void validateAndEnsureAcroFormResources()
    {
        // add font resources which might be available at the field
        // level but are not at the AcroForm level to the AcroForm
        // to match Adobe Reader/Acrobat behavior
        PDResources acroFormResources = field.getAcroForm().getDefaultResources();
        if (acroFormResources == null)
        {
            return;
        }

        for (PDAnnotationWidget widget : field.getWidgets())
        {
            PDAppearanceStream normalAppearanceStream = widget.getNormalAppearanceStream();
            if (nonNull(normalAppearanceStream))
            {
                PDResources widgetResources = normalAppearanceStream.getResources();
                if (nonNull(widgetResources))
                {
                    COSDictionary widgetFontDict = widgetResources.getCOSObject()
                            .getDictionaryObject(COSName.FONT, COSDictionary.class);
                    Map<COSName, COSBase> missingFonts = new HashMap<>();
                    for (COSName fontResourceName : widgetResources.getFontNames())
                    {
                        try
                        {
                            if (acroFormResources.getFont(fontResourceName) == null)
                            {
                                LOG.debug("Adding font resource " + fontResourceName
                                        + " from widget to AcroForm");
                                missingFonts.put(fontResourceName,
                                        widgetFontDict.getItem(fontResourceName));
                            }
                        }
                        catch (IOException e)
                        {
                            LOG.warn("Unable to match field level font with AcroForm font");
                        }
                    }

                    COSDictionary acroFormFontDict = acroFormResources.getCOSObject()
                            .getDictionaryObject(COSName.FONT, COSDictionary.class);
                    
                    if(acroFormFontDict == null){
                        acroFormFontDict = new COSDictionary();
                        acroFormResources.getCOSObject().setItem(COSName.FONT, acroFormFontDict);
                    }
                    
                    // add all missing font resources from widget to AcroForm
                    for (COSName key : missingFonts.keySet())
                    {
                        acroFormFontDict.setItem(key, missingFonts.get(key));
                    }
                }
            }
        }
    }

    /**
     * This is the public method for setting the appearance stream.
     *
     * @param apValue the String value which the appearance should represent
     * @throws IOException If there is an error creating the stream.
     */
    public void setAppearanceValue(String apValue) throws IOException
    {
        value = getFormattedValue(apValue);

        value = value.replaceAll("\\u3000", " "); // ideographicspace

        if (field instanceof PDTextField)
        {
            // avoid java.lang.IllegalArgumentException: U+00A0 ('nbspace') is not available in this font XYZ
            // TODO: generic way of handling any character which is not supported by the font?
            value = value.replaceAll("\\u00A0", " "); // non-breaking space
            value = value.replaceAll("\\u202F", " "); // narrow non-breaking space
            value = value.replaceAll("\\u0009", "   "); // tab
        }

        // Treat multiline field values in single lines as single lime values.
        // This is in line with how Adobe Reader behaves when enetring text
        // interactively but NOT how it behaves when the field value has been
        // set programmatically and Reader is forced to generate the appearance
        // using PDAcroForm.setNeedAppearances
        // see PDFBOX-3911
        if (field instanceof PDTextField && !((PDTextField) field).isMultiline())
        {
            value = value.replaceAll(
                    "\\u000D\\u000A|[\\u000A\\u000B\\u000C\\u000D\\u0085\\u2028\\u2029]", " ");
        }

        for (PDAnnotationWidget widget : field.getWidgets())
        {
            if (widget.getCOSObject().containsKey("PMD"))
            {
                LOG.warn("Widget of field {} is a PaperMetaData, no appearance stream created",
                        field.getFullyQualifiedName());
                continue;
            }
            // some fields have the /Da at the widget level if the
            // widgets differ in layout.
            PDDefaultAppearanceString acroFormAppearance = defaultAppearance;

            if (widget.getCOSObject().getDictionaryObject(COSName.DA) != null)
            {
                defaultAppearance = getWidgetDefaultAppearanceString(widget);
            }

            PDRectangle rect = widget.getRectangle();
            if (rect == null)
            {
                widget.getCOSObject().removeItem(COSName.AP);
                LOG.warn("widget of field {} has no rectangle, no appearance stream created",
                        field.getFullyQualifiedName());
                continue;
            }

            PDAppearanceDictionary appearanceDict = widget.getAppearance();
            if (appearanceDict == null)
            {
                appearanceDict = new PDAppearanceDictionary();
                widget.setAppearance(appearanceDict);
            }

            PDAppearanceEntry appearance = appearanceDict.getNormalAppearance();
            // TODO support appearances other than "normal"

            PDAppearanceStream appearanceStream;
            if (isValidAppearanceStream(appearance))
            {
                appearanceStream = appearance.getAppearanceStream();
            }
            else
            {
                appearanceStream = prepareNormalAppearanceStream(widget);
                appearanceDict.setNormalAppearance(appearanceStream);
                // TODO support appearances other than "normal"
            }
            PDAppearanceCharacteristicsDictionary appearanceCharacteristics = widget.getAppearanceCharacteristics();

            /*
             * Adobe Acrobat always recreates the complete appearance stream if there is an
             * appearance characteristics entry (the widget dictionaries MK entry). In
             * addition if there is no content yet also create the appearance stream from
             * the entries.
             *
             */
            if (appearanceCharacteristics != null
                    || appearanceStream.getContentStream().getLength() == 0)
            {
                initializeAppearanceContent(widget, appearanceCharacteristics, appearanceStream);
            }

            setAppearanceContent(widget, appearanceStream);

            // restore the field level appearance
            defaultAppearance = acroFormAppearance;
        }
    }

    private String getFormattedValue(String apValue)
    {
        // format the field value for the appearance if there is scripting support and
        // the field
        // has a format event
        PDFormFieldAdditionalActions actions = field.getActions();
        if (actions == null)
        {
            return apValue;
        }
        PDAction actionF = actions.getF();
        if (actionF != null)
        {
            if (field.getAcroForm().getScriptingHandler() != null)
            {
                ScriptingHandler scriptingHandler = field.getAcroForm().getScriptingHandler();
                return scriptingHandler.format((PDActionJavaScript) actionF, apValue);
            }
            LOG.info(
                    "Field contains a formatting action but no ScriptingHandler has been supplied - formatted value might be incorrect");
        }
        return apValue;
    }

    private static boolean isValidAppearanceStream(PDAppearanceEntry appearance)
    {
        if (isNull(appearance) || !appearance.isStream())
        {
            return false;
        }
        PDRectangle bbox = appearance.getAppearanceStream().getBBox();
        if (bbox == null)
        {
            return false;
        }
        return Math.abs(bbox.getWidth()) > 0 && Math.abs(bbox.getHeight()) > 0;
    }

    private PDAppearanceStream prepareNormalAppearanceStream(PDAnnotationWidget widget)
    {
        PDAppearanceStream appearanceStream = new PDAppearanceStream();

        // Calculate the entries for the bounding box and the transformation matrix
        // settings for the appearance stream
        int rotation = resolveRotation(widget);
        PDRectangle rect = widget.getRectangle();
        Matrix matrix = Matrix.getRotateInstance(Math.toRadians(rotation), 0, 0);
        Point2D.Float point2D = matrix.transformPoint(rect.getWidth(), rect.getHeight());

        PDRectangle bbox = new PDRectangle(Math.abs((float) point2D.getX()),
                Math.abs((float) point2D.getY()));
        appearanceStream.setBBox(bbox);

        AffineTransform at = calculateMatrix(bbox, rotation);
        if (!at.isIdentity())
        {
            appearanceStream.setMatrix(at);
        }
        appearanceStream.setFormType(1);
        appearanceStream.setResources(new PDResources());
        return appearanceStream;
    }

    private PDDefaultAppearanceString getWidgetDefaultAppearanceString(PDAnnotationWidget widget)
            throws IOException
    {
        COSString da = DefaultAppearanceHelper.getDefaultAppearance(
                widget.getCOSObject().getDictionaryObject(COSName.DA));
        PDResources dr = field.getAcroForm().getDefaultResources();
        try
        {
            return new PDDefaultAppearanceString(da, dr);
        }
        catch (IOException ex)
        {
            LOG.warn(
                    "Failed to process default appearance string for widget {}, will use fallback default appearance",
                    widget);
            return new PDDefaultAppearanceString();
        }
    }

    private int resolveRotation(PDAnnotationWidget widget)
    {
        PDAppearanceCharacteristicsDictionary characteristicsDictionary = widget.getAppearanceCharacteristics();
        if (characteristicsDictionary != null)
        {
            // 0 is the default value if the R key doesn't exist
            return characteristicsDictionary.getRotation();
        }
        return 0;
    }

    /**
     * Initialize the content of the appearance stream.
     * <p>
     * Get settings like border style, border width and colors to be used to draw a rectangle and
     * background color around the widget
     *
     * @param widget           the field widget
     * @param appearanceStream the appearance stream to be used
     * @throws IOException in case we can't write to the appearance stream
     */
    private void initializeAppearanceContent(PDAnnotationWidget widget,
            PDAppearanceCharacteristicsDictionary appearanceCharacteristics,
            PDAppearanceStream appearanceStream) throws IOException
    {
        try (PDPageContentStream contents = new PDPageContentStream(
                field.getAcroForm().getDocument(), appearanceStream))
        {
            // TODO: support more entries like patterns, etc.
            if (appearanceCharacteristics != null)
            {
                PDColor backgroundColour = appearanceCharacteristics.getBackground();
                if (backgroundColour != null)
                {
                    contents.setNonStrokingColor(backgroundColour);
                    PDRectangle bbox = resolveBoundingBox(widget, appearanceStream);
                    contents.addRect(bbox.getLowerLeftX(), bbox.getLowerLeftY(), bbox.getWidth(),
                            bbox.getHeight());
                    contents.fill();
                }

                float lineWidth = 0f;
                PDColor borderColour = appearanceCharacteristics.getBorderColour();
                if (borderColour != null)
                {
                    contents.setStrokingColor(borderColour);
                    lineWidth = 1f;
                }
                PDBorderStyleDictionary borderStyle = widget.getBorderStyle();
                if (borderStyle != null && borderStyle.getWidth() > 0)
                {
                    lineWidth = borderStyle.getWidth();
                }

                if (lineWidth > 0 && borderColour != null)
                {
                    if (lineWidth != 1)
                    {
                        contents.setLineWidth(lineWidth);
                    }
                    PDRectangle bbox = resolveBoundingBox(widget, appearanceStream);
                    PDRectangle clipRect = applyPadding(bbox,
                            Math.max(DEFAULT_PADDING, lineWidth / 2));
                    contents.addRect(clipRect.getLowerLeftX(), clipRect.getLowerLeftY(),
                            clipRect.getWidth(), clipRect.getHeight());
                    contents.closeAndStroke();
                    if (shallComb())
                    {
                        insertCombDividers(contents, bbox, clipRect);
                    }
                }
            }
        }
    }

    /**
     * Draws the lines between the cells of a comb field. Acrobat draws them, in the colour and the
     * width of the border, for every comb field that has a border: without them a field that is
     * filled in loses the cells it had, next to fields that still show theirs. A field with more
     * than {@link #MAX_COMB_CELLS_WITH_DIVIDERS} cells gets none.
     *
     * @param contents the content stream of the appearance, with the border colour and width set
     * @param bbox     the bbox of the appearance, which the cells divide
     * @param border   the rectangle the border is drawn on
     */
    private void insertCombDividers(PDPageContentStream contents, PDRectangle bbox,
            PDRectangle border) throws IOException
    {
        int maxLen = ((PDTextField) field).getMaxLen();
        if (maxLen < 2 || maxLen > MAX_COMB_CELLS_WITH_DIVIDERS)
        {
            return;
        }
        // the cells the characters are written in, see insertGeneratedCombAppearance
        float combWidth = bbox.getWidth() / maxLen;
        for (int i = 1; i < maxLen; i++)
        {
            float x = bbox.getLowerLeftX() + i * combWidth;
            contents.moveTo(x, border.getLowerLeftY());
            contents.lineTo(x, border.getUpperRightY());
        }
        contents.stroke();
    }

    /**
     * Parses an appearance stream into tokens.
     */
    private List<Object> tokenize(PDAppearanceStream appearanceStream) throws IOException
    {
        return new ContentStreamParser(appearanceStream).tokens();
    }

    /**
     * Constructs and sets new contents for given appearance stream.
     */
    private void setAppearanceContent(PDAnnotationWidget widget,
            PDAppearanceStream appearanceStream) throws IOException
    {
        // first copy any needed resources from the document’s DR dictionary into
        // the stream’s Resources dictionary
        defaultAppearance.copyNeededResourcesTo(appearanceStream);

        // IMPORTANT: tokenize before opening stream for writing
        // as .createUnfilteredStream() wipes all unsaved changes done to the stream in current session,
        // for example by initializeAppearanceContent(), so we end up without borders for the widget
        List<Object> tokens = tokenize(appearanceStream);

        // then replace the existing contents of the appearance stream from /Tx BMC
        // to the matching EMC
        try (ContentStreamWriter writer = new ContentStreamWriter(
                from(appearanceStream.getCOSObject().createUnfilteredStream())))
        {

            int bmcIndex = tokens.indexOf(BMC);
            if (bmcIndex == -1)
            {
                // append to existing stream
                writer.writeTokens(tokens);
                writer.writeTokens(asList(COSName.TX, BMC));
            }
            else
            {
                // prepend content before BMC
                writer.writeTokens(tokens.subList(0, bmcIndex + 1));
            }

            // insert field contents
            insertGeneratedAppearance(widget, appearanceStream, writer);

            int emcIndex =
                    bmcIndex == -1 ? tokens.indexOf(EMC) : matchingEmcIndex(tokens, bmcIndex);
            if (emcIndex == -1)
            {
                // append EMC
                writer.writeTokens(EMC);
            }
            else
            {
                // append contents after EMC
                writer.writeTokens(tokens.subList(emcIndex, tokens.size()));
            }
        }
    }

    /**
     * @return where the marked content that starts at bmcIndex ends, -1 if it does not. Not the
     * first EMC after it: the text of a field can have marked content of its own (/ActualText
     * around shaped text), and what follows the first of these would be kept as if it was not part
     * of the text being replaced.
     */
    private static int matchingEmcIndex(List<Object> tokens, int bmcIndex)
    {
        int depth = 0;
        for (int i = bmcIndex; i < tokens.size(); i++)
        {
            Object token = tokens.get(i);
            if (BMC.equals(token) || BDC.equals(token))
            {
                depth++;
            }
            else if (EMC.equals(token))
            {
                depth--;
                if (depth == 0)
                {
                    return i;
                }
            }
        }
        return -1;
    }

    private FieldTextWriter textWriter(PDFont font)
    {
        return new FieldTextWriter(field.getAcroForm().getTextLayout(), font);
    }

    /**
     * Generate and insert text content and clipping around it.
     */
    private void insertGeneratedAppearance(PDAnnotationWidget widget,
            PDAppearanceStream appearanceStream, ContentStreamWriter writer) throws IOException
    {
        PDPageContentStream contents = new PDPageContentStream(field.getAcroForm().getDocument(),
                appearanceStream, writer);

        PDRectangle bbox = resolveBoundingBox(widget, appearanceStream);

        // Acrobat calculates the left and right padding dependent on the offset of the border edge
        // This calculation works for forms having been generated by Acrobat.
        // The minimum distance is always 1f even if there is no rectangle being drawn around.
        float borderWidth = 0;
        if (widget.getBorderStyle() != null)
        {
            borderWidth = widget.getBorderStyle().getWidth();
        }
        float padding = Math.max(1f, borderWidth);
        PDRectangle clipRect = applyPadding(bbox, padding);
        PDRectangle contentRect = applyPadding(clipRect, padding);

        contents.saveGraphicsState();

        // Acrobat always adds a clipping path
        contents.addRect(clipRect.getLowerLeftX(), clipRect.getLowerLeftY(), clipRect.getWidth(),
                clipRect.getHeight());
        contents.clip();

        // get the font
        // field's defined appearance font has priority
        // callers might have determined that the default font does not support rendering the field's value
        // so the font was substituted to another one, which has better unicode support
        // see PDVariableText.setAppearanceOverrideFont()
        PDFont font = ofNullable(field.getAppearanceFont()).or(
                () -> ofNullable(defaultAppearance.getFont())).orElse(PDType1Font.HELVETICA());

        requireNotNullArg(font, "font is null, check whether /DA entry is incomplete or incorrect");
        var fontName = font.getName();
        if (fontName != null && fontName.contains("+"))
        {
            LOG.warn("Font '" + defaultAppearance.getFontName().getName() + "' of field '"
                    + field.getFullyQualifiedName() + "' contains subsetted font '" + fontName
                    + "'");
            LOG.warn("This may bring trouble with PDField.setValue(), PDAcroForm.flatten() or "
                    + "PDAcroForm.refreshAppearances()");
            LOG.warn("You should replace this font with a non-subsetted font:");
            LOG.warn("PDFont font = PDType0Font.load(doc, new FileInputStream(fontfile), false);");
            LOG.warn("acroForm.getDefaultResources().put(COSName.getPDFName(\""
                    + defaultAppearance.getFontName().getName() + "\", font);");
        }

        float fontSize = defaultAppearance.getFontSize();

        // calculate the fontSize (because 0 = autosize)
        boolean recalculateFontSize = fontSize == 0;

        // always re-calculate the fontSize for text fields
        // because sometimes the field value changes to a longer string, which won't fit the field anymore when drawn
        // using the previous font size
        if (field instanceof PDTextField && !((PDTextField) field).isMultiline())
        {
            recalculateFontSize = true;
        }

        if (recalculateFontSize)
        {
            float newFontSize = calculateFontSize(font, contentRect);
            if (fontSize == 0 && shallComb() && !isRightToLeftOrShaped(value))
            {
                // Auto in a comb field: the size Acrobat gives it, which leaves room around
                // each character. As large as its cell allows, a character touches the lines
                // between the cells.
                // Not for text written right to left or shaped (arabic etc), which keeps the
                // size at which its widest character fits its cell: the rule that was made
                // for it, see calculateFontSize.
                // Not for a size that was set either: that one is only made smaller when a
                // character does not fit its cell.
                int maxLen = ((PDTextField) field).getMaxLen();
                if (maxLen > 0)
                {
                    newFontSize = Math.min(newFontSize,
                            COMB_AUTO_FONT_SIZE_RATIO * bbox.getWidth() / maxLen);
                }
            }
            // avoid increasing the font size, if one was already specified
            // newFontSize can be infinite when contentRect width/height or string width are 0
            if (Float.isFinite(newFontSize) && (newFontSize < fontSize || fontSize == 0))
            {
                fontSize = newFontSize;
            }
        }

        // for a listbox generate the highlight rectangle for the selected
        // options
        if (field instanceof PDListBox)
        {
            insertGeneratedListboxSelectionHighlight(contents, appearanceStream, font, fontSize);
        }

        // start the text output
        contents.beginText();

        // write the /DA string
        defaultAppearance.writeTo(contents, fontSize);
        // calculate the y-position of the baseline
        float y;

        // calculate font metrics at font size
        float fontScaleY = fontSize / FONTSCALE;
        float fontBoundingBoxAtSize = font.getBoundingBox().getHeight() * fontScaleY;
        float fontCapAtSize;
        float fontDescentAtSize;

        if (font.getFontDescriptor() != null)
        {
            fontCapAtSize = font.getFontDescriptor().getCapHeight() * fontScaleY;
            fontDescentAtSize = font.getFontDescriptor().getDescent() * fontScaleY;
        }
        else
        {
            float fontCapHeight = resolveCapHeight(font);
            float fontDescent = resolveDescent(font);
            LOG.debug("missing font descriptor - resolved Cap/Descent to " + fontCapHeight + "/"
                    + fontDescent);
            fontCapAtSize = fontCapHeight * fontScaleY;
            fontDescentAtSize = fontDescent * fontScaleY;
        }

        if (field instanceof PDTextField && ((PDTextField) field).isMultiline())
        {
            y = contentRect.getUpperRightY() - calculateLineHeight(font, fontScaleY);
        }
        else
        {
            // Adobe shows the text 'shifted up' in case the caps don't fit into the clipping area
            if (fontCapAtSize > clipRect.getHeight())
            {
                y = clipRect.getLowerLeftY() + -fontDescentAtSize;
            }
            else
            {
                // calculate the position based on the content rectangle
                y = clipRect.getLowerLeftY() + (clipRect.getHeight() - fontCapAtSize) / 2;

                // shift up slightly, so it does not cover any form field line underneath
                y += 1;

                // check to ensure that ascents and descents fit
                if (y - clipRect.getLowerLeftY() < -fontDescentAtSize)
                {

                    float fontDescentBased = -fontDescentAtSize + contentRect.getLowerLeftY();
                    float fontCapBased =
                            contentRect.getHeight() - contentRect.getLowerLeftY() - fontCapAtSize;

                    y = Math.min(fontDescentBased, Math.max(y, fontCapBased));
                }
            }
        }

        // show the text
        float x = contentRect.getLowerLeftX();

        // special handling for comb boxes as these are like table cells with individual
        // chars
        if (shallComb())
        {
            insertGeneratedCombAppearance(contents, bbox, font, fontSize);
        }
        else if (field instanceof PDListBox)
        {
            insertGeneratedListboxAppearance(contents, appearanceStream, contentRect, font,
                    fontSize);
        }
        else
        {
            PlainText textContent = new PlainText(normalizeWhitespace(value));
            AppearanceStyle appearanceStyle = new AppearanceStyle();
            appearanceStyle.setFont(font);
            appearanceStyle.setFontSize(fontSize);

            // Adobe Acrobat uses the font's bounding box for the leading between the lines
            appearanceStyle.setLeading(calculateLineHeight(font, fontScaleY));

            PlainTextFormatter formatter = new PlainTextFormatter.Builder(contents).style(
                            appearanceStyle).text(textContent).width(contentRect.getWidth())
                    .wrapLines(isMultiLine()).initialOffset(x, y).textAlign(getTextAlign(widget))
                    .textLayout(field.getAcroForm().getTextLayout())
                    .build();
            formatter.format();
        }

        contents.endTextIfRequired();
        contents.restoreGraphicsState();
    }

    /**
     * PDFBox handles a widget with a joined in field dictionary and without an individual name as a
     * widget only. As a result - as a widget can't have a quadding /Q entry we need to do a low
     * level access to the dictionary and otherwise get the quadding from the field.
     */
    private int getTextAlign(PDAnnotationWidget widget)
    {
        // Use quadding value from joined field/widget if set, else use from field.
        return widget.getCOSObject().getInt(COSName.Q, field.getQ());
    }

    private AffineTransform calculateMatrix(PDRectangle bbox, int rotation)
    {
        if (rotation == 0)
        {
            return new AffineTransform();
        }
        float tx = 0, ty = 0;
        switch (rotation)
        {
        case 90:
            tx = bbox.getUpperRightY();
            break;
        case 180:
            tx = bbox.getUpperRightY();
            ty = bbox.getUpperRightX();
            break;
        case 270:
            ty = bbox.getUpperRightX();
            break;
        default:
            break;
        }
        Matrix matrix = Matrix.getRotateInstance(Math.toRadians(rotation), tx, ty);
        return matrix.createAffineTransform();

    }

    private boolean isMultiLine()
    {
        return field instanceof PDTextField && ((PDTextField) field).isMultiline();
    }

    /**
     * Determine if the appearance shall provide a comb output.
     *
     * <p>
     * May be set only if the MaxLen entry is present in the text field dictionary and if the
     * Multiline, Password, and FileSelect flags are clear. If set, the field shall be automatically
     * divided into as many equally spaced positions, or combs, as the value of MaxLen, and the text
     * is laid out into those combs.
     * </p>
     * <p>
     * A MaxLen that is not positive gives no positions to lay the text into: the text is then
     * written as the text of a field that is not comb.
     * </p>
     *
     * @return the comb state
     */
    private boolean shallComb()
    {
        return field instanceof PDTextField && ((PDTextField) field).isComb()
                && ((PDTextField) field).getMaxLen() > 0 &&
                !((PDTextField) field).isMultiline() &&
                !((PDTextField) field).isPassword() &&
                !((PDTextField) field).isFileSelect();
    }

    /**
     * Generate the appearance for comb fields.
     *
     * @param contents the content stream to write to
     * @param bbox     the bbox used
     * @param font     the font to be used
     * @param fontSize the font size to be used
     * @throws IOException
     */
    private void insertGeneratedCombAppearance(PDPageContentStream contents, PDRectangle bbox,
            PDFont font, float fontSize) throws IOException
    {

        int maxLen = ((PDTextField) field).getMaxLen();
        int quadding = field.getQ();
        int numChars = Math.min(value.length(), maxLen);
        // one character per cell, the ones written right to left in the cells they are read from
        String combValue = textWriter(font).inVisualOrder(value.substring(0, numChars));

        PDRectangle paddingEdge = applyPadding(bbox, 1);

        float combWidth = bbox.getWidth() / maxLen;
        float ascentAtFontSize = font.getFontDescriptor().getAscent() / FONTSCALE * fontSize;
        float baselineOffset =
                paddingEdge.getLowerLeftY() + (bbox.getHeight() - ascentAtFontSize) / 2;
        // not so low that what hangs below the baseline is cut off
        float descentAtFontSize =
                Math.abs(font.getFontDescriptor().getDescent()) / FONTSCALE * fontSize;
        baselineOffset = Math.max(baselineOffset, paddingEdge.getLowerLeftY() + descentAtFontSize);

        float prevCharWidth = 0f;

        float xOffset = combWidth / 2;

        contents.saveGraphicsState();
        contents.setFont(font, fontSize);

        // add to initial offset if right aligned or centered
        if (quadding == 2)
        {
            xOffset = xOffset + (maxLen - numChars) * combWidth;
        }
        else if (quadding == 1)
        {
            xOffset = xOffset + (maxLen - numChars) / 2 * combWidth;
        }

        for (int i = 0; i < numChars; i++)
        {
            String combString = combValue.substring(i, i + 1);
            // the whole width: with half of it a character started a quarter of its width right of
            // where it is centered, and a wide one reached into the next cell, or out of the field
            float currCharWidth = font.getStringWidth(combString) / FONTSCALE * fontSize;

            xOffset = xOffset + prevCharWidth / 2 - currCharWidth / 2;

            contents.newLineAtOffset(xOffset, baselineOffset);
            contents.showText(combString);

            baselineOffset = 0;
            prevCharWidth = currCharWidth;
            xOffset = combWidth;
        }

        contents.restoreGraphicsState();
    }

    private void insertGeneratedListboxSelectionHighlight(PDPageContentStream contents,
            PDAppearanceStream appearanceStream, PDFont font, float fontSize) throws IOException
    {
        PDListBox listBox = (PDListBox) field;
        List<Integer> indexEntries = listBox.getSelectedOptionsIndex();
        List<String> values = listBox.getValue();
        List<String> options = listBox.getOptionsExportValues();

        if (!values.isEmpty() && !options.isEmpty() && indexEntries.isEmpty())
        {
            // create indexEntries from options
            indexEntries = new ArrayList<>(values.size());
            for (String v : values)
            {
                indexEntries.add(options.indexOf(v));
            }
        }

        // The first entry which shall be presented might be adjusted by the optional TI key
        // If this entry is present, the first entry to be displayed is the keys value,
        // otherwise display starts with the first entry in Opt.
        int topIndex = listBox.getTopIndex();

        float highlightBoxHeight = font.getBoundingBox().getHeight() * fontSize / FONTSCALE;

        // the padding area
        PDRectangle paddingEdge = applyPadding(appearanceStream.getBBox(), 1);

        for (int selectedIndex : indexEntries)
        {
            contents.setNonStrokingColor(HIGHLIGHT_COLOR[0], HIGHLIGHT_COLOR[1],
                    HIGHLIGHT_COLOR[2]);

            contents.addRect(paddingEdge.getLowerLeftX(),
                    paddingEdge.getUpperRightY() - highlightBoxHeight * (selectedIndex - topIndex
                            + 1) + 2, paddingEdge.getWidth(), highlightBoxHeight);
            contents.fill();
        }
        contents.setNonStrokingColor(0f);
    }

    private void insertGeneratedListboxAppearance(PDPageContentStream contents,
            PDAppearanceStream appearanceStream, PDRectangle contentRect, PDFont font,
            float fontSize) throws IOException
    {
        contents.setNonStrokingColor(0f);

        int q = field.getQ();
        if (q == PDVariableText.QUADDING_CENTERED || q == PDVariableText.QUADDING_RIGHT)
        {
            float fieldWidth = appearanceStream.getBBox().getWidth();
            float stringWidth = (font.getStringWidth(value) / FONTSCALE) * fontSize;
            float adjustAmount = fieldWidth - stringWidth - 4;

            if (q == PDVariableText.QUADDING_CENTERED)
            {
                adjustAmount = adjustAmount / 2.0f;
            }

            contents.newLineAtOffset(adjustAmount, 0);
        }
        else if (q != PDVariableText.QUADDING_LEFT)
        {
            throw new IOException("Error: Unknown justification value:" + q);
        }

        List<String> options = ((PDListBox) field).getOptionsDisplayValues();
        int numOptions = options.size();

        float yTextPos = contentRect.getUpperRightY();

        int topIndex = ((PDListBox) field).getTopIndex();
        float ascent = font.getFontDescriptor().getAscent();
        float height = font.getBoundingBox().getHeight();

        for (int i = topIndex; i < numOptions; i++)
        {

            if (i == topIndex)
            {
                yTextPos = yTextPos - ascent / FONTSCALE * fontSize;
            }
            else
            {
                yTextPos = yTextPos - height / FONTSCALE * fontSize;
                contents.beginText();
            }

            contents.newLineAtOffset(contentRect.getLowerLeftX(), yTextPos);
            contents.setFont(font, fontSize);
            String option = replaceTabChars(options.get(i));
            FieldTextWriter writer = textWriter(font);
            writer.show(contents, option, writer.layout(option, writer.isRightToLeft(option)),
                    fontSize);

            if (i != (numOptions - 1))
            {
                contents.endText();
            }
        }
    }

    private String replaceTabChars(String input)
    {
        // avoid java.lang.IllegalArgumentException: U+0009 ('controlHT') is not available in this font XYZ
        return input.replace("\t", "    ");
    }

    private float calculateLineHeight(PDFont font, float fontScaleY) throws IOException
    {
        float fontBoundingBoxAtSize = font.getBoundingBox().getHeight() * fontScaleY;
        float fontCapAtSize = 0;
        float fontDescentAtSize = 0;

        if (font.getFontDescriptor() != null)
        {
            fontCapAtSize = font.getFontDescriptor().getCapHeight() * fontScaleY;
            fontDescentAtSize = font.getFontDescriptor().getDescent() * fontScaleY;
        }
        else
        {
            float fontCapHeight = resolveCapHeight(font);
            float fontDescent = resolveDescent(font);
            LOG.debug("missing font descriptor - resolved Cap/Descent to " + fontCapHeight + "/"
                    + fontDescent);
            fontCapAtSize = fontCapHeight * fontScaleY;
            fontDescentAtSize = fontDescent * fontScaleY;
        }

        float lineHeight = fontCapAtSize - fontDescentAtSize;
        if (lineHeight < 0)
        {
            lineHeight = fontBoundingBoxAtSize;
        }

        return lineHeight;
    }

    /**
     * My "not so great" method for calculating the fontsize. It does not work superb, but it
     * handles ok.
     *
     * @return the calculated font-size
     * @throws IOException If there is an error getting the font information.
     */
    float calculateFontSize(PDFont font, PDRectangle contentRect) throws IOException
    {
        float yScalingFactor = FONTSCALE * font.getFontMatrix().getScaleY();
        float xScalingFactor = FONTSCALE * font.getFontMatrix().getScaleX();

        if (isMultiLine())
        {
            // Acrobat defaults to 12 for multiline text with size 0
            // PDFBOX decided to just return that and finish with it
            // return DEFAULT_FONT_SIZE;

            // SAMBOX specifics below
            // We calculate a font size that fits at least 5 lines
            // We detect faux multiline fields (text fields flagged as multiline which have a small height to just fit
            // one line)

            float lineHeight = calculateLineHeight(font, font.getFontMatrix().getScaleY());
            float scaledContentHeight = contentRect.getHeight() * yScalingFactor;

            boolean looksLikeFauxMultiline =
                    calculateLineHeight(font, DEFAULT_FONT_SIZE / FONTSCALE) > scaledContentHeight;
            int userTypedLinesCount = new PlainText(value).getParagraphs().size();
            boolean userTypedMultipleLines = userTypedLinesCount > 1;

            if (looksLikeFauxMultiline && !userTypedMultipleLines)
            {
                // faux multiline detected
                // because 1 line written with the default font size would not fit the height
                // just continue to the non multiline part of the algorithm

                LOG.warn("Faux multiline field found: {}", field.getFullyQualifiedName());
            }
            else
            {
                // calculate a font size which fits at least x lines
                int minimumLinesToFitInAMultilineField = Math.max(2, userTypedLinesCount);
                float fontSize =
                        scaledContentHeight / (minimumLinesToFitInAMultilineField * lineHeight);
                // don't return a font size larger than the default
                return Math.min(fontSize, DEFAULT_FONT_SIZE);
            }
        }

        // fit width
        // as wide as it is written, which is not the sum of its characters for text that is shaped
        float width = textWriter(font).getWidth(normalizeWhitespace(stripNonPrintableChars(value)))
                * font.getFontMatrix().getScaleX();
        float widthBasedFontSize = contentRect.getWidth() / width * xScalingFactor;
        if (shallComb())
        {
            // one character per cell: the widest one has to fit in its cell. The width of the
            // text as a whole says nothing here: it leaves the cells of a short value too large
            // a size, and so does text that joins its letters, which is narrower than its
            // letters written apart.
            // On Auto, text written left to right is made smaller than this, see
            // COMB_AUTO_FONT_SIZE_RATIO
            float widest = widestCombCharacter(font) * font.getFontMatrix().getScaleX();
            int maxLen = ((PDTextField) field).getMaxLen();
            if (widest > 0 && maxLen > 0)
            {
                widthBasedFontSize = contentRect.getWidth() / maxLen / widest * xScalingFactor;
            }
        }

        // fit height
        float height = calculateLineHeight(font, font.getFontMatrix().getScaleY());

        float heightBasedFontSize = contentRect.getHeight() / height * yScalingFactor;

        return Math.min(heightBasedFontSize, widthBasedFontSize);
    }

    /**
     * @return true if some of the text is written right to left or in a script that is shaped
     * (arabic, hebrew, devanagari etc): the text a {@link FieldTextLayout} is for
     */
    private static boolean isRightToLeftOrShaped(String text)
    {
        return text != null && text.codePoints().anyMatch(
                c -> ComplexScripts.requiresShaping(c) || ComplexScripts.isRightToLeft(c));
    }

    /**
     * @return the width of the widest of the characters written in the cells of a comb field
     */
    private float widestCombCharacter(PDFont font) throws IOException
    {
        int numChars = Math.min(value.length(), ((PDTextField) field).getMaxLen());
        String combValue = textWriter(font).inVisualOrder(value.substring(0, numChars));
        float widest = 0;
        for (int i = 0; i < combValue.length(); i++)
        {
            widest = Math.max(widest, font.getStringWidth(combValue.substring(i, i + 1)));
        }
        return widest;
    }

    private String stripNonPrintableChars(String s)
    {
        // TODO: add more non printable chars
        return s.replaceAll("\\u000D", "") // carriage return \r
                .replaceAll("\\n", "") // newlines \n
                ;
    }

    private String normalizeWhitespace(String s)
    {
        if (s == null)
            return null;
        return s.replaceAll("\\p{Zs}", " ");
    }

    /*
     * Resolve the cap height.
     *
     * This is a very basic implementation using the height of "H" as reference.
     */
    private float resolveCapHeight(PDFont font) throws IOException
    {
        return resolveGlyphHeight(font, "H".codePointAt(0));
    }

    /*
     * Resolve the descent.
     *
     * This is a very basic implementation using the height of "y" - "a" as reference.
     */
    private float resolveDescent(PDFont font) throws IOException
    {
        return resolveGlyphHeight(font, "y".codePointAt(0)) - resolveGlyphHeight(font,
                "a".codePointAt(0));
    }

    // this calculates the real (except for type 3 fonts) individual glyph bounds
    private float resolveGlyphHeight(PDFont font, int code) throws IOException
    {
        GeneralPath path = null;
        if (font instanceof PDType3Font t3Font)
        {
            // It is difficult to calculate the real individual glyph bounds for type 3
            // fonts
            // because these are not vector fonts, the content stream could contain almost
            // anything
            // that is found in page content streams.
            PDType3CharProc charProc = t3Font.getCharProc(code);
            if (charProc != null)
            {
                BoundingBox fontBBox = t3Font.getBoundingBox();
                PDRectangle glyphBBox = charProc.getGlyphBBox();
                if (glyphBBox != null)
                {
                    // PDFBOX-3850: glyph bbox could be larger than the font bbox
                    glyphBBox.setLowerLeftX(
                            Math.max(fontBBox.getLowerLeftX(), glyphBBox.getLowerLeftX()));
                    glyphBBox.setLowerLeftY(
                            Math.max(fontBBox.getLowerLeftY(), glyphBBox.getLowerLeftY()));
                    glyphBBox.setUpperRightX(
                            Math.min(fontBBox.getUpperRightX(), glyphBBox.getUpperRightX()));
                    glyphBBox.setUpperRightY(
                            Math.min(fontBBox.getUpperRightY(), glyphBBox.getUpperRightY()));
                    path = glyphBBox.toGeneralPath();
                }
            }
        }
        else if (font instanceof PDVectorFont vectorFont)
        {
            path = vectorFont.getPath(code);
        }
        else if (font instanceof PDSimpleFont simpleFont)
        {

            // these two lines do not always work, e.g. for the TT fonts in file 032431.pdf
            // which is why PDVectorFont is tried first.
            String name = simpleFont.getEncoding().getName(code);
            path = simpleFont.getPath(name);
        }
        else
        {
            // shouldn't happen, please open issue in JIRA
            LOG.warn("Unknown font class: " + font.getClass());
        }
        if (path == null)
        {
            return -1;
        }
        return (float) path.getBounds2D().getHeight();
    }

    /**
     * Resolve the bounding box.
     *
     * @param fieldWidget      the annotation widget.
     * @param appearanceStream the annotations appearance stream.
     * @return the resolved boundingBox.
     */
    private PDRectangle resolveBoundingBox(PDAnnotationWidget fieldWidget,
            PDAppearanceStream appearanceStream)
    {
        PDRectangle boundingBox = appearanceStream.getBBox();
        if (boundingBox == null || hasZeroDimensions(boundingBox))
        {
            boundingBox = fieldWidget.getRectangle().createRetranslatedRectangle();
        }
        return boundingBox;
    }

    private boolean hasZeroDimensions(PDRectangle bbox)
    {
        return bbox.getHeight() == 0 || bbox.getWidth() == 0;
    }

    /**
     * Apply padding to a box.
     *
     * @param box box
     * @return the padded box.
     */
    private PDRectangle applyPadding(PDRectangle box, float padding)
    {
        return new PDRectangle(box.getLowerLeftX() + padding, box.getLowerLeftY() + padding,
                box.getWidth() - 2 * padding, box.getHeight() - 2 * padding);
    }
}
