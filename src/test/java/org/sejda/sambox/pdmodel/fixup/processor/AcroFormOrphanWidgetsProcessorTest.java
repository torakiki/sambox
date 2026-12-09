/*
 * Created on 09/12/26
 * Copyright 2026 by Sober Lemur S.r.l. (info@soberlemur.com).
 *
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
package org.sejda.sambox.pdmodel.fixup.processor;

import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.sejda.sambox.pdmodel.interactive.form.PDAcroForm;
import org.sejda.sambox.pdmodel.interactive.form.PDField;

class AcroFormOrphanWidgetsProcessorTest
{

    @Test
    void widgetWithALoopInItsParentsIsIgnored() throws IOException
    {
        var parent = new COSDictionary();
        var grandparent = new COSDictionary();
        parent.setItem(COSName.PARENT, grandparent);
        grandparent.setItem(COSName.PARENT, parent);
        try (PDDocument document = documentWithWidgetUnder(parent))
        {
            assertTimeoutPreemptively(ofSeconds(10),
                    () -> new AcroFormOrphanWidgetsProcessor(document).process());

            assertTrue(document.getDocumentCatalog().getAcroForm(null).getFields().isEmpty());
        }
    }

    @Test
    void widgetIsResolvedToItsRootField() throws IOException
    {
        var root = new COSDictionary();
        root.setString(COSName.T, "Root");
        root.setItem(COSName.FT, COSName.BTN);
        try (PDDocument document = documentWithWidgetUnder(root))
        {
            new AcroFormOrphanWidgetsProcessor(document).process();

            List<PDField> fields = document.getDocumentCatalog().getAcroForm(null).getFields();
            assertEquals(1, fields.size());
            assertEquals("Root", fields.get(0).getPartialName());
        }
    }

    private PDDocument documentWithWidgetUnder(COSDictionary parent)
    {
        var document = new PDDocument();
        var page = new PDPage();
        document.addPage(page);
        var widget = new PDAnnotationWidget();
        widget.getCOSObject().setItem(COSName.PARENT, parent);
        parent.setItem(COSName.KIDS, new COSArray(widget.getCOSObject()));
        page.setAnnotations(List.of(widget));
        var form = new PDAcroForm(document);
        form.setDefaultResources(new PDResources());
        document.getDocumentCatalog().setAcroForm(form);
        return document;
    }
}
