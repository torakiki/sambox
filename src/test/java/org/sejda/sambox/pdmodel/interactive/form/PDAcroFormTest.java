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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.sejda.commons.FastByteArrayOutputStream;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDDocumentCatalog;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotation;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.sejda.sambox.rendering.PDFRenderer;

/**
 * Test for the PDButton class.
 */
public class PDAcroFormTest
{

    private PDDocument document;
    private PDAcroForm form;

    @Before
    public void setUp()
    {
        document = new PDDocument();
        form = new PDAcroForm(document);
        document.getDocumentCatalog().setAcroForm(form);
    }

    @Test
    public void testFieldsEntry()
    {
        // the /Fields entry has been created with the AcroForm
        // as this is a required entry
        assertNotNull(form.getFields());
        assertEquals(form.getFields().size(), 0);

        // there shouldn't be an exception if there is no such field
        assertNull(form.getField("foo"));

        // remove the required entry which is the case for some
        // PDFs (see PDFBOX-2965)
        form.getCOSObject().removeItem(COSName.FIELDS);

        // ensure there is always an empty collection returned
        assertNotNull(form.getFields());
        assertEquals(form.getFields().size(), 0);

        // there shouldn't be an exception if there is no such field
        assertNull(form.getField("foo"));
        assertEquals("", form.getDefaultAppearance());
    }

    @Test
    public void testAcroFormProperties()
    {
        assertTrue(form.getDefaultAppearance().isEmpty());
        form.setDefaultAppearance("/Helv 0 Tf 0 g");
        assertEquals(form.getDefaultAppearance(), "/Helv 0 Tf 0 g");
    }

    @Test
    public void testFlatten() throws IOException
    {
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/AlignmentTests.pdf"))))
        {
            doc.getDocumentCatalog().getAcroForm().flatten();
            doc.writeTo(new ByteArrayOutputStream());
        }
    }

    @Test
    public void flattenRemovesKidFieldListedAmongTheRootFields() throws IOException
    {
        var parent = new PDNonTerminalField(form);
        parent.setPartialName("parent");
        var kid = new PDTextField(form);
        kid.setPartialName("kid");
        parent.addChild(kid);
        form.addFields(List.of(parent, kid));

        form.flatten();

        assertTrue(form.getFields().isEmpty());
    }

    @Test
    public void flattenRemovesRootFieldListedTwice() throws IOException
    {
        var root = new PDTextField(form);
        root.setPartialName("root");
        form.setFields(List.of(root, root));

        form.flatten();

        assertTrue(form.getFields().isEmpty());
    }

    /*
     * Same as above but remove the page reference from the widget annotation before doing the flatten() to ensure that
     * the widgets page reference is properly looked up (PDFBOX-3301)
     */
    @Test
    public void testFlattenWidgetNoRef() throws IOException
    {
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/AlignmentTests.pdf"))))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            for (PDField field : acroForm.getFieldTree())
            {
                for (PDAnnotationWidget widget : field.getWidgets())
                {
                    widget.getCOSObject().removeItem(COSName.P);
                }
            }
            doc.getDocumentCatalog().getAcroForm().flatten();
            // 36 non widget annotations shall not be flattened
            assertEquals(36, doc.getPage(0).getAnnotations().size());
            assertTrue(doc.getDocumentCatalog().getAcroForm().getFields().isEmpty());
        }
    }

    /*
     * Same as above but remove the required /Rect from the widget annotations (ISO 32000-2 12.5.2, Table 166). Without a
     * position on the page the widgets are not drawn but still removed
     */
    @Test
    public void testFlattenWidgetNoRect() throws IOException
    {
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/AlignmentTests.pdf"))))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            for (PDField field : acroForm.getFieldTree())
            {
                for (PDAnnotationWidget widget : field.getWidgets())
                {
                    widget.getCOSObject().removeItem(COSName.RECT);
                }
            }
            acroForm.flatten();
            // 36 non widget annotations shall not be flattened
            assertEquals(36, doc.getPage(0).getAnnotations().size());
            assertTrue(acroForm.getFields().isEmpty());
        }
    }

    /*
     * Same as above but with an empty /Rect. Scaling the appearance stream to it would result in a singular matrix, so
     * the widgets are not drawn (no content stream is added to the page) but still removed
     */
    @Test
    public void testFlattenWidgetEmptyRect() throws IOException
    {
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/AlignmentTests.pdf"))))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            for (PDField field : acroForm.getFieldTree())
            {
                for (PDAnnotationWidget widget : field.getWidgets())
                {
                    widget.setRectangle(new PDRectangle(10, 10, 0, 20));
                }
            }
            int contentStreamsBeforeFlatten = countContentStreams(doc.getPage(0));
            acroForm.flatten();
            assertEquals(contentStreamsBeforeFlatten, countContentStreams(doc.getPage(0)));
            // 36 non widget annotations shall not be flattened
            assertEquals(36, doc.getPage(0).getAnnotations().size());
            assertTrue(acroForm.getFields().isEmpty());
        }
    }

    private static int countContentStreams(PDPage page)
    {
        var count = 0;
        for (var streams = page.getContentStreams(); streams.hasNext(); streams.next())
        {
            count++;
        }
        return count;
    }

    @Test
    public void testFlattenSpecificFieldsOnly() throws IOException
    {

        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/AlignmentTests.pdf"))))
        {
            List<PDField> fieldsToFlatten = new ArrayList<>();
            PDAcroForm acroFormToFlatten = doc.getDocumentCatalog().getAcroForm();
            int numFieldsBeforeFlatten = acroFormToFlatten.getFields().size();
            int numWidgetsBeforeFlatten = countWidgets(doc);

            fieldsToFlatten.add(acroFormToFlatten.getField("AlignLeft-Border_Small-Filled"));
            fieldsToFlatten.add(acroFormToFlatten.getField("AlignLeft-Border_Medium-Filled"));
            fieldsToFlatten.add(acroFormToFlatten.getField("AlignLeft-Border_Wide-Filled"));
            fieldsToFlatten.add(acroFormToFlatten.getField("AlignLeft-Border_Wide_Clipped-Filled"));

            acroFormToFlatten.flatten(fieldsToFlatten, true);
            int numFieldsAfterFlatten = acroFormToFlatten.getFields().size();
            int numWidgetsAfterFlatten = countWidgets(doc);

            assertEquals(numFieldsBeforeFlatten, numFieldsAfterFlatten + fieldsToFlatten.size());
            assertEquals(numWidgetsBeforeFlatten, numWidgetsAfterFlatten + fieldsToFlatten.size());
        }
    }

    /**
     * calling flatten() removes all the fields, also non terminal in case of a hierarchy
     *
     * @throws IOException
     */
    @Test
    public void testFlattenAllRemovesFields() throws IOException
    {
        FastByteArrayOutputStream out = new FastByteArrayOutputStream();
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/flatten_fields_hierarchy.pdf"))))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            acroForm.flatten();
            doc.writeTo(out);
        }
        try (PDDocument doc = PDFParser.parse(
                SeekableSources.inMemorySeekableSourceFrom(out.toByteArray())))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            assertNotNull(acroForm);
            assertTrue(acroForm.getFields().isEmpty());
        }
    }

    /**
     * PDFBOX_3941 and PDFBOX-3809
     *
     * @throws IOException
     */
    @Test
    public void testFlattenOnySomeFields() throws IOException
    {
        flattenOnlySome("/org/sejda/sambox/pdmodel/interactive/form/flatten_fields.pdf");
    }

    /**
     * PDFBOX_3941 and PDFBOX-3809
     *
     * @throws IOException
     */
    @Test
    public void testFlattenOnySomeFieldsWithHierarchy() throws IOException
    {
        flattenOnlySome("/org/sejda/sambox/pdmodel/interactive/form/flatten_fields_hierarchy.pdf");

    }

    public void flattenOnlySome(String victim) throws IOException
    {
        FastByteArrayOutputStream out = new FastByteArrayOutputStream();
        try (PDDocument doc = PDFParser.parse(
                SeekableSources.inMemorySeekableSourceFrom(getClass().getResourceAsStream(victim))))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            List<PDField> fields = new ArrayList<>();
            fields.add(acroForm.getField("flatten"));
            acroForm.flatten(fields, true);
            doc.writeTo(out);
        }
        try (PDDocument doc = PDFParser.parse(
                SeekableSources.inMemorySeekableSourceFrom(out.toByteArray())))
        {
            PDAcroForm acroForm = doc.getDocumentCatalog().getAcroForm();
            assertNotNull(acroForm);
            assertNull(acroForm.getField("flatten"));
            assertNotNull(acroForm.getField("do_not_flatten"));
        }
    }

    /**
     * PDFBOX-4235: a bad /DA string should not result in an NPE.
     *
     * @throws IOException
     */
    @Test
    public void testBadDA() throws IOException
    {
        PDDocument doc = new PDDocument();

        PDPage page = new PDPage();
        doc.addPage(page);

        PDAcroForm acroForm = new PDAcroForm(document);
        doc.getDocumentCatalog().setAcroForm(acroForm);
        acroForm.setDefaultResources(new PDResources());

        PDTextField textBox = new PDTextField(acroForm);
        textBox.setPartialName("SampleField");

        // https://stackoverflow.com/questions/50609478/
        // "tf" is a typo, should have been "Tf" and this results that no font is chosen
        textBox.setDefaultAppearance("/Times 0 tf 0 g");
        acroForm.getFields().add(textBox);

        PDAnnotationWidget widget = textBox.getWidgets().get(0);
        PDRectangle rect = new PDRectangle(50, 750, 200, 20);
        widget.setRectangle(rect);
        widget.setPage(page);

        page.getAnnotations().add(widget);

        textBox.setValue("huhu");
        doc.close();
    }

    @Test
    public void remove()
    {
        PDNonTerminalField b = new PDNonTerminalField(form);
        b.setPartialName("B");
        PDNonTerminalField d = new PDNonTerminalField(form);
        d.setPartialName("D");
        PDNonTerminalField g = new PDNonTerminalField(form);
        g.setPartialName("G");
        PDNonTerminalField i = new PDNonTerminalField(form);
        i.setPartialName("I");
        PDTextField a = new PDTextField(form);
        a.setPartialName("A");
        PDTextField c = new PDTextField(form);
        c.setPartialName("C");
        PDTextField h = new PDTextField(form);
        h.setPartialName("H");
        PDTextField e = new PDTextField(form);
        e.setPartialName("E");
        b.addChild(a);
        b.addChild(d);
        d.addChild(c);
        d.addChild(e);
        g.addChild(i);
        i.addChild(h);
        form.addFields(Arrays.asList(b, g));
        assertNotNull(form.getField("B"));
        assertNotNull(form.getField("B.D.C"));
        // removes only from root
        assertNull(form.removeField(e));
        assertNotNull(form.removeField(PDFieldFactory.createField(form, b.getCOSObject(), null)));
        assertNull(form.getField("B"));
        assertNull(form.getField("B.D.C"));
    }

    @Test
    public void calculatingOrder() throws IOException
    {
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getResourceAsStream(
                        "/org/sejda/sambox/pdmodel/interactive/form/test_form_with_calc.pdf"))))
        {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            assertEquals(2, form.getFields().size());
            assertEquals(1, form.getCalculationOrder().size());
            assertTrue(form.getFields().contains(form.getCalculationOrder().get(0)));
        }
    }

    /**
     * Test that we do not modify an AcroForm with missing resource information when loading the
     * document only. (PDFBOX-3752)
     */
    @Test
    public void testDontAddMissingInformationOnDocumentLoad() throws IOException
    {
        try (PDDocument document = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                createAcroFormWithMissingResourceInformation())))
        {
            // do a low level access to the AcroForm to avoid the generation of missing entries
            PDDocumentCatalog documentCatalog = document.getDocumentCatalog();
            COSDictionary catalogDictionary = documentCatalog.getCOSObject();
            COSDictionary acroFormDictionary = (COSDictionary) catalogDictionary.getDictionaryObject(
                    COSName.ACRO_FORM);

            // ensure that the missing information has not been generated
            assertNull(acroFormDictionary.getDictionaryObject(COSName.DA));
            assertNull(acroFormDictionary.getDictionaryObject(COSName.RESOURCES));
        }
    }

    /**
     * Test that we add missing ressouce information to an AcroForm when accessing the AcroForm on
     * the PD level (PDFBOX-3752)
     *
     * @throws IOException
     */
    @Test
    public void testAddMissingInformationOnAcroFormAccess() throws IOException
    {
        try (PDDocument document = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                createAcroFormWithMissingResourceInformation())))
        {
            PDDocumentCatalog documentCatalog = document.getDocumentCatalog();

            // this call shall trigger the generation of missing information
            PDAcroForm theAcroForm = documentCatalog.getAcroFromWithFixups();

            // ensure that the missing information has been generated
            // DA entry
            assertEquals("/Helv 0 Tf 0 g ", theAcroForm.getDefaultAppearance());
            assertNotNull(theAcroForm.getDefaultResources());

            // DR entry
            PDResources acroFormResources = theAcroForm.getDefaultResources();
            assertNotNull(acroFormResources.getFont(COSName.getPDFName("Helv")));
            assertEquals("Helvetica",
                    acroFormResources.getFont(COSName.getPDFName("Helv")).getName());
            assertNotNull(acroFormResources.getFont(COSName.getPDFName("ZaDb")));
            assertEquals("ZapfDingbats",
                    acroFormResources.getFont(COSName.getPDFName("ZaDb")).getName());

        }
    }

    /**
     * PDFBOX-3732, PDFBOX-4303, PDFBOX-4393: Test whether /Helv and /ZaDb get added, but only if
     * they don't exist.
     */
    @Test
    public void testAcroFormDefaultFonts() throws IOException
    {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try (PDDocument document = new PDDocument())
        {

            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDAcroForm acroForm2 = new PDAcroForm(document);
            document.getDocumentCatalog().setAcroForm(acroForm2);
            PDResources defaultResources = acroForm2.getDefaultResources();
            assertNull(defaultResources);
            defaultResources = new PDResources();
            acroForm2.setDefaultResources(defaultResources);
            assertNull(defaultResources.getFont(COSName.HELV));
            assertNull(defaultResources.getFont(COSName.ZA_DB));

            // getting AcroForm sets the two fonts
            acroForm2 = document.getDocumentCatalog().getAcroFromWithFixups();
            defaultResources = acroForm2.getDefaultResources();
            assertNotNull(defaultResources.getFont(COSName.HELV));
            assertNotNull(defaultResources.getFont(COSName.ZA_DB));

            // repeat with a new AcroForm (to delete AcroForm cache) and thus missing /DR
            document.getDocumentCatalog().setAcroForm(new PDAcroForm(document));
            acroForm2 = document.getDocumentCatalog().getAcroFromWithFixups();
            defaultResources = acroForm2.getDefaultResources();
            PDFont helv = defaultResources.getFont(COSName.HELV);
            PDFont zadb = defaultResources.getFont(COSName.ZA_DB);
            assertNotNull(helv);
            assertNotNull(zadb);
            document.writeTo(baos); // this is a working PDF
        }
        try (PDDocument doc = PDFParser.parse(
                SeekableSources.inMemorySeekableSourceFrom(baos.toByteArray())))
        {
            PDAcroForm acroForm2 = doc.getDocumentCatalog().getAcroForm();
            PDResources defaultResources = acroForm2.getDefaultResources();
            PDFont helv = defaultResources.getFont(COSName.HELV);
            PDFont zadb = defaultResources.getFont(COSName.ZA_DB);
            assertNotNull(helv);
            assertNotNull(zadb);
            // make sure that font wasn't overwritten
            assertNotEquals(PDType1Font.HELVETICA(), helv);
            assertNotEquals(PDType1Font.ZAPF_DINGBATS(), zadb);
        }
    }

    @Test
    public void testIllegalFieldsDefinition() throws IOException
    {
        {
            try (PDDocument testPdf = PDFParser.parse(
                    SeekableSources.seekableSourceFrom(new File("target/pdfs/D1790B.PDF"))))
            {
                testPdf.getDocumentCatalog().getAcroForm();
            }
        }
    }

    /**
     * The invisible flag is for annotation types a viewer does not know. A widget that has it is
     * displayed, also by PageDrawer, and flatten draws it. A hidden widget is not displayed and not
     * drawn.
     */
    @Test
    public void testFlattenDrawsWidgetWithInvisibleFlag() throws IOException
    {
        int red = 0xFF0000, white = 0xFFFFFF;
        PDPage page = new PDPage(new PDRectangle(200, 200));
        document.addPage(page);
        // 60 x 40 at 20 from the left, their middle 60 and 160 from the top of the page
        redWidget("invisible", page, new PDRectangle(20, 120, 60, 40)).setInvisible(true);
        redWidget("hidden", page, new PDRectangle(20, 20, 60, 40)).setHidden(true);

        BufferedImage before = new PDFRenderer(document).renderImage(0);
        assertEquals(red, before.getRGB(50, 60) & 0xFFFFFF);
        assertEquals(white, before.getRGB(50, 160) & 0xFFFFFF);

        form.flatten();

        assertTrue(page.getAnnotations().isEmpty());
        assertTrue(form.getFields().isEmpty());
        BufferedImage after = new PDFRenderer(document).renderImage(0);
        assertEquals(red, after.getRGB(50, 60) & 0xFFFFFF);
        assertEquals(white, after.getRGB(50, 160) & 0xFFFFFF);
    }

    /**
     * A widget with the NoView flag is not displayed on the screen and one without the Print flag
     * is not printed. Flattened it would be both: one that was neither is not drawn, also when it
     * has the invisible flag, which does not count for a widget.
     */
    @Test
    public void flattenDoesNotDrawWidgetNeitherDisplayedNorPrinted() throws IOException
    {
        int white = 0xFFFFFF;
        PDPage page = new PDPage(new PDRectangle(200, 200));
        document.addPage(page);
        // 60 x 40 at 20 from the left, their middle 60 and 160 from the top of the page
        PDAnnotationWidget noView = redWidget("noView", page, new PDRectangle(20, 120, 60, 40));
        noView.setNoView(true);
        noView.setPrinted(false);
        PDAnnotationWidget invisible = redWidget("invisibleNoView", page,
                new PDRectangle(20, 20, 60, 40));
        invisible.setInvisible(true);
        invisible.setNoView(true);
        invisible.setPrinted(false);

        form.flatten();

        assertTrue(page.getAnnotations().isEmpty());
        assertTrue(form.getFields().isEmpty());
        assertEquals(0, countContentStreams(page));
        BufferedImage after = new PDFRenderer(document).renderImage(0);
        assertEquals(white, after.getRGB(50, 60) & 0xFFFFFF);
        assertEquals(white, after.getRGB(50, 160) & 0xFFFFFF);
    }

    /**
     * A widget that is displayed but not printed, or printed but not displayed, is seen somewhere
     * and flatten draws it.
     */
    @Test
    public void flattenDrawsWidgetDisplayedOrPrinted() throws IOException
    {
        int red = 0xFF0000;
        PDPage page = new PDPage(new PDRectangle(200, 200));
        document.addPage(page);
        // 60 x 40 at 20 from the left, their middle 60 and 160 from the top of the page
        redWidget("notPrinted", page, new PDRectangle(20, 120, 60, 40)).setPrinted(false);
        redWidget("printedNoView", page, new PDRectangle(20, 20, 60, 40)).setNoView(true);

        form.flatten();

        assertTrue(page.getAnnotations().isEmpty());
        assertTrue(form.getFields().isEmpty());
        BufferedImage after = new PDFRenderer(document).renderImage(0);
        assertEquals(red, after.getRGB(50, 60) & 0xFFFFFF);
        assertEquals(red, after.getRGB(50, 160) & 0xFFFFFF);
    }

    /**
     * A widget with the NoRotate flag stays upright on a rotated page, pivoted around its
     * upper-left corner: flattened, it is drawn where it was shown.
     */
    @Test
    public void testFlattenKeepsWidgetWithNoRotateFlagUpright() throws IOException
    {
        for (int rotation : new int[] { 0, 90, 180, 270 })
        {
            try (PDDocument doc = new PDDocument())
            {
                PDAcroForm acroForm = new PDAcroForm(doc);
                doc.getDocumentCatalog().setAcroForm(acroForm);
                PDPage page = new PDPage(new PDRectangle(300, 400));
                page.setRotation(rotation);
                doc.addPage(page);
                // the first one pivots, the second one is turned with its page
                redWidget(acroForm, "upright", page, new PDRectangle(120, 180, 90, 30)).setNoRotate(
                        true);
                redWidget(acroForm, "turned", page, new PDRectangle(30, 330, 90, 30));

                BufferedImage shown = new PDFRenderer(doc).renderImage(0);
                acroForm.flatten();
                assertTrue(page.getAnnotations().isEmpty());
                BufferedImage flattened = new PDFRenderer(doc).renderImage(0);

                int red = 0, different = 0;
                for (int x = 0; x < shown.getWidth(); x++)
                {
                    for (int y = 0; y < shown.getHeight(); y++)
                    {
                        boolean wasRed = (shown.getRGB(x, y) & 0xFFFFFF) == 0xFF0000;
                        boolean isRed = (flattened.getRGB(x, y) & 0xFFFFFF) == 0xFF0000;
                        red += wasRed ? 1 : 0;
                        different += wasRed != isRed ? 1 : 0;
                    }
                }
                // both widgets are shown whole: 2 x 90 x 30 points, less the blended edges
                assertTrue("page rotated " + rotation + ": red pixels " + red, red > 5000);
                // a pixel on an edge at most
                assertTrue("page rotated " + rotation + ": " + different
                        + " pixels are not where they were shown", different < 300);
            }
        }
    }

    /**
     * The picture of a widget is scaled to the rectangle of the widget from where its box is. A box
     * that does not start at 0,0 and is not as large as the rectangle (a field that was resized,
     * and whose picture was not made again) was drawn away from the rectangle when flattened: by
     * where the box starts, times how much it is scaled less one.
     */
    @Test
    public void testFlattenDrawsWidgetWithResizedAppearanceInItsRectangle() throws IOException
    {
        PDPage page = new PDPage(new PDRectangle(300, 400));
        document.addPage(page);
        // the picture is 100 x 20 from 50,40. Shown 180 x 60: wider and taller, each by another factor
        PDAnnotationWidget resized = redWidget("resized", page, new PDRectangle(60, 250, 180, 60));
        resizedPicture(resized, new PDRectangle(50, 40, 100, 20));
        // and shown 40 x 10: smaller
        PDAnnotationWidget smaller = redWidget("smaller", page, new PDRectangle(30, 60, 40, 10));
        resizedPicture(smaller, new PDRectangle(50, 40, 100, 20));

        BufferedImage shown = new PDFRenderer(document).renderImage(0);
        form.flatten();
        assertTrue(page.getAnnotations().isEmpty());
        BufferedImage flattened = new PDFRenderer(document).renderImage(0);

        int red = 0, different = 0;
        for (int x = 0; x < shown.getWidth(); x++)
        {
            for (int y = 0; y < shown.getHeight(); y++)
            {
                boolean wasRed = (shown.getRGB(x, y) & 0xFFFFFF) == 0xFF0000;
                boolean isRed = (flattened.getRGB(x, y) & 0xFFFFFF) == 0xFF0000;
                red += wasRed ? 1 : 0;
                different += wasRed != isRed ? 1 : 0;
            }
        }
        // both are shown whole, in their rectangles: 180 x 60 and 40 x 10 points, less the blended edges
        assertEquals(0xFF0000, shown.getRGB(150, 400 - 280) & 0xFFFFFF);
        assertEquals(0xFF0000, shown.getRGB(50, 400 - 65) & 0xFFFFFF);
        assertTrue("red pixels " + red, red > 10000);
        // a pixel on an edge at most
        assertTrue(different + " pixels are not where they were shown", different < 300);
    }

    /**
     * Gives a widget made by redWidget() a picture with another box than its rectangle, filled red
     */
    private void resizedPicture(PDAnnotationWidget widget, PDRectangle box) throws IOException
    {
        PDAppearanceStream stream = widget.getNormalAppearanceStream();
        stream.setBBox(box);
        try (OutputStream out = stream.getCOSObject().createUnfilteredStream())
        {
            out.write(("1 0 0 rg " + box.getLowerLeftX() + " " + box.getLowerLeftY() + " "
                    + box.getWidth() + " " + box.getHeight() + " re f").getBytes(
                    StandardCharsets.US_ASCII));
        }
    }

    private PDAnnotationWidget redWidget(String name, PDPage page, PDRectangle rect)
            throws IOException
    {
        return redWidget(form, name, page, rect);
    }

    private PDAnnotationWidget redWidget(PDAcroForm form, String name, PDPage page,
            PDRectangle rect) throws IOException
    {
        PDTextField field = new PDTextField(form);
        field.setPartialName(name);
        form.addFields(Arrays.asList(field));

        PDAppearanceStream stream = new PDAppearanceStream();
        stream.setBBox(new PDRectangle(rect.getWidth(), rect.getHeight()));
        stream.setResources(new PDResources());
        try (OutputStream out = stream.getCOSObject().createUnfilteredStream())
        {
            out.write(
                    ("1 0 0 rg 0 0 " + rect.getWidth() + " " + rect.getHeight() + " re f").getBytes(
                            StandardCharsets.US_ASCII));
        }
        PDAppearanceDictionary appearance = new PDAppearanceDictionary();
        appearance.setNormalAppearance(stream);

        PDAnnotationWidget widget = field.getWidgets().get(0);
        widget.setRectangle(rect);
        widget.setPage(page);
        widget.setPrinted(true);
        widget.setAppearance(appearance);
        List<PDAnnotation> annotations = page.getAnnotations();
        annotations.add(widget);
        page.setAnnotations(annotations);
        return widget;
    }

    @After
    public void tearDown() throws IOException
    {
        document.close();
    }

    private byte[] createAcroFormWithMissingResourceInformation() throws IOException
    {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument())
        {
            PDPage page = new PDPage();
            document.addPage(page);

            PDAcroForm newAcroForm = new PDAcroForm(document);
            document.getDocumentCatalog().setAcroForm(newAcroForm);

            PDTextField textBox = new PDTextField(newAcroForm);
            textBox.setPartialName("SampleField");
            newAcroForm.getFields().add(textBox);

            PDAnnotationWidget widget = textBox.getWidgets().get(0);
            PDRectangle rect = new PDRectangle(50, 750, 200, 20);
            widget.setRectangle(rect);
            widget.setPage(page);

            page.getAnnotations().add(widget);

            // acroForm.setNeedAppearances(true);
            // acroForm.getField("SampleField").getCOSObject().setString(COSName.V, "content");

            document.writeTo(baos); // this is a working PDF
        }
        return baos.toByteArray();
    }

    private int countWidgets(PDDocument documentToTest)
    {
        int count = 0;
        for (PDPage page : documentToTest.getPages())
        {
            for (PDAnnotation annotation : page.getAnnotations())
            {
                if (annotation instanceof PDAnnotationWidget)
                {
                    count++;
                }
            }
        }
        return count;
    }
}
