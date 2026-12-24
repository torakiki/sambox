/*
 * Created on 24/12/26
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
package org.sejda.sambox.pdmodel.documentinterchange.logicalstructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSBase;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSNull;
import org.sejda.sambox.cos.COSStream;

class PDStructureTreeRootTest
{
    private PDStructureTreeRoot root;
    private COSDictionary first;
    private COSDictionary second;

    @BeforeEach
    void setUp()
    {
        root = new PDStructureTreeRoot();
        first = COSDictionary.of(COSName.S, COSName.P);
        second = COSDictionary.of(COSName.TYPE, COSName.getPDFName(PDStructureElement.TYPE));
    }

    private List<COSDictionary> parentTreeElements()
    {
        return root.parentTreeElements().map(PDStructureElement::getCOSObject).toList();
    }

    private COSDictionary numbers(COSBase... keysAndValues)
    {
        return COSDictionary.of(COSName.NUMS, new COSArray(keysAndValues));
    }

    @Test
    @DisplayName("No element when there is no parent tree")
    void noParentTree()
    {
        assertEquals(List.of(), parentTreeElements());
    }

    @Test
    @DisplayName("The elements that are values and those in the array values")
    void elementsAndArraysOfElements()
    {
        root.getCOSObject().setItem(COSName.PARENT_TREE,
                numbers(COSInteger.ZERO, first, COSInteger.ONE, new COSArray(second)));

        assertEquals(List.of(first, second), parentTreeElements());
    }

    @Test
    @DisplayName("An element referenced more than once is returned once")
    void sameElementMoreThanOnce()
    {
        root.getCOSObject().setItem(COSName.PARENT_TREE,
                numbers(COSInteger.ZERO, new COSArray(first, first), COSInteger.ONE, first));

        assertEquals(List.of(first), parentTreeElements());
    }

    @Test
    @DisplayName("The elements in the kids of the parent tree, with a node among its own kids")
    void elementsInKidNodes()
    {
        var parentTree = new COSDictionary();
        parentTree.setItem(COSName.KIDS, new COSArray(parentTree, numbers(COSInteger.ZERO, first),
                numbers(COSInteger.ONE, second)));
        root.getCOSObject().setItem(COSName.PARENT_TREE, parentTree);

        assertEquals(List.of(first, second), parentTreeElements());
    }

    @Test
    @DisplayName("The values that are not structure elements are skipped")
    void valuesThatAreNotStructureElements()
    {
        var objectReference = COSDictionary.of(COSName.TYPE,
                COSName.getPDFName(PDObjectReference.TYPE));
        var annotation = COSDictionary.of(COSName.SUBTYPE, COSName.getPDFName("Link"));
        var stream = new COSStream();
        stream.setItem(COSName.S, COSName.P);
        root.getCOSObject().setItem(COSName.PARENT_TREE,
                numbers(COSInteger.ZERO, COSName.P, COSInteger.ONE, objectReference, COSInteger.TWO,
                        new COSArray(COSInteger.ZERO, annotation, first), COSInteger.THREE,
                        stream));

        assertEquals(List.of(first), parentTreeElements());
    }

    @Test
    @DisplayName("The null values are skipped, as a key without its value")
    void nullAndMissingValues()
    {
        root.getCOSObject().setItem(COSName.PARENT_TREE,
                numbers(COSInteger.ZERO, COSNull.NULL, COSInteger.ONE,
                        new COSArray(COSNull.NULL, first), COSInteger.TWO));

        assertEquals(List.of(first), parentTreeElements());
    }
}
